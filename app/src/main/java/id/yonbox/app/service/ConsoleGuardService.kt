package id.yonbox.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import id.yonbox.app.BuildConfig
import id.yonbox.app.R
import id.yonbox.app.YonboxApp
import id.yonbox.app.domain.ConsoleModeEngine
import id.yonbox.app.domain.ConsoleModeSnapshot
import id.yonbox.app.ui.console.GameConsoleActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Foreground Service active ONLY during Yonbox Console Mode:
 * 1. Polls UsageEvents (~250ms, paused automatically while screen is off) to detect Recents / Overview
 *    or unexpected stock-launcher / disallowed-app launches, collapsing overlays and snapping focus back
 *    to the active game or GameConsoleActivity.
 * 2. Exposes an ongoing quick notification with "Buka Konsol" and "Keluar Konsol" failsafe actions.
 */
class ConsoleGuardService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var guardJob: Job? = null
    private var sidekickOverlay: ConsoleSidekickOverlay? = null
    private var receiverRegistered = false
    @Volatile
    private var isScreenInteractive = true
    @Volatile
    private var isExiting = false

    private val cachedGamePackages = HashSet<String>()
    private var lastGameRefreshMs = 0L
    private var lastSnapAtMs = 0L
    private var lastEventTimestampHandled = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> isScreenInteractive = false
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> isScreenInteractive = true
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as? YonboxApp
        val snapshot = app?.repository?.consoleSnapshot?.value ?: ConsoleModeSnapshot()

        val initialNotif = buildNotification(snapshot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, initialNotif)
        }

        if (app == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_EXIT_CONSOLE -> {
                if (!isExiting) {
                    isExiting = true
                    guardJob?.cancel()
                    serviceScope.launch {
                        app.controller.exitConsoleMode()
                        stopSelf()
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!snapshot.active) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                updateNotification(snapshot)
                syncSidekickOverlay(app, snapshot)
                ensureGuardLoop(app)
            }
        }
        return START_STICKY
    }

    private fun ensureGuardLoop(app: YonboxApp) {
        if (guardJob?.isActive == true) return
        guardJob = serviceScope.launch {
            while (isActive && !isExiting) {
                val snapshot = app.repository.consoleSnapshot.value
                if (!snapshot.active) {
                    stopSelf()
                    break
                }

                syncSidekickOverlay(app, snapshot)

                if (!isScreenInteractive) {
                    delay(800L)
                    continue
                }

                refreshGamePackagesIfNeeded(app)
                inspectForegroundAndGuard(app, snapshot)
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun refreshGamePackagesIfNeeded(app: YonboxApp) {
        val now = System.currentTimeMillis()
        if (cachedGamePackages.isEmpty() || now - lastGameRefreshMs > GAME_CACHE_REFRESH_MS) {
            val apps = app.repository.loadLaunchableApps()
            cachedGamePackages.clear()
            apps.filter { it.isGame }.forEach { cachedGamePackages.add(it.packageName) }
            lastGameRefreshMs = now
        }
    }

    private suspend fun inspectForegroundAndGuard(app: YonboxApp, snapshot: ConsoleModeSnapshot) {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val now = System.currentTimeMillis()
        val events = runCatching { usm.queryEvents(now - 2_000L, now) }.getOrNull() ?: return

        var latestPkg: String? = null
        var latestCls: String? = null
        var latestTs = lastEventTimestampHandled
        val ev = UsageEvents.Event()

        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            val isResumed = ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                @Suppress("DEPRECATION")
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && ev.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND)
            if (isResumed && ev.timeStamp >= latestTs) {
                latestTs = ev.timeStamp
                latestPkg = ev.packageName
                latestCls = ev.className
            }
        }

        val fgPkg = latestPkg ?: return
        val fgCls = latestCls ?: ""

        val isRecentsClass = fgCls.contains("Recents", ignoreCase = true) ||
            fgCls.contains("Overview", ignoreCase = true)
        val isStockLauncher = fgPkg != packageName &&
            (fgPkg == snapshot.originalHomePackage || fgPkg in STOCK_LAUNCHER_PACKAGES)

        val nowMs = System.currentTimeMillis()
        val isConnectivityPanelAllowed = nowMs < allowConnectivityPanelUntilMs

        // If user returned to Console or any game/excepted app, immediately re-lock Settings allowance
        if (isConnectivityPanelAllowed && (fgPkg == packageName || fgPkg in cachedGamePackages)) {
            allowConnectivityPanelUntilMs = 0L
        }

        val allowed = buildSet {
            add(packageName)
            addAll(ConsoleModeEngine.CONSOLE_SAFETY_PACKAGES - STRICT_GUARDED_PACKAGES)
            addAll(SYSTEM_SAFE_PACKAGES)
            if (isPickingWallpaper) {
                addAll(PICKER_SAFE_PACKAGES)
            }
            if (isConnectivityPanelAllowed) {
                add("com.android.settings")
                add("com.android.systemui")
            }
            addAll(cachedGamePackages)
            addAll(snapshot.options.keepBackgroundPackages)
            addAll(snapshot.options.extraConsoleShelfPackages)
            snapshot.activeGamePackage?.takeIf { it.isNotBlank() }?.let { add(it) }
        }

        val isInputMethod = fgPkg.contains("inputmethod", ignoreCase = true) ||
            fgPkg.contains("keyboard", ignoreCase = true)
        val isAllowedNormal = fgPkg in allowed || isInputMethod

        val shouldBlock = isRecentsClass || isStockLauncher || !isAllowedNormal
        if (!shouldBlock) {
            if (latestTs > lastEventTimestampHandled) {
                lastEventTimestampHandled = latestTs
            }
            return
        }

        if (now - lastSnapAtMs < SNAP_COOLDOWN_MS) return
        lastSnapAtMs = now
        lastEventTimestampHandled = now

        val targetPkg = snapshot.activeGamePackage
            ?.takeIf { it.isNotBlank() && it != packageName && it !in STOCK_LAUNCHER_PACKAGES }

        // Smart routing:
        // - If stock Android launcher appeared (user pressed Home OR quit a game from inside the game!),
        //   ALWAYS return straight to Yonbox Console (`GameConsoleActivity`) — never Android Home, and
        //   never force-relaunch a game the user just quit!
        // - If Recents/Overview or an unauthorized app opened while a game is still alive, snap back to that game.
        if (isStockLauncher) {
            app.hybridExecutor.exec(
                "cmd statusbar collapse >/dev/null 2>&1; am start -n $packageName/id.yonbox.app.ui.console.GameConsoleActivity --activity-reorder-to-front >/dev/null 2>&1"
            )
            openConsoleUi()
        } else if (targetPkg != null && app.controller.isPackageRunning(targetPkg)) {
            app.hybridExecutor.exec(ConsoleModeEngine.buildCollapseOverlaysAndFocusCommand(targetPkg))
            app.controller.launchPackage(targetPkg)
        } else {
            app.hybridExecutor.exec(
                "cmd statusbar collapse >/dev/null 2>&1; am start -n $packageName/id.yonbox.app.ui.console.GameConsoleActivity --activity-reorder-to-front >/dev/null 2>&1"
            )
            openConsoleUi()
        }
    }

    private fun openConsoleUi() {
        val intent = Intent(this, GameConsoleActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun updateNotification(snapshot: ConsoleModeSnapshot) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIF_ID, buildNotification(snapshot))
    }

    private fun buildNotification(snapshot: ConsoleModeSnapshot): Notification {
        val openIntent = Intent(this, GameConsoleActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exitIntent = Intent(this, ConsoleGuardService::class.java).apply {
            action = ACTION_EXIT_CONSOLE
        }
        val exitPending = PendingIntent.getService(
            this,
            11,
            exitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val activePkg = snapshot.activeGamePackage
        val subtitle = if (!activePkg.isNullOrBlank()) {
            "Home & Recents terkunci · Fokus: ${resolveAppLabel(activePkg)}"
        } else {
            "Home & Recents terkunci · Tap Buka Konsol atau Keluar Konsol"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Yonbox Console Aktif (${snapshot.options.targetHz}Hz)")
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Buka Konsol", openPending)
            .addAction(0, "Keluar Konsol", exitPending)
            .build()
    }

    private fun resolveAppLabel(pkg: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        }.getOrDefault(pkg)
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yonbox Console Guard",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menjaga mode Konsol & menyediakan tombol cepat keluar Konsol"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun syncSidekickOverlay(app: YonboxApp, snapshot: ConsoleModeSnapshot) {
        if (snapshot.active && snapshot.options.enableSidekickOverlay) {
            if (sidekickOverlay == null) {
                sidekickOverlay = ConsoleSidekickOverlay(
                    context = this,
                    app = app,
                    scope = serviceScope,
                    onRequestExitConsole = {
                        if (!isExiting) {
                            isExiting = true
                            guardJob?.cancel()
                            serviceScope.launch {
                                app.controller.exitConsoleMode()
                                stopSelf()
                            }
                        }
                    }
                )
            }
            sidekickOverlay?.attachIfPermitted()
        } else {
            sidekickOverlay?.detach()
            sidekickOverlay = null
        }
    }

    override fun onDestroy() {
        sidekickOverlay?.detach()
        sidekickOverlay = null
        guardJob?.cancel()
        serviceScope.cancel()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "yonbox_console_guard"
        private const val NOTIF_ID = 9044
        private const val POLL_INTERVAL_MS = 260L
        private const val SNAP_COOLDOWN_MS = 600L
        private const val GAME_CACHE_REFRESH_MS = 30_000L

        private const val ACTION_START = "${BuildConfig.APPLICATION_ID}.CONSOLE_GUARD_START"
        private const val ACTION_STOP = "${BuildConfig.APPLICATION_ID}.CONSOLE_GUARD_STOP"
        private const val ACTION_EXIT_CONSOLE = "${BuildConfig.APPLICATION_ID}.CONSOLE_GUARD_EXIT"

        private val STOCK_LAUNCHER_PACKAGES = setOf(
            "com.mi.android.globallauncher",
            "com.miui.home",
            "com.sec.android.app.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher",
            "com.oppo.launcher",
            "com.coloros.launcher",
            "com.bbk.launcher2",
            "com.vivo.launcher",
            "com.huawei.android.launcher",
            "com.transsion.XOSLauncher",
            "com.transsion.hilauncher",
            "com.realme.launcher",
            "com.oneplus.launcher"
        )

        private val SYSTEM_SAFE_PACKAGES = setOf(
            "com.android.systemui",
            "com.android.incallui",
            "com.google.android.dialer",
            "com.android.server.telecom",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller"
        )

        /**
         * Core OS packages that must NEVER be `pm suspend`-ed, yet ARE blocked from foreground
         * during Console Mode unless explicitly triggered via Yonbox Sidekick (e.g. Wi-Fi/BT Picker).
         */
        private val STRICT_GUARDED_PACKAGES = setOf(
            "com.android.settings",
            "com.miui.securitycenter",
            "com.miui.powerkeeper",
            "com.android.documentsui",
            "com.google.android.documentsui",
            "com.android.providers.media.module",
            "com.google.android.providers.media.module",
            "com.android.contacts",
            "com.google.android.contacts"
        )

        @Volatile
        var isPickingWallpaper: Boolean = false

        @Volatile
        var allowConnectivityPanelUntilMs: Long = 0L

        fun allowConnectivityPanel(durationMs: Long = 60_000L) {
            allowConnectivityPanelUntilMs = System.currentTimeMillis() + durationMs
        }

        private val PICKER_SAFE_PACKAGES = setOf(
            "com.google.android.providers.media.module",
            "com.android.providers.media.module",
            "com.android.documentsui",
            "com.google.android.documentsui",
            "com.miui.gallery"
        )

        fun start(context: Context) {
            val intent = Intent(context, ConsoleGuardService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun refreshNotification(context: Context) {
            start(context)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, ConsoleGuardService::class.java))
            }
        }
    }
}

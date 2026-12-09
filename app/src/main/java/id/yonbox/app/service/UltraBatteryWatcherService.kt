package id.yonbox.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import id.yonbox.app.MainActivity
import id.yonbox.app.R
import id.yonbox.app.YonboxApp
import id.yonbox.app.domain.UltraBatterySnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight Foreground Service active ONLY during Hemat Baterai Ultra:
 * 1. Detects immediately when the user taps "Buka 5 Menit" on Android's suspended-app dialog
 *    (via `ACTION_PACKAGES_UNSUSPENDED` + zero-shell `FLAG_SUSPENDED` check).
 * 2. Restores background access for 5 minutes and shows a live countdown notification with
 *    "+5 Menit" and "Bekukan Lagi" buttons.
 * 3. Automatically re-freezes the app with the custom "Buka 5 Menit" dialog once 5 minutes expire.
 */
class UltraBatteryWatcherService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var receiverRegistered = false
    private val handlingPackages = mutableSetOf<String>()

    private val unsuspendReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != Intent.ACTION_PACKAGES_UNSUSPENDED) return
            val pkgs = intent.getStringArrayExtra(Intent.EXTRA_CHANGED_PACKAGE_LIST) ?: return
            val app = applicationContext as? YonboxApp ?: return
            val snapshot = app.repository.ultraBattery.value
            if (!snapshot.active) return

            val matched = pkgs.filter { it in snapshot.frozenPackages && it !in snapshot.tempUnlockedUntilMs }
            if (matched.isNotEmpty()) {
                serviceScope.launch {
                    matched.forEach { pkg -> handleDetectedExternalUnlock(app, pkg) }
                    updateNotification(app.repository.ultraBattery.value)
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        registerUnsuspendReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = applicationContext as? YonboxApp
        val snapshot = app?.repository?.ultraBattery?.value ?: UltraBatterySnapshot()

        // Always satisfy startForeground contract first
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
            ACTION_EXTEND_5M -> {
                val pkg = intent.getStringExtra(EXTRA_PKG)
                if (!pkg.isNullOrBlank()) {
                    serviceScope.launch {
                        app.controller.extendTempUnlockFiveMinutes(pkg)
                        val label = resolveLabel(pkg)
                        showToast("$label diperpanjang +5 menit.")
                        updateNotification(app.repository.ultraBattery.value)
                    }
                }
            }
            ACTION_REFREEZE_NOW -> {
                val pkg = intent.getStringExtra(EXTRA_PKG)
                if (!pkg.isNullOrBlank()) {
                    serviceScope.launch {
                        val res = app.controller.refreezeTemporaryApp(pkg)
                        val label = resolveLabel(pkg)
                        showToast(if (res.success) "$label kembali dibekukan." else res.message)
                        updateNotification(app.repository.ultraBattery.value)
                    }
                }
            }
            ACTION_DEACTIVATE_ULTRA -> {
                serviceScope.launch {
                    val res = app.controller.deactivateUltraBattery()
                    showToast(res.message)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        if (!app.repository.ultraBattery.value.active) {
            stopSelf()
            return START_NOT_STICKY
        }

        startMonitorLoop(app)
        return START_STICKY
    }

    private fun startMonitorLoop(app: YonboxApp) {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                val snap = app.repository.ultraBattery.value
                if (!snap.active) {
                    stopSelf()
                    break
                }

                // 1. Check if any frozen app was unsuspended via Android's "Buka 5 Menit" dialog
                for (pkg in snap.frozenPackages) {
                    if (pkg in snap.tempUnlockedUntilMs) continue
                    if (!isPackageCurrentlySuspended(pkg)) {
                        handleDetectedExternalUnlock(app, pkg)
                    }
                }

                // 2. Check if any 5-minute temporary unlock timer has expired -> re-freeze automatically
                val latest = app.repository.ultraBattery.value
                val now = System.currentTimeMillis()
                val expired = latest.tempUnlockedUntilMs.filterValues { deadline -> now >= deadline }.keys.toList()
                for (pkg in expired) {
                    val res = app.controller.refreezeTemporaryApp(pkg)
                    if (res.success) {
                        val label = resolveLabel(pkg)
                        showToast("$label kembali dibekukan oleh Hemat Baterai Ultra.")
                    }
                }

                // 3. Refresh notification text & countdown
                updateNotification(app.repository.ultraBattery.value)

                val hasActiveTimers = app.repository.ultraBattery.value.tempUnlockedUntilMs.isNotEmpty()
                delay(if (hasActiveTimers) 2000L else 3000L)
            }
        }
    }

    private suspend fun handleDetectedExternalUnlock(app: YonboxApp, pkg: String) {
        synchronized(handlingPackages) {
            if (!handlingPackages.add(pkg)) return
        }
        try {
            val snap = app.repository.ultraBattery.value
            if (!snap.active || pkg !in snap.frozenPackages || pkg in snap.tempUnlockedUntilMs) return
            app.controller.registerExternalFiveMinuteUnlock(pkg)
            val label = resolveLabel(pkg)
            showToast("$label dibuka 5 menit — akan dibekukan lagi otomatis.")
        } finally {
            synchronized(handlingPackages) {
                handlingPackages.remove(pkg)
            }
        }
    }

    private fun isPackageCurrentlySuspended(pkg: String): Boolean {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            (info.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
        }.getOrDefault(true)
    }

    private fun updateNotification(snapshot: UltraBatterySnapshot) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.notify(NOTIF_ID, buildNotification(snapshot)) }
    }

    private fun buildNotification(snapshot: UltraBatterySnapshot): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deactivateIntent = serviceActionPendingIntent(ACTION_DEACTIVATE_ULTRA, null, 101)

        val now = System.currentTimeMillis()
        val soonest = snapshot.tempUnlockedUntilMs.entries.minByOrNull { it.value }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_yonbox)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)

        if (soonest != null) {
            val (pkg, deadline) = soonest
            val label = resolveLabel(pkg)
            val remSec = ((deadline - now) / 1000L).coerceAtLeast(0L)
            val mins = remSec / 60L
            val secs = remSec % 60L
            val extraCount = (snapshot.tempUnlockedUntilMs.size - 1).coerceAtLeast(0)
            val extraSuffix = if (extraCount > 0) " (+$extraCount app)" else ""

            builder
                .setContentTitle("Yonbox · $label$extraSuffix")
                .setContentText("Buka sementara · sisa ${mins}m ${secs}d sebelum dibekukan lagi")
                .addAction(0, "+5 Menit", serviceActionPendingIntent(ACTION_EXTEND_5M, pkg, 102))
                .addAction(0, "Bekukan", serviceActionPendingIntent(ACTION_REFREEZE_NOW, pkg, 103))
                .addAction(0, "Matikan Ultra", deactivateIntent)
        } else {
            val frozenCount = snapshot.frozenPackages.size
            val keptCount = snapshot.keptPackages.size
            val text = if (frozenCount > 0) {
                "$frozenCount app dibekukan · $keptCount aktif terus · ketuk app abu-abu untuk Buka 5 Menit"
            } else {
                "Mode Hemat Baterai Ultra aktif · 60Hz & Doze maksimal"
            }
            builder
                .setContentTitle("Yonbox · Hemat Baterai Ultra")
                .setContentText(text)
                .addAction(0, "Matikan & Pulihkan", deactivateIntent)
        }

        return builder.build()
    }

    private fun serviceActionPendingIntent(action: String, pkg: String?, reqCode: Int): PendingIntent {
        val intent = Intent(this, UltraBatteryWatcherService::class.java).apply {
            this.action = action
            if (pkg != null) putExtra(EXTRA_PKG, pkg)
        }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun resolveLabel(pkg: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        }.getOrDefault(pkg)
    }

    private fun showToast(msg: String) {
        CoroutineScope(Dispatchers.Main).launch {
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun registerUnsuspendReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_PACKAGES_UNSUSPENDED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(unsuspendReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(unsuspendReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yonbox Hemat Baterai Ultra",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Status Hemat Baterai Ultra dan timer Buka 5 Menit otomatis"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        if (receiverRegistered) {
            runCatching { unregisterReceiver(unsuspendReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "yonbox_ultra_battery"
        private const val NOTIF_ID = 9033
        private const val ACTION_START = "id.yonbox.app.ULTRA_WATCHER_START"
        private const val ACTION_STOP = "id.yonbox.app.ULTRA_WATCHER_STOP"
        private const val ACTION_EXTEND_5M = "id.yonbox.app.ULTRA_EXTEND_5M"
        private const val ACTION_REFREEZE_NOW = "id.yonbox.app.ULTRA_REFREEZE_NOW"
        private const val ACTION_DEACTIVATE_ULTRA = "id.yonbox.app.ULTRA_DEACTIVATE"
        private const val EXTRA_PKG = "extra_pkg"

        fun start(context: Context) {
            val intent = Intent(context, UltraBatteryWatcherService::class.java).apply {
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

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, UltraBatteryWatcherService::class.java))
            }
        }
    }
}

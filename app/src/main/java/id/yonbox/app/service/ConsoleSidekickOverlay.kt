package id.yonbox.app.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import id.yonbox.app.YonboxApp
import id.yonbox.app.domain.ConsoleModeSnapshot
import id.yonbox.app.ui.console.GameConsoleActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * Polished Yonbox Sidekick — native floating game sidebar active during Yonbox Console:
 * - Zero stock OEM sidebar clash (replaces HyperOS Sidebar & blocked Control Center)
 * - Consistent Yonbox Branding Kit v2 styling (#080F32 Deep Navy, #0554F7 Electric Blue, #FFFFFF White)
 * - Live telemetry cards (Hz, Temp, Battery, Mode)
 * - Live Performance switcher (Adem / Booster + device Refresh Rate Hz)
 * - Quick Hardware Deck: Wi-Fi + Picker, Bluetooth + TWS, Blokir Notif toggle, Clean Screenshot
 * - Custom-styled Brightness & Media Volume sliders
 * - Quick Game Controls: Bersihkan RAM, Rak Konsol (keeps game alive for instant resume), Tutup Game
 * - Floating Window launcher (properly proportioned 9:16 bounds) EXCLUSIVELY for user-excepted apps
 * - 2-tap safe Exit Console footer
 */
class ConsoleSidekickOverlay(
    private val context: Context,
    private val app: YonboxApp,
    private val scope: CoroutineScope,
    private val onRequestExitConsole: () -> Unit
) {
    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var handleView: View? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var isExpanded = false
    private var exitConfirmPending = false
    private var attached = false

    private val dimHandleRunnable = Runnable {
        handleView?.animate()?.alpha(0.35f)?.setDuration(300L)?.start()
    }

    private val resetExitConfirmRunnable = Runnable {
        exitConfirmPending = false
    }

    fun attachIfPermitted() {
        mainHandler.post {
            if (attached) return@post
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
                return@post
            }
            attachHandle()
        }
    }

    fun refreshIfExpanded() {
        mainHandler.post {
            if (isExpanded) {
                hidePanelInternal(animate = false)
                showPanelInternal()
            }
        }
    }

    fun detach() {
        mainHandler.post {
            mainHandler.removeCallbacks(dimHandleRunnable)
            mainHandler.removeCallbacks(resetExitConfirmRunnable)
            hidePanelInternal(animate = false)
            handleView?.let { v -> runCatching { wm.removeView(v) } }
            handleView = null
            handleParams = null
            attached = false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHandle() {
        val overlayType = overlayWindowType()

        val container = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#D9080F32"))
                cornerRadii = floatArrayOf(
                    dpF(12), dpF(12),
                    0f, 0f,
                    0f, 0f,
                    dpF(12), dpF(12)
                )
                setStroke(dp(1), Color.parseColor("#880554F7"))
            }
            alpha = 0.88f
        }

        val glowStrip = View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#3E84FF"))
                cornerRadius = dpF(4)
            }
            layoutParams = FrameLayout.LayoutParams(dp(3), dp(34), Gravity.CENTER)
        }
        container.addView(glowStrip)

        val params = WindowManager.LayoutParams(
            dp(14),
            dp(62),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            x = 0
            y = dp(110)
        }

        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragged = false

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mainHandler.removeCallbacks(dimHandleRunnable)
                    v.animate().alpha(0.98f).setDuration(90L).start()
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (abs(dy) > dp(8)) {
                        dragged = true
                        params.y = (initialY + dy.toInt()).coerceAtLeast(dp(24))
                        runCatching { wm.updateViewLayout(v, params) }
                    } else if (dx < -dp(20)) {
                        dragged = true
                        showPanelInternal()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragged) showPanelInternal() else scheduleHandleDim()
                    true
                }
                else -> false
            }
        }

        val added = runCatching {
            wm.addView(container, params)
            true
        }.getOrDefault(false)
        if (added) {
            handleView = container
            handleParams = params
            attached = true
            scheduleHandleDim()
        }
    }

    private fun scheduleHandleDim() {
        mainHandler.removeCallbacks(dimHandleRunnable)
        mainHandler.postDelayed(dimHandleRunnable, 2600L)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPanelInternal() {
        if (isExpanded) return
        val snapshot = app.repository.consoleSnapshot.value
        if (!snapshot.active) return

        val dm = context.resources.displayMetrics
        val maxPanelH = (dm.heightPixels * 0.90f).toInt()
        val panelW = dp(312).coerceAtMost((dm.widthPixels * 0.88f).toInt())

        val wrapper = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F5080F32"))
                cornerRadius = dpF(20)
                setStroke(dp(1), Color.parseColor("#553E84FF"))
            }
            alpha = 0f
            scaleX = 0.94f
            scaleY = 0.94f
        }

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        scroll.addView(buildPanelContent(snapshot))
        wrapper.addView(
            scroll,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        wrapper.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                hidePanelInternal(animate = true)
                true
            } else false
        }

        val params = WindowManager.LayoutParams(
            panelW,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(12)
            y = 0
        }

        wrapper.measure(
            View.MeasureSpec.makeMeasureSpec(panelW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxPanelH, View.MeasureSpec.AT_MOST)
        )
        if (wrapper.measuredHeight > maxPanelH) {
            params.height = maxPanelH
        }

        val added = runCatching {
            wm.addView(wrapper, params)
            true
        }.getOrDefault(false)

        if (added) {
            panelView = wrapper
            isExpanded = true
            handleView?.visibility = View.GONE
            wrapper.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(160L)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun hidePanelInternal(animate: Boolean) {
        exitConfirmPending = false
        mainHandler.removeCallbacks(resetExitConfirmRunnable)
        val current = panelView ?: return
        panelView = null
        isExpanded = false
        handleView?.visibility = View.VISIBLE
        scheduleHandleDim()

        if (animate) {
            current.animate()
                .alpha(0f)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .setDuration(110L)
                .withEndAction { runCatching { wm.removeView(current) } }
                .start()
        } else {
            runCatching { wm.removeView(current) }
        }
    }

    private fun buildPanelContent(snapshot: ConsoleModeSnapshot): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

        // === 1. Brand Header ===
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        val brandTitle = TextView(context).apply {
            text = "Yonbox"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val sidekickTag = TextView(context).apply {
            text = "SIDEKICK"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = solidPill("#0554F7", radiusDp = 6)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(7) }
        }
        val spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        val activeGameText = snapshot.activeGamePackage?.let { resolveLabel(it) }
        val gamePill = if (activeGameText != null) {
            TextView(context).apply {
                text = activeGameText
                setTextColor(Color.parseColor("#A7F3D0"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(90)
                setPadding(dp(7), dp(2), dp(7), dp(2))
                background = borderedCard("#1F10B981", "#5510B981", radiusDp = 99)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = dp(6) }
            }
        } else null
        val closeCircle = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            background = borderedCard("#18FFFFFF", "#2BFFFFFF", radiusDp = 99)
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            setOnClickListener { hidePanelInternal(animate = true) }
        }
        header.addView(brandTitle)
        header.addView(sidekickTag)
        header.addView(spacer)
        if (gamePill != null) header.addView(gamePill)
        header.addView(closeCircle)
        root.addView(header)

        // === 2. 4-Column Live Telemetry Strip ===
        val (batPct, tempC) = readBatterySnapshot()
        val tempColor = when {
            tempC >= 43f -> "#FCA5A5"
            tempC >= 40f -> "#FCD34D"
            else -> "#6EE7B7"
        }
        val metricsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        metricsRow.addView(makeMetricTile("LAYAR", "${snapshot.options.targetHz}Hz", "#60A5FA"), weightedParams(1f, dp(6)))
        metricsRow.addView(makeMetricTile("SUHU", "${"%.1f".format(Locale.US, tempC)}°C", tempColor), weightedParams(1f, dp(6)))
        metricsRow.addView(makeMetricTile("BATERAI", "$batPct%", "#FFFFFF"), weightedParams(1f, dp(6)))
        metricsRow.addView(
            makeMetricTile(
                "MODE",
                if (snapshot.options.wildBoost) "Booster" else "Adem",
                if (snapshot.options.wildBoost) "#FCD34D" else "#6EE7B7"
            ),
            weightedParams(1f, 0)
        )
        root.addView(metricsRow)

        // === 3. Live Performance Mode & Refresh Rate Switcher ===
        root.addView(makeSectionLabel("PERFORMA & REFRESH RATE"))
        val perfRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        val ademActive = !snapshot.options.wildBoost
        perfRow.addView(
            makeSelectablePill("Adem", ademActive) {
                scope.launch {
                    val res = app.controller.setConsolePerfMode(false, snapshot.options.targetHz)
                    showShortToast(res.message)
                    refreshIfExpanded()
                }
            },
            weightedParams(1f, dp(5))
        )
        perfRow.addView(
            makeSelectablePill("Booster", snapshot.options.wildBoost) {
                scope.launch {
                    val res = app.controller.setConsolePerfMode(true, snapshot.options.targetHz)
                    showShortToast(res.message)
                    refreshIfExpanded()
                }
            },
            weightedParams(1f, dp(8))
        )
        val supportedRates = app.controller.capabilities.supportedRefreshRates
            .filter { it in listOf(60, 90, 120, 144) }
            .ifEmpty { listOf(60) }
            .takeLast(3)
        supportedRates.forEachIndexed { idx, hz ->
            perfRow.addView(
                makeSelectablePill("${hz}Hz", snapshot.options.targetHz == hz) {
                    scope.launch {
                        val res = app.controller.setConsolePerfMode(snapshot.options.wildBoost, hz)
                        showShortToast(res.message)
                        refreshIfExpanded()
                    }
                },
                weightedParams(0.85f, if (idx < supportedRates.lastIndex) dp(4) else 0)
            )
        }
        root.addView(perfRow)

        // === 4. Quick Controls 2x2 Deck (Wi-Fi, Bluetooth, Blokir Notif, Screenshot) ===
        root.addView(makeSectionLabel("KONTROL CEPAT"))
        val wifiOn = isWifiEnabled()
        val btOn = isBluetoothEnabled()
        val dndOn = snapshot.options.focusDnd

        val gridRow1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        gridRow1.addView(
            makeSplitControlCard(
                title = "Wi-Fi",
                subtitle = if (wifiOn) "Aktif" else "Mati",
                active = wifiOn,
                subActionLabel = "Jaringan ›",
                onMainClick = {
                    val next = !isWifiEnabled()
                    scope.launch {
                        app.controller.toggleConsoleWifi(next)
                        delay(450L)
                        refreshIfExpanded()
                    }
                },
                onSubClick = {
                    hidePanelInternal(animate = false)
                    ConsoleGuardService.allowConnectivityPanel(60_000L)
                    openWifiPicker()
                }
            ),
            weightedParams(1f, dp(6))
        )
        gridRow1.addView(
            makeSplitControlCard(
                title = "Bluetooth",
                subtitle = if (btOn) "Aktif" else "Mati",
                active = btOn,
                subActionLabel = "TWS ›",
                onMainClick = {
                    val next = !isBluetoothEnabled()
                    scope.launch {
                        app.controller.toggleConsoleBluetooth(next)
                        delay(450L)
                        refreshIfExpanded()
                    }
                },
                onSubClick = {
                    hidePanelInternal(animate = false)
                    ConsoleGuardService.allowConnectivityPanel(60_000L)
                    openBluetoothPicker()
                }
            ),
            weightedParams(1f, 0)
        )
        root.addView(gridRow1)

        val gridRow2 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        gridRow2.addView(
            makeSimpleControlCard(
                title = "Blokir Notif",
                subtitle = if (dndOn) "Aktif" else "Dijeda",
                active = dndOn
            ) {
                scope.launch {
                    val res = app.controller.toggleConsoleDnd(!dndOn)
                    showShortToast(res.message)
                    refreshIfExpanded()
                }
            },
            weightedParams(1f, dp(6))
        )
        gridRow2.addView(
            makeSimpleControlCard(
                title = "Screenshot",
                subtitle = "Tangkap Layar",
                active = false
            ) {
                hidePanelInternal(animate = false)
                scope.launch {
                    delay(280L)
                    val res = app.controller.captureConsoleScreenshot()
                    showShortToast(res.message)
                }
            },
            weightedParams(1f, 0)
        )
        root.addView(gridRow2)

        // === 5. Custom-Styled Brightness & Media Volume Sliders ===
        val slidersCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = borderedCard("#FF0E1848", "#2B3E84FF", radiusDp = 12)
        }
        val currentBright = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140).coerceIn(15, 255)
        slidersCard.addView(
            makeStyledSliderRow(
                label = "Layar",
                initialPct = ((currentBright * 100) / 255).coerceIn(5, 100)
            ) { pct ->
                val bVal = ((pct * 255) / 100).coerceIn(12, 255)
                scope.launch { app.controller.setConsoleBrightness(bVal) }
            }
        )

        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val maxVol = (am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
        val curVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
        slidersCard.addView(
            makeStyledSliderRow(
                label = "Volume",
                initialPct = ((curVol * 100) / maxVol).coerceIn(0, 100),
                topMarginDp = 6
            ) { pct ->
                val targetVol = ((pct * maxVol) / 100).coerceIn(0, maxVol)
                runCatching { am?.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0) }
            }
        )
        root.addView(
            slidersCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        )

        // === 6. Game Utilities Row (RAM, Rak Konsol, Tutup Game) ===
        val utilsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }
        utilsRow.addView(
            makeUtilityButton("Bersihkan RAM", "#19265E", "#3B4F9A", "#E2E8F0") {
                hidePanelInternal(animate = true)
                scope.launch {
                    val res = app.controller.cleanConsoleBackgroundRam()
                    showShortToast(res.message)
                }
            },
            weightedParams(1f, dp(5))
        )
        utilsRow.addView(
            makeUtilityButton("Rak Konsol", "#142D78", "#553E84FF", "#DBEAFE") {
                hidePanelInternal(animate = false)
                val intent = Intent(context, GameConsoleActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { context.startActivity(intent) }
            },
            weightedParams(1f, dp(5))
        )
        if (!snapshot.activeGamePackage.isNullOrBlank()) {
            utilsRow.addView(
                makeUtilityButton("Tutup Game", "#3B1B2E", "#88EF4444", "#FECACA") {
                    val pkg = snapshot.activeGamePackage
                    hidePanelInternal(animate = false)
                    scope.launch {
                        val res = app.controller.closeGameFromConsole(pkg)
                        showShortToast(res.message)
                        val intent = Intent(context, GameConsoleActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        runCatching { context.startActivity(intent) }
                    }
                },
                weightedParams(1f, 0)
            )
        }
        root.addView(utilsRow)

        // === 7. Excepted Apps — Floating Window Shelf ===
        root.addView(makeSectionLabel("APP PENGECUALIAN · JENDELA MELAYANG"))
        val exceptedPkgs = (snapshot.options.keepBackgroundPackages + snapshot.options.extraConsoleShelfPackages)
            .distinct()
            .sorted()

        if (exceptedPkgs.isEmpty()) {
            val emptyBox = TextView(context).apply {
                text = "Semua app non-game terkunci beku. Tambahkan di Pengecualian Konsol untuk membukanya secara melayang di sini."
                setTextColor(Color.parseColor("#8899C2"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = borderedCard("#FF0E1848", "#22FFFFFF", radiusDp = 12)
            }
            root.addView(emptyBox)
        } else {
            val hScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
            }
            val appRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            exceptedPkgs.forEach { pkg ->
                val tile = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(8), dp(7), dp(8), dp(7))
                    background = borderedCard("#FF101C52", "#333E84FF", radiusDp = 14)
                    layoutParams = LinearLayout.LayoutParams(dp(68), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    }
                    setOnClickListener {
                        hidePanelInternal(animate = false)
                        scope.launch {
                            val res = app.controller.launchFloatingExceptionApp(pkg)
                            if (!res.success) showShortToast(res.message)
                        }
                    }
                }
                val icon = ImageView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
                    runCatching { setImageDrawable(context.packageManager.getApplicationIcon(pkg)) }
                }
                val name = TextView(context).apply {
                    text = resolveLabel(pkg)
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setPadding(0, dp(4), 0, 0)
                }
                tile.addView(icon)
                tile.addView(name)
                appRow.addView(tile)
            }
            hScroll.addView(appRow)
            root.addView(hScroll)
        }

        // === 8. Footer: 2-Tap Exit Yonbox Console ===
        lateinit var exitFooter: TextView
        exitFooter = TextView(context).apply {
            text = "Keluar dari Yonbox Console"
            setTextColor(Color.parseColor("#FECACA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = borderedCard("#2EEf4444", "#88EF4444", radiusDp = 12)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            setOnClickListener {
                if (!exitConfirmPending) {
                    exitConfirmPending = true
                    exitFooter.text = "Ketuk sekali lagi untuk keluar & pulihkan HP"
                    exitFooter.background = borderedCard("#55EF4444", "#FFEF4444", radiusDp = 12)
                    mainHandler.removeCallbacks(resetExitConfirmRunnable)
                    mainHandler.postDelayed(resetExitConfirmRunnable, 3200L)
                } else {
                    hidePanelInternal(animate = false)
                    onRequestExitConsole()
                }
            }
        }
        root.addView(exitFooter)

        return root
    }

    private fun makeSectionLabel(text: String): TextView {
        return TextView(context).apply {
            this.text = text
            setTextColor(Color.parseColor("#8C9EC9"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = 0.08f
            setPadding(dp(2), 0, 0, dp(5))
        }
    }

    private fun makeMetricTile(label: String, value: String, valueHex: String): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(6), dp(4), dp(6))
            background = borderedCard("#FF0E1848", "#223E84FF", radiusDp = 11)
            addView(
                TextView(context).apply {
                    text = label
                    setTextColor(Color.parseColor("#8899C2"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
            )
            addView(
                TextView(context).apply {
                    text = value
                    setTextColor(Color.parseColor(valueHex))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(0, dp(1), 0, 0)
                }
            )
        }
    }

    private fun makeSelectablePill(label: String, selected: Boolean, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(if (selected) Color.WHITE else Color.parseColor("#98A7D1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(7), dp(4), dp(7))
            background = if (selected) {
                borderedCard("#FF0554F7", "#AA60A5FA", radiusDp = 10)
            } else {
                borderedCard("#FF0E1848", "#22FFFFFF", radiusDp = 10)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun makeSplitControlCard(
        title: String,
        subtitle: String,
        active: Boolean,
        subActionLabel: String,
        onMainClick: () -> Unit,
        onSubClick: () -> Unit
    ): View {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(6), dp(8))
            background = if (active) {
                borderedCard("#2E0554F7", "#883E84FF", radiusDp = 12)
            } else {
                borderedCard("#FF0E1848", "#22FFFFFF", radiusDp = 12)
            }
        }
        val left = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { onMainClick() }
            addView(
                TextView(context).apply {
                    text = title
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
            )
            addView(
                TextView(context).apply {
                    text = subtitle
                    setTextColor(Color.parseColor(if (active) "#93C5FD" else "#8899C2"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                }
            )
        }
        val subBtn = TextView(context).apply {
            text = subActionLabel
            setTextColor(Color.parseColor("#DBEAFE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            setPadding(dp(7), dp(5), dp(7), dp(5))
            background = borderedCard("#1FFFFFFF", "#33FFFFFF", radiusDp = 8)
            setOnClickListener { onSubClick() }
        }
        card.addView(left)
        card.addView(subBtn)
        return card
    }

    private fun makeSimpleControlCard(
        title: String,
        subtitle: String,
        active: Boolean,
        onClick: () -> Unit
    ): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = if (active) {
                borderedCard("#2410B981", "#7710B981", radiusDp = 12)
            } else {
                borderedCard("#FF0E1848", "#22FFFFFF", radiusDp = 12)
            }
            setOnClickListener { onClick() }
            addView(
                TextView(context).apply {
                    text = title
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                    typeface = Typeface.DEFAULT_BOLD
                }
            )
            addView(
                TextView(context).apply {
                    text = subtitle
                    setTextColor(Color.parseColor(if (active) "#6EE7B7" else "#8899C2"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                }
            )
        }
    }

    private fun makeStyledSliderRow(
        label: String,
        initialPct: Int,
        topMarginDp: Int = 0,
        onChanged: (Int) -> Unit
    ): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(topMarginDp) }
        }
        val nameTv = TextView(context).apply {
            text = label
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(dp(46), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val pctTv = TextView(context).apply {
            text = "$initialPct%"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(dp(34), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val trackBg = GradientDrawable().apply {
            setColor(Color.parseColor("#253573"))
            cornerRadius = dpF(4)
            setSize(-1, dp(5))
        }
        val trackFill = ClipDrawable(
            GradientDrawable().apply {
                setColor(Color.parseColor("#0554F7"))
                cornerRadius = dpF(4)
                setSize(-1, dp(5))
            },
            Gravity.START,
            ClipDrawable.HORIZONTAL
        )
        val layer = LayerDrawable(arrayOf(trackBg, trackFill)).apply {
            setId(0, android.R.id.background)
            setId(1, android.R.id.progress)
        }
        val thumbDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
            setStroke(dp(2), Color.parseColor("#0554F7"))
            setSize(dp(15), dp(15))
        }
        val seekBar = SeekBar(context).apply {
            max = 100
            progress = initialPct
            progressDrawable = layer
            thumb = thumbDrawable
            splitTrack = false
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(0, dp(26), 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    pctTv.text = "$value%"
                    if (fromUser) onChanged(value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        row.addView(nameTv)
        row.addView(seekBar)
        row.addView(pctTv)
        return row
    }

    private fun makeUtilityButton(
        label: String,
        bgHex: String,
        borderHex: String,
        textHex: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(8), dp(6), dp(8))
            background = borderedCard(bgHex, borderHex, radiusDp = 10)
            setOnClickListener { onClick() }
        }
    }

    private fun openWifiPicker() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        val ok = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!ok) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun openBluetoothPicker() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun isWifiEnabled(): Boolean {
        val wmSvc = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return runCatching { wmSvc?.isWifiEnabled == true }.getOrDefault(false)
    }

    private fun isBluetoothEnabled(): Boolean {
        val bm = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return runCatching { bm?.adapter?.isEnabled == true }.getOrDefault(false)
    }

    private fun readBatterySnapshot(): Pair<Int, Float> {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return 0 to 0f
        val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        return ((lvl * 100f) / scale).toInt() to temp
    }

    private fun resolveLabel(pkg: String): String {
        return runCatching {
            val info = context.packageManager.getApplicationInfo(pkg, 0)
            context.packageManager.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
        }.getOrDefault(pkg)
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun solidPill(bgHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dpF(radiusDp)
        }
    }

    private fun borderedCard(bgHex: String, borderHex: String, radiusDp: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dpF(radiusDp)
            setStroke(dp(1), Color.parseColor(borderHex))
        }
    }

    private fun weightedParams(weight: Float, endMargin: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply {
            marginEnd = endMargin
        }
    }

    private fun showShortToast(msg: String) {
        mainHandler.post { Toast.makeText(context.applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        context.resources.displayMetrics
    ).toInt()

    private fun dpF(v: Int): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        context.resources.displayMetrics
    )
}

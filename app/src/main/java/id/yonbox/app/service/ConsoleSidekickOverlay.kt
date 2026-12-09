package id.yonbox.app.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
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
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import id.yonbox.app.YonboxApp
import id.yonbox.app.domain.ConsoleModeSnapshot
import id.yonbox.app.ui.console.GameConsoleActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

/**
 * Lightweight native WindowManager floating sidebar (**Yonbox Sidekick**) active during Console Mode:
 * - Zero Compose tree overhead when idle (pure Android Views, < 1MB RAM)
 * - Replaces blocked Control Center & OEM sidebars with:
 *   1. Live telemetry (Battery %, Temp °C, Hz)
 *   2. Wi-Fi & Bluetooth toggles + scoped Wi-Fi/BT Picker launcher
 *   3. Screen Brightness slider
 *   4. Floating-window launcher EXCLUSIVELY for user's excepted apps
 *   5. Quick RAM Clean, Back to PS5 Console Shelf, and 2-tap Exit Console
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
        handleView?.animate()?.alpha(0.38f)?.setDuration(300L)?.start()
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
                hidePanelInternal()
                showPanelInternal()
            }
        }
    }

    fun detach() {
        mainHandler.post {
            mainHandler.removeCallbacks(dimHandleRunnable)
            mainHandler.removeCallbacks(resetExitConfirmRunnable)
            hidePanelInternal()
            handleView?.let { v ->
                runCatching { wm.removeView(v) }
            }
            handleView = null
            handleParams = null
            attached = false
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachHandle() {
        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val container = FrameLayout(context).apply {
            val bg = GradientDrawable().apply {
                setColor(Color.parseColor("#CC080F32"))
                cornerRadii = floatArrayOf(
                    dpF(10), dpF(10),
                    0f, 0f,
                    0f, 0f,
                    dpF(10), dpF(10)
                )
                setStroke(dp(1), Color.parseColor("#883E84FF"))
            }
            background = bg
            alpha = 0.85f
        }

        val accentBar = View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#3E84FF"))
                cornerRadius = dpF(4)
            }
            layoutParams = FrameLayout.LayoutParams(dp(4), dp(36), Gravity.CENTER)
        }
        container.addView(accentBar)

        val params = WindowManager.LayoutParams(
            dp(16),
            dp(64),
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            x = 0
            y = dp(120)
        }

        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragged = false

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mainHandler.removeCallbacks(dimHandleRunnable)
                    v.animate().alpha(0.95f).setDuration(100L).start()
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
                    } else if (dx < -dp(22)) {
                        dragged = true
                        showPanelInternal()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!dragged) {
                        showPanelInternal()
                    } else {
                        scheduleHandleDim()
                    }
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
        mainHandler.postDelayed(dimHandleRunnable, 2800L)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPanelInternal() {
        if (isExpanded) return
        val snapshot = app.repository.consoleSnapshot.value
        if (!snapshot.active) return

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val root = buildSidekickPanelView(snapshot)
        root.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                hidePanelInternal()
                true
            } else false
        }

        val params = WindowManager.LayoutParams(
            dp(278),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            x = dp(10)
            y = 0
        }

        val added = runCatching {
            wm.addView(root, params)
            true
        }.getOrDefault(false)

        if (added) {
            panelView = root
            isExpanded = true
            handleView?.visibility = View.GONE
        }
    }

    private fun hidePanelInternal() {
        exitConfirmPending = false
        mainHandler.removeCallbacks(resetExitConfirmRunnable)
        panelView?.let { v ->
            runCatching { wm.removeView(v) }
        }
        panelView = null
        isExpanded = false
        handleView?.visibility = View.VISIBLE
        scheduleHandleDim()
    }

    private fun buildSidekickPanelView(snapshot: ConsoleModeSnapshot): View {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F0080F32"))
                cornerRadius = dpF(18)
                setStroke(dp(1), Color.parseColor("#663E84FF"))
            }
        }

        // === 1. Header Row ===
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "Yonbox Sidekick"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val badge = TextView(context).apply {
            text = "${snapshot.options.targetHz}Hz"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(dp(7), dp(2), dp(7), dp(2))
            background = pillBg("#330554F7", "#663E84FF")
        }
        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#98A7D1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(10), dp(2), dp(2), dp(2))
            setOnClickListener { hidePanelInternal() }
        }
        header.addView(title)
        header.addView(badge)
        header.addView(closeBtn)
        panel.addView(header)

        // === 2. Telemetry Strip ===
        val (batPct, tempC) = readBatterySnapshot()
        val telemetryTv = TextView(context).apply {
            text = "Baterai $batPct% · ${"%.1f".format(Locale.US, tempC)}°C · Isolasi & Blokir Notif Aktif"
            setTextColor(Color.parseColor("#98A7D1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, dp(4), 0, dp(8))
        }
        panel.addView(telemetryTv)

        // === 3. Wi-Fi & Bluetooth Quick Deck (Replaces Blocked Control Center) ===
        val connRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val wifiOn = isWifiEnabled()
        val wifiToggle = makeActionChip(
            label = if (wifiOn) "Wi-Fi ON" else "Wi-Fi OFF",
            bgHex = if (wifiOn) "#330554F7" else "#1FFFFFFF",
            borderHex = if (wifiOn) "#883E84FF" else "#33FFFFFF",
            textHex = if (wifiOn) "#DBEAFE" else "#CBD5E1"
        ) {
            val next = !isWifiEnabled()
            scope.launch {
                app.controller.toggleConsoleWifi(next)
                mainHandler.postDelayed({ refreshIfExpanded() }, 450L)
            }
            showShortToast(if (next) "Menyalakan Wi-Fi..." else "Mematikan Wi-Fi...")
        }
        val wifiPick = makeActionChip(
            label = "Pilih",
            bgHex = "#1AFFFFFF",
            borderHex = "#33FFFFFF",
            textHex = "#FFFFFF"
        ) {
            hidePanelInternal()
            ConsoleGuardService.allowConnectivityPanel(60_000L)
            openWifiPicker()
        }

        val btOn = isBluetoothEnabled()
        val btToggle = makeActionChip(
            label = if (btOn) "BT ON" else "BT OFF",
            bgHex = if (btOn) "#330554F7" else "#1FFFFFFF",
            borderHex = if (btOn) "#883E84FF" else "#33FFFFFF",
            textHex = if (btOn) "#DBEAFE" else "#CBD5E1"
        ) {
            val next = !isBluetoothEnabled()
            scope.launch {
                app.controller.toggleConsoleBluetooth(next)
                mainHandler.postDelayed({ refreshIfExpanded() }, 450L)
            }
            showShortToast(if (next) "Menyalakan Bluetooth..." else "Mematikan Bluetooth...")
        }
        val btPick = makeActionChip(
            label = "TWS",
            bgHex = "#1AFFFFFF",
            borderHex = "#33FFFFFF",
            textHex = "#FFFFFF"
        ) {
            hidePanelInternal()
            ConsoleGuardService.allowConnectivityPanel(60_000L)
            openBluetoothPicker()
        }

        connRow.addView(wifiToggle, weightedParams(1.25f, endMargin = dp(4)))
        connRow.addView(wifiPick, weightedParams(0.75f, endMargin = dp(6)))
        connRow.addView(btToggle, weightedParams(1.1f, endMargin = dp(4)))
        connRow.addView(btPick, weightedParams(0.75f, endMargin = 0))
        panel.addView(connRow)

        // === 4. Brightness Slider ===
        val brightRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(6))
        }
        val brightLabel = TextView(context).apply {
            text = "Layar"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, dp(6), 0)
        }
        val currentBright = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140).coerceIn(15, 255)
        val seekBar = SeekBar(context).apply {
            max = 245
            progress = (currentBright - 10).coerceIn(0, 245)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val bVal = (value + 10).coerceIn(10, 255)
                        scope.launch { app.controller.setConsoleBrightness(bVal) }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        brightRow.addView(brightLabel)
        brightRow.addView(seekBar)
        panel.addView(brightRow)

        // === 5. Floating Window Exceptions Shelf (EXCLUSIVELY user-excepted apps) ===
        val sectionTitle = TextView(context).apply {
            text = "APP PENGECUALIAN (FLOATING WINDOW)"
            setTextColor(Color.parseColor("#98A7D1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(0, dp(4), 0, dp(6))
        }
        panel.addView(sectionTitle)

        val exceptedPkgs = (snapshot.options.keepBackgroundPackages + snapshot.options.extraConsoleShelfPackages)
            .distinct()
            .sorted()

        if (exceptedPkgs.isEmpty()) {
            val emptyHint = TextView(context).apply {
                text = "Semua app non-game terkunci beku. Tambahkan di Pengecualian Konsol untuk akses melayang di sini."
                setTextColor(Color.parseColor("#7D8EB8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = pillBg("#14FFFFFF", "#22FFFFFF", radiusDp = 12)
            }
            panel.addView(emptyHint)
        } else {
            val scroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
            }
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            exceptedPkgs.forEach { pkg ->
                val item = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_HORIZONTAL
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    background = pillBg("#18FFFFFF", "#2EFFFFFF", radiusDp = 12)
                    layoutParams = LinearLayout.LayoutParams(dp(62), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                        marginEnd = dp(6)
                    }
                    setOnClickListener {
                        hidePanelInternal()
                        scope.launch {
                            val res = app.controller.launchFloatingExceptionApp(pkg)
                            if (!res.success) showShortToast(res.message)
                        }
                    }
                }
                val iconView = ImageView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                    runCatching { setImageDrawable(context.packageManager.getApplicationIcon(pkg)) }
                }
                val labelView = TextView(context).apply {
                    text = resolveLabel(pkg)
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setPadding(0, dp(4), 0, 0)
                }
                item.addView(iconView)
                item.addView(labelView)
                row.addView(item)
            }
            scroll.addView(row)
            panel.addView(scroll)
        }

        // === 6. Quick Actions Row: RAM, Konsol, 2-Tap Keluar ===
        val actionsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        val ramBtn = makeActionChip("RAM", "#1FFFFFFF", "#33FFFFFF", "#FFFFFF") {
            hidePanelInternal()
            scope.launch {
                val res = app.controller.cleanConsoleBackgroundRam()
                showShortToast(res.message)
            }
        }
        val consoleBtn = makeActionChip("Rak PS5", "#330554F7", "#883E84FF", "#DBEAFE") {
            hidePanelInternal()
            val intent = Intent(context, GameConsoleActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            runCatching { context.startActivity(intent) }
        }
        lateinit var exitBtn: TextView
        exitBtn = makeActionChip("Keluar", "#33EF4444", "#AAEF4444", "#FECACA") {
            if (!exitConfirmPending) {
                exitConfirmPending = true
                exitBtn.text = "Tap Lagi!"
                mainHandler.removeCallbacks(resetExitConfirmRunnable)
                mainHandler.postDelayed(resetExitConfirmRunnable, 3000L)
            } else {
                hidePanelInternal()
                onRequestExitConsole()
            }
        }
        actionsRow.addView(ramBtn, weightedParams(1f, endMargin = dp(6)))
        actionsRow.addView(consoleBtn, weightedParams(1f, endMargin = dp(6)))
        actionsRow.addView(exitBtn, weightedParams(1.05f, endMargin = 0))
        panel.addView(actionsRow)

        return panel
    }

    private fun openWifiPicker() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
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

    private fun makeActionChip(
        label: String,
        bgHex: String,
        borderHex: String,
        textHex: String,
        onClick: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), dp(7))
            background = pillBg(bgHex, borderHex, radiusDp = 10)
            setOnClickListener { onClick() }
        }
    }

    private fun pillBg(bgHex: String, borderHex: String, radiusDp: Int = 99): GradientDrawable {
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

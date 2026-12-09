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
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
 * Ultra-minimal, compact Yonbox Sidekick floating mini-dock (~214dp wide):
 * - Slim unobtrusive edge handle (10dp × 44dp, draggable vertically, auto-dims)
 * - Compact 1-line status header (Hz · °C · %)
 * - Compact 4-pill quick row: Wi-Fi (tap toggle / hold picker), BT (tap toggle / hold TWS), RAM, Notif
 * - Slim screen brightness bar
 * - Compact excepted-app icons row (only rendered when exceptions exist) -> opens 9:16 Floating Window
 * - Compact 2-button footer: Konsol (keeps game alive) + Keluar (2-tap safe exit)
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
        handleView?.animate()?.alpha(0.30f)?.setDuration(280L)?.start()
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
        val container = FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC080F32"))
                cornerRadii = floatArrayOf(
                    dpF(10), dpF(10),
                    0f, 0f,
                    0f, 0f,
                    dpF(10), dpF(10)
                )
                setStroke(dp(1), Color.parseColor("#800554F7"))
            }
            alpha = 0.85f
        }

        val glowStrip = View(context).apply {
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#3E84FF"))
                cornerRadius = dpF(3)
            }
            layoutParams = FrameLayout.LayoutParams(dp(2.5f), dp(24), Gravity.CENTER)
        }
        container.addView(glowStrip)

        val params = WindowManager.LayoutParams(
            dp(11),
            dp(46),
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.END or Gravity.TOP
            x = 0
            y = dp(128)
        }

        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var dragged = false

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    mainHandler.removeCallbacks(dimHandleRunnable)
                    v.animate().alpha(0.96f).setDuration(80L).start()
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
                    } else if (dx < -dp(18)) {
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
        mainHandler.postDelayed(dimHandleRunnable, 2400L)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showPanelInternal() {
        if (isExpanded) return
        val snapshot = app.repository.consoleSnapshot.value
        if (!snapshot.active) return

        val panel = buildCompactMiniDock(snapshot).apply {
            alpha = 0f
            scaleX = 0.93f
            scaleY = 0.93f
        }

        panel.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                hidePanelInternal(animate = true)
                true
            } else false
        }

        val params = WindowManager.LayoutParams(
            dp(218),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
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
            wm.addView(panel, params)
            true
        }.getOrDefault(false)

        if (added) {
            panelView = panel
            isExpanded = true
            handleView?.visibility = View.GONE
            panel.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(140L)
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
                .scaleX(0.94f)
                .scaleY(0.94f)
                .setDuration(100L)
                .withEndAction { runCatching { wm.removeView(current) } }
                .start()
        } else {
            runCatching { wm.removeView(current) }
        }
    }

    private fun buildCompactMiniDock(snapshot: ConsoleModeSnapshot): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = borderedCard("#F2080F32", "#553E84FF", radiusDp = 16)
        }

        // 1. Minimal 1-Line Header (Yonbox · Hz · °C · % · ✕)
        val (batPct, tempC) = readBatterySnapshot()
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(7))
        }
        val title = TextView(context).apply {
            text = "Yonbox"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val stats = TextView(context).apply {
            text = "${snapshot.options.targetHz}Hz · ${"%.0f".format(Locale.US, tempC)}° · $batPct%"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
                marginEnd = dp(6)
            }
        }
        val close = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#98A7D1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            background = borderedCard("#18FFFFFF", "#26FFFFFF", radiusDp = 99)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20))
            setOnClickListener { hidePanelInternal(animate = true) }
        }
        header.addView(title)
        header.addView(stats)
        header.addView(close)
        root.addView(header)

        // 2. Compact 4-Pill Quick Row (Wi-Fi, BT, Notif, RAM)
        // Tap Wi-Fi / BT = toggle ON/OFF; Long-Press Wi-Fi / BT = open Wi-Fi / TWS Picker!
        val wifiOn = isWifiEnabled()
        val btOn = isBluetoothEnabled()
        val dndOn = snapshot.options.focusDnd

        val row1 = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        val wifiChip = makeMiniChip(
            label = "Wi-Fi",
            active = wifiOn,
            onClick = {
                val next = !isWifiEnabled()
                scope.launch {
                    app.controller.toggleConsoleWifi(next)
                    delay(400L)
                    refreshIfExpanded()
                }
            },
            onLongClick = {
                hidePanelInternal(animate = false)
                ConsoleGuardService.allowConnectivityPanel(60_000L)
                openWifiPicker()
            }
        )
        val btChip = makeMiniChip(
            label = "BT",
            active = btOn,
            onClick = {
                val next = !isBluetoothEnabled()
                scope.launch {
                    app.controller.toggleConsoleBluetooth(next)
                    delay(400L)
                    refreshIfExpanded()
                }
            },
            onLongClick = {
                hidePanelInternal(animate = false)
                ConsoleGuardService.allowConnectivityPanel(60_000L)
                openBluetoothPicker()
            }
        )
        val notifChip = makeMiniChip(
            label = "Notif",
            active = dndOn,
            activeBg = "#2610B981",
            activeBorder = "#8010B981",
            activeText = "#6EE7B7",
            onClick = {
                scope.launch {
                    val res = app.controller.toggleConsoleDnd(!dndOn)
                    showShortToast(res.message)
                    refreshIfExpanded()
                }
            }
        )
        val ramChip = makeMiniChip(
            label = "RAM",
            active = false,
            onClick = {
                hidePanelInternal(animate = true)
                scope.launch {
                    val res = app.controller.cleanConsoleBackgroundRam()
                    showShortToast(res.message)
                }
            }
        )
        row1.addView(wifiChip, weightedParams(1f, dp(4)))
        row1.addView(btChip, weightedParams(0.85f, dp(4)))
        row1.addView(notifChip, weightedParams(0.95f, dp(4)))
        row1.addView(ramChip, weightedParams(0.85f, 0))
        root.addView(row1)

        // 3. Slim 1-Row Brightness Slider
        val currentBright = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 140)
        }.getOrDefault(140).coerceIn(15, 255)
        root.addView(makeSlimBrightnessRow(((currentBright * 100) / 255).coerceIn(5, 100)))

        // 4. Compact Excepted Apps Floating Strip (ONLY shown when user added exception apps)
        val exceptedPkgs = (snapshot.options.keepBackgroundPackages + snapshot.options.extraConsoleShelfPackages)
            .distinct()
            .sorted()
        if (exceptedPkgs.isNotEmpty()) {
            val hScroll = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                setPadding(0, dp(6), 0, dp(2))
            }
            val iconRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            exceptedPkgs.forEach { pkg ->
                val iconWrap = FrameLayout(context).apply {
                    setPadding(dp(5), dp(5), dp(5), dp(5))
                    background = borderedCard("#FF101C52", "#333E84FF", radiusDp = 10)
                    layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply {
                        marginEnd = dp(5)
                    }
                    setOnClickListener {
                        hidePanelInternal(animate = false)
                        scope.launch {
                            val res = app.controller.launchFloatingExceptionApp(pkg)
                            if (!res.success) showShortToast(res.message)
                        }
                    }
                }
                val iv = ImageView(context).apply {
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                    runCatching { setImageDrawable(context.packageManager.getApplicationIcon(pkg)) }
                }
                iconWrap.addView(iv)
                iconRow.addView(iconWrap)
            }
            hScroll.addView(iconRow)
            root.addView(hScroll)
        }

        // 5. Compact 2-Button Footer (Konsol + 2-Tap Keluar)
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(7), 0, 0)
        }
        val consoleBtn = TextView(context).apply {
            text = "Konsol"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = borderedCard("#FF0554F7", "#8860A5FA", radiusDp = 9)
            setOnClickListener {
                hidePanelInternal(animate = false)
                val intent = Intent(context, GameConsoleActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { context.startActivity(intent) }
            }
        }
        lateinit var exitBtn: TextView
        exitBtn = TextView(context).apply {
            text = "Keluar"
            setTextColor(Color.parseColor("#FECACA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = borderedCard("#2EEf4444", "#88EF4444", radiusDp = 9)
            setOnClickListener {
                if (!exitConfirmPending) {
                    exitConfirmPending = true
                    exitBtn.text = "Tap Lagi"
                    exitBtn.background = borderedCard("#55EF4444", "#FFEF4444", radiusDp = 9)
                    mainHandler.removeCallbacks(resetExitConfirmRunnable)
                    mainHandler.postDelayed(resetExitConfirmRunnable, 3000L)
                } else {
                    hidePanelInternal(animate = false)
                    onRequestExitConsole()
                }
            }
        }
        footer.addView(consoleBtn, weightedParams(1f, dp(5)))
        footer.addView(exitBtn, weightedParams(1f, 0))
        root.addView(footer)

        // Subtle micro-tip for long-press Wi-Fi/BT
        val tip = TextView(context).apply {
            text = "Tahan Wi-Fi / BT untuk pilih jaringan"
            setTextColor(Color.parseColor("#6E7FA8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, 0)
        }
        root.addView(tip)

        return root
    }

    private fun makeMiniChip(
        label: String,
        active: Boolean,
        activeBg: String = "#330554F7",
        activeBorder: String = "#883E84FF",
        activeText: String = "#DBEAFE",
        onClick: () -> Unit,
        onLongClick: (() -> Unit)? = null
    ): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(if (active) activeText else "#98A7D1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            gravity = Gravity.CENTER
            setPadding(dp(2), dp(6), dp(2), dp(6))
            background = if (active) {
                borderedCard(activeBg, activeBorder, radiusDp = 8)
            } else {
                borderedCard("#FF0E1848", "#22FFFFFF", radiusDp = 8)
            }
            setOnClickListener { onClick() }
            if (onLongClick != null) {
                setOnLongClickListener {
                    onLongClick()
                    true
                }
            }
        }
    }

    private fun makeSlimBrightnessRow(initialPct: Int): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = borderedCard("#FF0E1848", "#223E84FF", radiusDp = 9)
        }
        val label = TextView(context).apply {
            text = "☀"
            setTextColor(Color.parseColor("#93C5FD"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        val pctTv = TextView(context).apply {
            text = "$initialPct%"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(dp(28), LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        val trackBg = GradientDrawable().apply {
            setColor(Color.parseColor("#253573"))
            cornerRadius = dpF(3)
            setSize(-1, dp(4))
        }
        val trackFill = ClipDrawable(
            GradientDrawable().apply {
                setColor(Color.parseColor("#0554F7"))
                cornerRadius = dpF(3)
                setSize(-1, dp(4))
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
            setStroke(dp(1.5f), Color.parseColor("#0554F7"))
            setSize(dp(12), dp(12))
        }
        val seekBar = SeekBar(context).apply {
            max = 100
            progress = initialPct
            progressDrawable = layer
            thumb = thumbDrawable
            splitTrack = false
            setPadding(dp(6), dp(2), dp(6), dp(2))
            layoutParams = LinearLayout.LayoutParams(0, dp(20), 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                    pctTv.text = "$value%"
                    if (fromUser) {
                        val bVal = ((value * 255) / 100).coerceIn(12, 255)
                        scope.launch { app.controller.setConsoleBrightness(bVal) }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) = Unit
                override fun onStopTrackingTouch(sb: SeekBar?) = Unit
            })
        }
        row.addView(label)
        row.addView(seekBar)
        row.addView(pctTv)
        return row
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

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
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

    private fun dp(v: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v,
        context.resources.displayMetrics
    ).toInt()

    private fun dpF(v: Int): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        v.toFloat(),
        context.resources.displayMetrics
    )
}

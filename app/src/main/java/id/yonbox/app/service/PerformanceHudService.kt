package id.yonbox.app.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Choreographer
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import id.yonbox.app.BuildConfig
import id.yonbox.app.MainActivity
import id.yonbox.app.R
import id.yonbox.app.domain.NativeSystemHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight 100% No-ADB Floating Performance HUD Overlay:
 * Displays live refresh rate / Choreographer FPS, battery temperature, power draw (W),
 * battery %, and available RAM in a sleek draggable pill over any game.
 */
class PerformanceHudService : Service() {

    private var wm: WindowManager? = null
    private var hudView: View? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var primaryText: TextView? = null
    private var secondaryText: TextView? = null
    private var expanded = true

    private val mainHandler = Handler(Looper.getMainLooper())
    private var frameCount = 0
    private var windowStartNs = 0L
    private var measuredFps = 0
    private var running = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (windowStartNs == 0L) {
                windowStartNs = frameTimeNanos
                frameCount = 0
            } else {
                frameCount++
                val elapsedNs = frameTimeNanos - windowStartNs
                if (elapsedNs >= 1_000_000_000L) {
                    measuredFps = ((frameCount * 1_000_000_000.0) / elapsedNs).roundToInt().coerceIn(1, 240)
                    windowStartNs = frameTimeNanos
                    frameCount = 0
                }
            }
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            updateHudText()
            mainHandler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopHudAndSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopHudAndSelf()
            return START_NOT_STICKY
        }

        if (!running) {
            running = true
            _isActive.value = true
            attachOverlay()
            Choreographer.getInstance().postFrameCallback(frameCallback)
            mainHandler.post(refreshRunnable)
        }
        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        val windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        wm = windowManager
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedX = prefs.getInt(KEY_X, dp(12))
        val savedY = prefs.getInt(KEY_Y, dp(42))

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(5), dp(8), dp(5))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CC080F32"))
                cornerRadius = dp(99).toFloat()
                setStroke(dp(1), Color.parseColor("#553E84FF"))
            }
        }

        val textStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val line1 = TextView(this).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            text = "--Hz · --°C"
        }
        val line2 = TextView(this).apply {
            setTextColor(Color.parseColor("#B8C7E8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
            typeface = Typeface.MONOSPACE
            text = "--% · --W · --G"
        }
        primaryText = line1
        secondaryText = line2

        textStack.addView(line1)
        textStack.addView(line2)
        container.addView(textStack)

        val closeBtn = TextView(this).apply {
            text = "×"
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), 0, dp(2), 0)
            setOnClickListener { stopHudAndSelf() }
        }
        container.addView(closeBtn)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedX
            y = savedY
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        container.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).roundToInt()
                    val dy = (event.rawY - downY).roundToInt()
                    if (abs(dx) > dp(4) || abs(dy) > dp(4)) {
                        moved = true
                    }
                    if (moved) {
                        params.x = (startX + dx).coerceAtLeast(0)
                        params.y = (startY + dy).coerceAtLeast(0)
                        runCatching { windowManager.updateViewLayout(v, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        prefs.edit().putInt(KEY_X, params.x).putInt(KEY_Y, params.y).apply()
                    } else {
                        expanded = !expanded
                        secondaryText?.visibility = if (expanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            hudView = container
            hudParams = params
        }
    }

    private fun updateHudText() {
        val displayHz = runCatching {
            val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            dm?.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate?.roundToInt() ?: 60
        }.getOrDefault(60)

        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tempC = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val lvl = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = (batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val pct = ((lvl * 100f) / scale).roundToInt()
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val power = NativeSystemHelper.readBatteryPowerMetrics(this, voltageMv)
        val (availRamGb, _) = NativeSystemHelper.readMemoryGb(this)

        val fpsDisplay = if (measuredFps > 0) "${measuredFps}fps/${displayHz}Hz" else "${displayHz}Hz"
        val tempStr = String.format(Locale.US, "%.1f°C", tempC)
        primaryText?.text = "$fpsDisplay · $tempStr"
        primaryText?.setTextColor(
            when {
                tempC >= 43f -> Color.parseColor("#FF7A7A")
                tempC >= 40f -> Color.parseColor("#FCD34D")
                else -> Color.parseColor("#6EE7B7")
            }
        )

        val wattStr = if (power.powerWatts > 0.05f) String.format(Locale.US, "%.1fW", power.powerWatts) else "--W"
        val ramStr = if (availRamGb > 0f) String.format(Locale.US, "%.1fG", availRamGb) else "--G"
        secondaryText?.text = "$pct% · $wattStr · RAM $ramStr"
    }

    private fun stopHudAndSelf() {
        running = false
        _isActive.value = false
        mainHandler.removeCallbacks(refreshRunnable)
        runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
        hudView?.let { v -> runCatching { wm?.removeView(v) } }
        hudView = null
        hudParams = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        _isActive.value = false
        mainHandler.removeCallbacks(refreshRunnable)
        runCatching { Choreographer.getInstance().removeFrameCallback(frameCallback) }
        hudView?.let { v -> runCatching { wm?.removeView(v) } }
        hudView = null
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            20,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            21,
            Intent(this, PerformanceHudService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_yonbox)
            .setContentTitle("Monitor HUD Yonbox Aktif")
            .setContentText("Menampilkan FPS/Hz, suhu, daya & RAM di layar")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, "Tutup HUD", stopPending)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yonbox Monitor HUD",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Overlay monitor FPS, suhu baterai, daya & RAM tanpa ADB"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()
    }

    companion object {
        private const val CHANNEL_ID = "yonbox_perf_hud"
        private const val NOTIF_ID = 9066
        private const val PREFS_NAME = "yonbox_hud_prefs"
        private const val KEY_X = "hud_x"
        private const val KEY_Y = "hud_y"
        private const val ACTION_START = "${BuildConfig.APPLICATION_ID}.HUD_START"
        private const val ACTION_STOP = "${BuildConfig.APPLICATION_ID}.HUD_STOP"

        private val _isActive = MutableStateFlow(false)
        val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, PerformanceHudService::class.java).apply { action = ACTION_START }
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PerformanceHudService::class.java).apply { action = ACTION_STOP }
            runCatching { context.startService(intent) }
        }
    }
}

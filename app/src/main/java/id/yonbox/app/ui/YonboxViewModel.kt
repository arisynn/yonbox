package id.yonbox.app.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.WindowManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.yonbox.app.YonboxApp
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.InstalledAppInfo
import id.yonbox.app.data.ThemeMode
import id.yonbox.app.domain.ActionOutcome
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.shell.BackendPreference
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class YonboxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YonboxApp
    val repository = app.repository
    val shizuku = app.shizukuExecutor
    val wirelessAdb = app.wirelessAdbExecutor
    val hybrid = app.hybridExecutor
    val controller = app.controller
    val capabilities = controller.capabilities

    val profiles = repository.profiles
    val whitelist = repository.whitelist
    val themeMode = repository.themeMode
    val backendPreference = hybrid.preference
    val logs = hybrid.logs

    val activeBackend: StateFlow<ActiveBackend> = combine(
        shizuku.state,
        wirelessAdb.state,
        hybrid.preference
    ) { _, _, _ ->
        hybrid.resolveActiveBackend()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, hybrid.resolveActiveBackend())

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _telemetry = MutableStateFlow(readInitialDisplayTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyLabel = MutableStateFlow<String?>(null)
    val busyLabel: StateFlow<String?> = _busyLabel.asStateFlow()

    private val _focusDndActive = MutableStateFlow(false)
    val focusDndActive: StateFlow<Boolean> = _focusDndActive.asStateFlow()

    private val _events = MutableSharedFlow<ActionOutcome>(extraBufferCapacity = 8)
    val events: SharedFlow<ActionOutcome> = _events.asSharedFlow()

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            val pct = ((level * 100f) / scale).roundToInt()
            val display = readDisplayMetrics()
            _telemetry.update {
                it.copy(
                    batteryTempC = tempTenths / 10f,
                    batteryLevel = pct,
                    isCharging = charging,
                    displayWidth = display.first,
                    displayHeight = display.second,
                    refreshRateHz = display.third
                )
            }
        }
    }

    init {
        registerBatteryReceiver()
        refreshInstalledApps()
        wirelessAdb.startMdnsDiscovery()
    }

    private fun registerBatteryReceiver() {
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(batteryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            app.registerReceiver(batteryReceiver, filter)
        }
        batteryReceiver.onReceive(app, sticky)
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { app.unregisterReceiver(batteryReceiver) }
        wirelessAdb.stopMdnsDiscovery()
    }

    fun refreshInstalledApps() {
        viewModelScope.launch {
            _installedApps.value = repository.loadLaunchableApps()
        }
    }

    fun cycleThemeMode() {
        val next = when (themeMode.value) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        repository.setThemeMode(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        repository.setThemeMode(mode)
    }

    fun setBackendPreference(pref: BackendPreference) {
        repository.setBackendPreference(pref)
        hybrid.setPreference(pref)
    }

    fun addTargetApp(appInfo: InstalledAppInfo) {
        val existing = profiles.value.any { it.packageName == appInfo.packageName }
        if (!existing) {
            repository.upsertProfile(
                AppProfile(
                    packageName = appInfo.packageName,
                    appLabel = appInfo.label
                )
            )
        }
    }

    fun removeTargetApp(packageName: String) {
        repository.removeProfile(packageName)
    }

    fun applyProfile(profile: AppProfile, launchAfter: Boolean) = runBusy(
        if (launchAfter) "Menerapkan & membuka ${profile.appLabel}..." else "Menerapkan profil ${profile.appLabel}..."
    ) {
        val outcome = controller.applyProfile(profile, launchAfter)
        if (outcome.success && launchAfter && profile.enableDndOnLaunch) {
            _focusDndActive.value = true
        }
        refreshDisplayTelemetryOnly()
        outcome
    }

    fun resetProfile(profile: AppProfile) = runBusy("Reset ${profile.appLabel}...") {
        controller.resetProfile(profile)
    }

    fun optimizeArt(profile: AppProfile) = runBusy("Optimasi ART Anti-Stutter ${profile.appLabel}...") {
        controller.optimizeArt(profile)
    }

    fun setSessionCoolHz(hz: Int) = runBusy("Mengunci Mode Adem ${hz}Hz...") {
        val res = controller.setSessionCoolHz(hz)
        refreshDisplayTelemetryOnly()
        res
    }

    fun setSessionWildBoost(hz: Int) = runBusy("Mengaktifkan Booster ${hz}Hz...") {
        val res = controller.setSessionWildBoost(hz)
        refreshDisplayTelemetryOnly()
        res
    }

    fun toggleFocusDnd() = runBusy("Mengubah Focus DND...") {
        val next = !_focusDndActive.value
        val res = controller.setFocusDnd(next)
        if (res.success) _focusDndActive.value = next
        res
    }

    fun cleanBackground(targetPackage: String? = null) = runBusy("Membersihkan aplikasi background...") {
        controller.cleanBackground(targetPackage)
    }

    fun restoreSessionNormal() = runBusy("Memulihkan ke normal...") {
        val res = controller.restoreSessionNormal()
        if (res.success) _focusDndActive.value = false
        refreshDisplayTelemetryOnly()
        res
    }

    fun refreshThermalAndPing() {
        viewModelScope.launch {
            refreshDisplayTelemetryOnly()
            val ping = controller.measureNetworkPing()
            val headroom = if (activeBackend.value != ActiveBackend.NONE) {
                controller.readThermalHeadroom()
            } else null
            _telemetry.update {
                it.copy(
                    pingMs = ping?.first ?: it.pingMs,
                    jitterMs = ping?.second ?: it.jitterMs,
                    thermalHeadroom = headroom ?: it.thermalHeadroom
                )
            }
        }
    }

    fun pairWirelessAdb(host: String, port: Int, code: String) = runBusy("Pairing Wireless ADB...") {
        val (ok, msg) = wirelessAdb.pair(host, port, code)
        ActionOutcome(ok, msg)
    }

    fun autoConnectWirelessAdb() = runBusy("Menghubungkan Wireless ADB...") {
        val (ok, msg) = wirelessAdb.autoConnect()
        ActionOutcome(ok, msg)
    }

    fun connectManualWirelessAdb(host: String, port: Int) = runBusy("Menghubungkan ke $host:$port...") {
        val (ok, msg) = wirelessAdb.connectManual(host, port)
        ActionOutcome(ok, msg)
    }

    fun disconnectWirelessAdb() {
        viewModelScope.launch {
            wirelessAdb.disconnect()
            _events.tryEmit(ActionOutcome(true, "Wireless ADB diputuskan."))
        }
    }

    fun requestShizuku() {
        shizuku.requestPermission()
    }

    fun toggleWhitelist(pkg: String) {
        repository.toggleWhitelist(pkg)
    }

    private fun runBusy(label: String, block: suspend () -> ActionOutcome) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = label
            try {
                val outcome = block()
                _events.tryEmit(outcome)
            } catch (t: Throwable) {
                _events.tryEmit(ActionOutcome(false, t.message ?: "Terjadi kesalahan."))
            } finally {
                _isBusy.value = false
                _busyLabel.value = null
            }
        }
    }

    private fun refreshDisplayTelemetryOnly() {
        val display = readDisplayMetrics()
        _telemetry.update {
            it.copy(
                displayWidth = display.first,
                displayHeight = display.second,
                refreshRateHz = display.third
            )
        }
    }

    private fun readInitialDisplayTelemetry(): DeviceTelemetry {
        val d = readDisplayMetrics()
        return DeviceTelemetry(displayWidth = d.first, displayHeight = d.second, refreshRateHz = d.third)
    }

    private fun readDisplayMetrics(): Triple<Int, Int, Int> {
        return runCatching {
            val dm = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            val hz = display?.refreshRate?.roundToInt() ?: 60
            val metrics = DisplayMetrics()
            if (display != null) {
                @Suppress("DEPRECATION")
                display.getRealMetrics(metrics)
            } else {
                val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(metrics)
            }
            val shortSide = minOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(360)
            val longSide = maxOf(metrics.widthPixels, metrics.heightPixels).coerceAtLeast(640)
            Triple(shortSide, longSide, hz)
        }.getOrDefault(Triple(1080, 2400, 60))
    }
}

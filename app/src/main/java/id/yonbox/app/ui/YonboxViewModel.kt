package id.yonbox.app.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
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
import id.yonbox.app.domain.ConsoleModeOptions
import id.yonbox.app.domain.FeatureAccess
import id.yonbox.app.domain.NativeSystemHelper
import id.yonbox.app.service.PairingNotificationService
import id.yonbox.app.service.PerformanceHudService
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.shell.BackendPreference
import id.yonbox.app.update.ReleaseUpdateInfo
import id.yonbox.app.update.UpdateCheckResult
import id.yonbox.app.update.UpdateChecker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val note: String) : UpdateUiState
    data class ForceUpdateRequired(
        val info: ReleaseUpdateInfo,
        val isDownloading: Boolean = false,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val downloadedApk: File? = null,
        val errorMessage: String? = null
    ) : UpdateUiState
}

class YonboxViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as YonboxApp
    val repository = app.repository
    val shizuku = app.shizukuExecutor
    val wirelessAdb = app.wirelessAdbExecutor
    val hybrid = app.hybridExecutor
    val controller = app.controller
    val capabilities = controller.capabilities

    val profiles = repository.profiles
    val hiddenPackages = repository.hiddenPackages
    val whitelist = repository.whitelist
    val themeMode = repository.themeMode
    val ultraBattery = repository.ultraBattery
    val ultraKeepPackages = repository.ultraKeepPackages
    val consoleSnapshot = repository.consoleSnapshot
    val consoleOptions = repository.consoleOptions
    val logs = hybrid.logs

    val signingSha256: String by lazy { readAppSigningSha256() }

    val activeBackend: StateFlow<ActiveBackend> = combine(
        shizuku.state,
        wirelessAdb.state,
        hybrid.preference
    ) { _, _, _ ->
        hybrid.resolveActiveBackend()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, hybrid.resolveActiveBackend())

    val isPremiumUnlocked: StateFlow<Boolean> = activeBackend
        .map { FeatureAccess.isPremiumUnlocked(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, FeatureAccess.isPremiumUnlocked(hybrid.resolveActiveBackend()))

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _gameFpsHints = MutableStateFlow<Map<String, Int>>(emptyMap())
    val gameFpsHints: StateFlow<Map<String, Int>> = _gameFpsHints.asStateFlow()

    val homeApps: StateFlow<List<AppProfile>> = combine(
        profiles,
        _installedApps,
        hiddenPackages
    ) { saved, installed, hidden ->
        val installedByPkg = installed.associateBy { it.packageName }
        val savedByPkg = saved.associateBy { it.packageName }

        val merged = LinkedHashMap<String, AppProfile>()
        for (p in saved) {
            if (p.packageName in installedByPkg && p.packageName !in hidden) {
                merged[p.packageName] = p.copy(appLabel = installedByPkg[p.packageName]?.label ?: p.appLabel)
            }
        }
        for (appInfo in installed) {
            if (appInfo.isGame && appInfo.packageName !in hidden && appInfo.packageName !in merged) {
                merged[appInfo.packageName] = AppProfile(
                    packageName = appInfo.packageName,
                    appLabel = appInfo.label
                )
            }
        }

        merged.values.sortedWith(
            compareByDescending<AppProfile> { it.hasActiveOverride }
                .thenByDescending { it.packageName in savedByPkg }
                .thenBy { it.appLabel.lowercase() }
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _telemetry = MutableStateFlow(readInitialDisplayTelemetry())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyLabel = MutableStateFlow<String?>(null)
    val busyLabel: StateFlow<String?> = _busyLabel.asStateFlow()

    private val _focusDndActive = MutableStateFlow(NativeSystemHelper.isDndEnabled(application))
    val focusDndActive: StateFlow<Boolean> = _focusDndActive.asStateFlow()

    private val _brightnessLocked = MutableStateFlow(NativeSystemHelper.isBrightnessLockedManual(application))
    val brightnessLocked: StateFlow<Boolean> = _brightnessLocked.asStateFlow()

    private val _brightnessPercent = MutableStateFlow(NativeSystemHelper.getBrightnessPercent(application))
    val brightnessPercent: StateFlow<Int> = _brightnessPercent.asStateFlow()

    private val _screenTimeoutMs = MutableStateFlow(NativeSystemHelper.getScreenTimeoutMs(application))
    val screenTimeoutMs: StateFlow<Int> = _screenTimeoutMs.asStateFlow()

    private val _mediaVolumePercent = MutableStateFlow(NativeSystemHelper.getMediaVolumePercent(application))
    val mediaVolumePercent: StateFlow<Int> = _mediaVolumePercent.asStateFlow()

    private val _ringerMuted = MutableStateFlow(NativeSystemHelper.isRingerMuted(application))
    val ringerMuted: StateFlow<Boolean> = _ringerMuted.asStateFlow()

    private val _touchFeedbackMuted = MutableStateFlow(NativeSystemHelper.isTouchFeedbackMuted(application))
    val touchFeedbackMuted: StateFlow<Boolean> = _touchFeedbackMuted.asStateFlow()

    val hudOverlayActive: StateFlow<Boolean> = PerformanceHudService.isActive

    private val _fastAnimationsActive = MutableStateFlow(false)
    val fastAnimationsActive: StateFlow<Boolean> = _fastAnimationsActive.asStateFlow()

    val activeSystemSessionLabel: StateFlow<String?> = repository.activeSystemSessionLabel

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private var lastUpdateCheckMs: Long = 0L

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
            val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            val power = NativeSystemHelper.readBatteryPowerMetrics(app, voltageMv)
            val (availRam, totalRam) = NativeSystemHelper.readMemoryGb(app)
            val display = readDisplayMetrics()
            _telemetry.update {
                it.copy(
                    batteryTempC = tempTenths / 10f,
                    batteryLevel = pct,
                    isCharging = charging,
                    batteryVoltageMv = power.voltageMv,
                    batteryCurrentMa = power.currentMa,
                    batteryPowerWatts = power.powerWatts,
                    availRamGb = availRam,
                    totalRamGb = totalRam,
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
        viewModelScope.launch {
            wirelessAdb.tryAutoRestoreConnection()
        }
        checkForUpdates(force = true, silent = true)
        observeBackendForGameHints()
    }

    private fun observeBackendForGameHints() {
        viewModelScope.launch {
            activeBackend.collect { backend ->
                if (backend != ActiveBackend.NONE) {
                    if (_gameFpsHints.value.isEmpty()) {
                        _gameFpsHints.value = controller.queryGameManagerFpsHints()
                    }
                    controller.syncSystemSessionStateFromOs()
                }
            }
        }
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

    fun syncNativeSystemStates() {
        _focusDndActive.value = NativeSystemHelper.isDndEnabled(app)
        _brightnessLocked.value = NativeSystemHelper.isBrightnessLockedManual(app)
        _brightnessPercent.value = NativeSystemHelper.getBrightnessPercent(app)
        _screenTimeoutMs.value = NativeSystemHelper.getScreenTimeoutMs(app)
        _mediaVolumePercent.value = NativeSystemHelper.getMediaVolumePercent(app)
        _ringerMuted.value = NativeSystemHelper.isRingerMuted(app)
        _touchFeedbackMuted.value = NativeSystemHelper.isTouchFeedbackMuted(app)
    }

    fun togglePerformanceHud() {
        if (PerformanceHudService.isActive.value) {
            PerformanceHudService.stop(app)
            _events.tryEmit(ActionOutcome(true, "Monitor HUD dimatikan."))
            return
        }
        if (!NativeSystemHelper.canDrawOverlays(app)) {
            NativeSystemHelper.openOverlayPermissionSettings(app)
            _events.tryEmit(ActionOutcome(false, "Izinkan 'Tampilkan di atas aplikasi lain' untuk Yonbox, lalu aktifkan Monitor HUD lagi."))
            return
        }
        PerformanceHudService.start(app)
        _events.tryEmit(ActionOutcome(true, "Monitor HUD aktif — geser pill untuk memindahkan posisi."))
    }

    fun setBrightnessPreset(percent: Int) {
        val res = NativeSystemHelper.setBrightnessPercentNative(app, percent)
        if (res.success) {
            _brightnessPercent.value = percent
            _brightnessLocked.value = true
        }
        _events.tryEmit(res)
    }

    fun setScreenTimeoutPreset(timeoutMs: Int) {
        val res = NativeSystemHelper.setScreenTimeoutNative(app, timeoutMs)
        if (res.success) {
            _screenTimeoutMs.value = timeoutMs
        }
        _events.tryEmit(res)
    }

    fun setMediaVolumePreset(percent: Int) {
        val res = NativeSystemHelper.setMediaVolumePercentNative(app, percent)
        if (res.success) {
            _mediaVolumePercent.value = percent
        }
        _events.tryEmit(res)
    }

    fun toggleRingerMute() {
        val next = !_ringerMuted.value
        val res = NativeSystemHelper.setRingerMutedNative(app, next)
        if (res.success) {
            _ringerMuted.value = next
        }
        _events.tryEmit(res)
    }

    fun toggleTouchFeedbackMute() {
        val next = !_touchFeedbackMuted.value
        val res = NativeSystemHelper.setTouchFeedbackMutedNative(app, next)
        if (res.success) {
            _touchFeedbackMuted.value = next
        }
        _events.tryEmit(res)
    }

    fun launchGameDirect(profile: AppProfile) {
        val outcome = controller.launchGameStandard(profile)
        _events.tryEmit(outcome)
    }

    fun checkForUpdatesIfDue() {
        val now = System.currentTimeMillis()
        if (_updateState.value is UpdateUiState.ForceUpdateRequired) return
        if (now - lastUpdateCheckMs >= UPDATE_CHECK_INTERVAL_MS) {
            checkForUpdates(force = false, silent = true)
        }
    }

    fun checkForUpdates(force: Boolean = true, silent: Boolean = false) {
        if (!force && _updateState.value is UpdateUiState.Checking) return
        lastUpdateCheckMs = System.currentTimeMillis()
        viewModelScope.launch {
            if (!silent) _updateState.value = UpdateUiState.Checking
            when (val res = UpdateChecker.checkLatestRelease()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _updateState.value = UpdateUiState.ForceUpdateRequired(info = res.info)
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateState.value = UpdateUiState.UpToDate("Versi terbaru sudah terpasang")
                    if (!silent) _events.tryEmit(ActionOutcome(true, "Yonbox sudah versi terbaru."))
                }
                is UpdateCheckResult.UnavailableOrPrivate -> {
                    _updateState.value = UpdateUiState.UpToDate("Kanal Beta (belum ada rilis publik)")
                    if (!silent) _events.tryEmit(ActionOutcome(true, "Kanal Beta aktif — belum ada rilis publik terbaru."))
                }
                is UpdateCheckResult.Error -> {
                    if (!silent) {
                        _updateState.value = UpdateUiState.UpToDate("Gagal cek pembaruan")
                        _events.tryEmit(ActionOutcome(false, "Gagal cek pembaruan: ${res.message}"))
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val current = _updateState.value as? UpdateUiState.ForceUpdateRequired ?: return
        if (current.isDownloading) return

        current.downloadedApk?.takeIf { it.exists() }?.let { file ->
            installOrRequestPermission(file)
            return
        }

        val url = current.info.apkDownloadUrl
        if (url.isNullOrBlank()) {
            _updateState.value = current.copy(errorMessage = "File APK belum tersedia di rilis. Gunakan tombol Buka di Browser.")
            return
        }

        viewModelScope.launch {
            _updateState.value = current.copy(isDownloading = true, downloadedBytes = 0L, totalBytes = current.info.apkSizeBytes, errorMessage = null)
            val result = UpdateChecker.downloadAndVerifyApk(
                context = app,
                info = current.info,
                expectedSigningSha256 = signingSha256
            ) { done, total ->
                _updateState.update { state ->
                    if (state is UpdateUiState.ForceUpdateRequired) {
                        state.copy(downloadedBytes = done, totalBytes = if (total > 0) total else state.totalBytes)
                    } else state
                }
            }
            result.fold(
                onSuccess = { apkFile ->
                    _updateState.update { state ->
                        if (state is UpdateUiState.ForceUpdateRequired) {
                            state.copy(isDownloading = false, downloadedApk = apkFile, errorMessage = null)
                        } else state
                    }
                    installOrRequestPermission(apkFile)
                },
                onFailure = { err ->
                    _updateState.update { state ->
                        if (state is UpdateUiState.ForceUpdateRequired) {
                            state.copy(isDownloading = false, errorMessage = err.message ?: "Gagal mengunduh APK")
                        } else state
                    }
                }
            )
        }
    }

    private fun installOrRequestPermission(apkFile: File) {
        if (!UpdateChecker.canRequestPackageInstalls(app)) {
            UpdateChecker.openUnknownSourcesSettings(app)
            _updateState.update { state ->
                if (state is UpdateUiState.ForceUpdateRequired) {
                    state.copy(errorMessage = "Izinkan 'Pasang aplikasi tidak dikenal' untuk Yonbox, lalu tap Pasang lagi.")
                } else state
            }
            return
        }
        UpdateChecker.launchApkInstaller(app, apkFile)
    }

    fun cycleThemeMode() {
        val next = when (themeMode.value) {
            ThemeMode.SYSTEM -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.SYSTEM
        }
        repository.setThemeMode(next)
    }

    fun addTargetApp(appInfo: InstalledAppInfo) {
        repository.unhidePackage(appInfo.packageName)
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

    fun hideFromHome(packageName: String) {
        repository.hidePackage(packageName)
    }

    fun restoreHiddenGames() {
        repository.clearHiddenPackages()
        _events.tryEmit(ActionOutcome(true, "Semua game tersembunyi ditampilkan kembali."))
    }

    // === STRICTLY PER-APP ACTIONS (Tab Beranda) ===

    fun applyProfile(profile: AppProfile, launchAfter: Boolean) = runBusy(
        if (launchAfter) "Membuka ${profile.appLabel}..." else "Menerapkan profil ${profile.appLabel}..."
    ) {
        val hint = _gameFpsHints.value[profile.packageName]
        controller.applyProfile(profile, _telemetry.value, reportedGameFps = hint, launchAfter = launchAfter)
    }

    fun resetProfile(profile: AppProfile) = runBusy("Reset ${profile.appLabel}...") {
        controller.resetProfile(profile)
    }

    fun optimizeArt(profile: AppProfile) = runBusy("Optimasi ART ${profile.appLabel}...") {
        controller.optimizeArt(profile)
    }

    // === SYSTEM SESSION ACTIONS (Tab Sesi — independent from Beranda) ===

    fun setSessionCoolHz(hz: Int) = runBusy("Mengunci Sistem Adem ${hz}Hz...") {
        val res = controller.setSessionCoolHz(hz)
        refreshDisplayTelemetryOnly()
        res
    }

    fun setSessionWildBoost(hz: Int) = runBusy("Mengaktifkan Sistem Booster ${hz}Hz...") {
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

    fun toggleBrightnessLock() = runBusy("Mengatur Kecerahan...") {
        val next = !_brightnessLocked.value
        val res = controller.setLockBrightness(next)
        if (res.success) _brightnessLocked.value = next
        res
    }

    fun toggleFastAnimations() = runBusy("Mengatur Animasi Sistem...") {
        val next = !_fastAnimationsActive.value
        val res = controller.setFastAnimations(next)
        if (res.success) _fastAnimationsActive.value = next
        res
    }

    fun cleanBackground(targetPackage: String? = null) = runBusy("Membersihkan RAM & cache...") {
        controller.cleanBackground(targetPackage)
    }

    fun restoreSessionNormal() = runBusy("Memulihkan sistem ke normal...") {
        val shouldRestoreBrightness = _brightnessLocked.value
        val res = controller.restoreSessionNormal(restoreAutoBrightness = shouldRestoreBrightness)
        if (res.success) {
            _focusDndActive.value = false
            _brightnessLocked.value = false
            _fastAnimationsActive.value = false
        }
        refreshDisplayTelemetryOnly()
        res
    }

    fun activateUltraBattery(
        options: id.yonbox.app.domain.UltraBatteryOptions,
        keepPackages: Set<String>
    ) = runBusy("Mengaktifkan Hemat Baterai Ultra...") {
        val res = controller.activateUltraBattery(options, keepPackages)
        refreshDisplayTelemetryOnly()
        res
    }

    fun deactivateUltraBattery() = runBusy("Memulihkan dari Hemat Ultra...") {
        val res = controller.deactivateUltraBattery()
        if (res.success) {
            _focusDndActive.value = false
            _brightnessLocked.value = false
            _fastAnimationsActive.value = false
        }
        refreshDisplayTelemetryOnly()
        res
    }

    fun tempUnlockFrozenApp(packageName: String) = runBusy("Membuka app untuk 5 menit...") {
        controller.tempUnlockFrozenAppFiveMinutes(packageName, launchAfter = true)
    }

    fun extendTempUnlock(packageName: String) = runBusy("Memperpanjang +5 menit...") {
        controller.extendTempUnlockFiveMinutes(packageName)
    }

    fun refreezeTempApp(packageName: String) = runBusy("Membekukan kembali app...") {
        controller.refreezeTemporaryApp(packageName)
    }

    fun keepFrozenAppActive(packageName: String) = runBusy("Memindahkan ke Aktif Terus...") {
        controller.keepAppActiveDuringUltra(packageName, launchAfter = true)
    }

    fun saveConsoleOptions(options: ConsoleModeOptions) {
        repository.saveConsoleOptions(options)
    }

    fun enterConsoleMode(
        options: ConsoleModeOptions,
        onEnteredLaunchConsole: () -> Unit
    ) = runBusy("Mengaktifkan Yonbox Console...") {
        val res = controller.enterConsoleMode(options)
        if (res.success) {
            refreshDisplayTelemetryOnly()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                onEnteredLaunchConsole()
            }
        }
        res
    }

    fun exitConsoleMode() = runBusy("Keluar dari Yonbox Console...") {
        val res = controller.exitConsoleMode()
        refreshDisplayTelemetryOnly()
        res
    }

    fun thawPendingConsoleApps() = runBusy("Mencairkan aplikasi Console...") {
        controller.thawPendingConsoleApps()
    }

    fun refreshThermalAndPing() {
        viewModelScope.launch {
            refreshDisplayTelemetryOnly()
            syncNativeSystemStates()
            controller.syncSystemSessionStateFromOs()
            val ping = controller.measureNetworkPing()
            val headroom = controller.readThermalHeadroom()
            _telemetry.update {
                it.copy(
                    pingMs = ping?.first ?: it.pingMs,
                    jitterMs = ping?.second ?: it.jitterMs,
                    thermalHeadroom = headroom ?: it.thermalHeadroom
                )
            }
        }
    }

    // === DIRECT CONNECTION & SHIZUKU (User chooses directly, no Hybrid toggle!) ===

    fun startNotificationPairing() {
        PairingNotificationService.start(app)
        _events.tryEmit(ActionOutcome(true, "Notifikasi pairing aktif — buka Wireless Debugging lalu ketuk Pasangkan dengan kode."))
    }

    fun pairDirectManual(host: String, port: Int, code: String) = runBusy("Menyandingkan...") {
        val (ok, msg) = wirelessAdb.pair(host, port, code)
        if (ok) {
            val (connOk, _) = wirelessAdb.autoConnect()
            if (connOk) {
                repository.setBackendPreference(BackendPreference.WIRELESS_ADB)
                hybrid.setPreference(BackendPreference.WIRELESS_ADB)
                return@runBusy ActionOutcome(true, "Pairing berhasil & Koneksi Langsung terhubung!")
            }
        }
        ActionOutcome(ok, msg)
    }

    fun connectDirectAuto() = runBusy("Menghubungkan Koneksi Langsung...") {
        val (ok, msg) = wirelessAdb.autoConnect()
        if (ok) {
            repository.setBackendPreference(BackendPreference.WIRELESS_ADB)
            hybrid.setPreference(BackendPreference.WIRELESS_ADB)
        }
        ActionOutcome(ok, msg)
    }

    fun connectDirectManual(host: String, port: Int) = runBusy("Menghubungkan ke $host:$port...") {
        val (ok, msg) = wirelessAdb.connectManual(host, port)
        if (ok) {
            repository.setBackendPreference(BackendPreference.WIRELESS_ADB)
            hybrid.setPreference(BackendPreference.WIRELESS_ADB)
        }
        ActionOutcome(ok, msg)
    }

    fun disconnectDirect() {
        viewModelScope.launch {
            wirelessAdb.disconnect()
            PairingNotificationService.stop(app)
            if (shizuku.isReady) {
                repository.setBackendPreference(BackendPreference.SHIZUKU)
                hybrid.setPreference(BackendPreference.SHIZUKU)
            } else {
                repository.setBackendPreference(BackendPreference.AUTO)
                hybrid.setPreference(BackendPreference.AUTO)
            }
            _events.tryEmit(ActionOutcome(true, "Koneksi Langsung diputuskan."))
        }
    }

    fun connectShizuku() {
        repository.setBackendPreference(BackendPreference.SHIZUKU)
        hybrid.setPreference(BackendPreference.SHIZUKU)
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
        val (availRam, totalRam) = NativeSystemHelper.readMemoryGb(app)
        _telemetry.update {
            it.copy(
                availRamGb = availRam,
                totalRamGb = totalRam,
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

    @Suppress("DEPRECATION")
    private fun readAppSigningSha256(): String {
        return runCatching {
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return "Unavailable"
            val digest = MessageDigest.getInstance("SHA-256").digest(sigBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrDefault("Unavailable")
    }

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MS = 5L * 60L * 1000L
    }
}

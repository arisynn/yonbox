package id.yonbox.app.domain

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.ProfileRepository
import id.yonbox.app.data.SmartProfileMode
import id.yonbox.app.service.ConsoleGuardService
import id.yonbox.app.service.SessionNotificationHelper
import id.yonbox.app.service.UltraBatteryWatcherService
import id.yonbox.app.shell.ActiveBackend
import id.yonbox.app.shell.ExecResult
import id.yonbox.app.shell.HybridCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class ActionOutcome(
    val success: Boolean,
    val message: String
)

class ToolboxController(
    private val appContext: Context,
    private val executor: HybridCommandExecutor,
    private val repository: ProfileRepository,
    val capabilities: DeviceCapabilities
) {
    private val _runningConsoleGames = MutableStateFlow<Set<String>>(emptySet())
    val runningConsoleGames: StateFlow<Set<String>> = _runningConsoleGames.asStateFlow()

    /**
     * Strictly PER-APP ONLY!
     * Applies only `am compat` & `cmd game` for the chosen target package.
     * NEVER modifies global display refresh rate, global thermal/power mode, or global DND —
     * those belong exclusively to the separate System Session tab (`Sesi`).
     */
    suspend fun applyProfile(
        profile: AppProfile,
        telemetry: DeviceTelemetry,
        reportedGameFps: Int? = null,
        launchAfter: Boolean = false
    ): ActionOutcome {
        val resolved = SmartModeEngine.resolve(profile, capabilities, telemetry, reportedGameFps)
        val effectiveProfile = profile.copy(
            downscale = resolved.downscale,
            fpsTarget = resolved.fpsTarget
        )
        repository.upsertProfile(profile)

        val steps = mutableListOf<String>()
        if (profile.smartMode == SmartProfileMode.NORMAL) {
            steps += CommandBuilder.buildResetPerAppProfile(profile.packageName, capabilities)
        } else if (capabilities.supportsPerAppDownscale || capabilities.supportsGameManager) {
            steps += CommandBuilder.buildApplyPerAppProfile(effectiveProfile, capabilities)
        }

        val combined = steps.filter { it.isNotBlank() }.joinToString("\n")
        val res = if (combined.isNotEmpty()) executor.exec(combined) else null

        if (res != null && !res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal menjalankan perintah (${res.exitCode})" })
        }

        repository.markApplied(
            profile.packageName,
            if (profile.smartMode == SmartProfileMode.NORMAL) null else System.currentTimeMillis()
        )

        if (launchAfter) {
            launchPackage(profile.packageName)
            return ActionOutcome(true, "${profile.appLabel} dibuka (${resolved.reason})")
        }

        return if (profile.smartMode == SmartProfileMode.NORMAL) {
            ActionOutcome(true, "${profile.appLabel} diset ke Normal (bawaan game).")
        } else {
            ActionOutcome(true, "${profile.appLabel} diterapkan · ${resolved.reason}")
        }
    }

    suspend fun resetProfile(profile: AppProfile): ActionOutcome {
        val cmd = CommandBuilder.buildResetPerAppProfile(profile.packageName, capabilities)
        val res = executor.exec(cmd)
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal reset profil." })
        }
        val reset = profile.copy(
            smartMode = SmartProfileMode.NORMAL,
            downscale = DownscalePreset.ORIGINAL,
            fpsTarget = FpsTarget.DEFAULT,
            lastAppliedAtMs = null
        )
        repository.upsertProfile(reset)
        return ActionOutcome(true, "${profile.appLabel} dikembalikan ke Normal.")
    }

    suspend fun optimizeArt(profile: AppProfile): ActionOutcome {
        val cmd = CommandBuilder.buildArtOptimizeCommand(profile.packageName)
        val res = executor.exec(cmd)
        return if (res.isSuccess) {
            repository.markCompiled(profile.packageName, System.currentTimeMillis())
            ActionOutcome(true, "ART Anti-Stutter selesai untuk ${profile.appLabel}!")
        } else {
            ActionOutcome(false, res.output.ifBlank { "Gagal optimasi ART." })
        }
    }

    suspend fun queryGameManagerFpsHints(): Map<String, Int> {
        if (!capabilities.supportsGameManager) return emptyMap()
        val res = executor.exec("dumpsys game 2>/dev/null | grep -E 'Name:.*Fps:' || true")
        if (!res.isSuccess || res.output.isBlank()) return emptyMap()
        return GameFpsCatalog.parseGameManagerFpsHints(res.output)
    }

    // === SYSTEM SESSION CONTROLS (Tab "Sesi" — strictly separate from per-app Beranda) ===

    suspend fun setSessionCoolHz(targetHz: Int): ActionOutcome {
        val hz = CommandBuilder.pickClosestSupportedHz(targetHz, capabilities.supportedRefreshRates)
        val res = executor.exec(CommandBuilder.buildSessionCoolLockHz(hz, capabilities))
        if (res.isSuccess) {
            repository.setActiveSystemSessionLabel("Adem ${hz}Hz")
            SessionNotificationHelper.showActiveSession(appContext, "Sesi Sistem · Adem", null, "Layar", "${hz}Hz")
        }
        return res.toOutcome("Sistem: Mode Adem ${hz}Hz aktif (Balanced + Smart FPS off).")
    }

    suspend fun setSessionWildBoost(targetHz: Int): ActionOutcome {
        val hz = CommandBuilder.pickClosestSupportedHz(targetHz, capabilities.supportedRefreshRates)
        val res = executor.exec(CommandBuilder.buildSessionWildBoost(hz, capabilities))
        if (res.isSuccess) {
            repository.setActiveSystemSessionLabel("Booster ${hz}Hz")
            SessionNotificationHelper.showActiveSession(appContext, "Sesi Sistem · Booster", null, "Layar", "${hz}Hz")
        }
        return res.toOutcome("Sistem: Booster ${hz}Hz aktif — pantau suhu baterai.")
    }

    suspend fun syncSystemSessionStateFromOs(): String? {
        if (repository.ultraBattery.value.active) {
            repository.setActiveSystemSessionLabel("Hemat Ultra")
            return "Hemat Ultra"
        }
        if (repository.consoleSnapshot.value.active) {
            return repository.activeSystemSessionLabel.value
        }
        if (executor.resolveActiveBackend() == ActiveBackend.NONE) {
            return repository.activeSystemSessionLabel.value
        }
        val res = executor.exec(CommandBuilder.buildInspectSystemRefreshCommand())
        if (!res.isSuccess || res.output.isBlank()) {
            return repository.activeSystemSessionLabel.value
        }
        val detected = CommandBuilder.detectActiveSessionLabelFromOs(res.output, capabilities)
        repository.setActiveSystemSessionLabel(detected)
        return detected
    }

    suspend fun setFocusDnd(enable: Boolean): ActionOutcome {
        if (executor.resolveActiveBackend() == ActiveBackend.NONE) {
            return NativeSystemHelper.setFocusDndNative(appContext, enable)
        }
        val res = executor.exec(CommandBuilder.buildFocusDndCommand(enable))
        return res.toOutcome(if (enable) "Sistem: Focus DND aktif." else "Sistem: Focus DND dimatikan.")
    }

    suspend fun setLockBrightness(lockManual: Boolean): ActionOutcome {
        if (executor.resolveActiveBackend() == ActiveBackend.NONE) {
            return NativeSystemHelper.setLockBrightnessNative(appContext, lockManual)
        }
        val res = executor.exec(CommandBuilder.buildLockBrightnessCommand(lockManual))
        return res.toOutcome(
            if (lockManual) "Kecerahan dikunci (Auto-Brightness dimatikan)."
            else "Auto-Brightness diaktifkan kembali."
        )
    }

    suspend fun setFastAnimations(fast: Boolean): ActionOutcome {
        val res = executor.exec(CommandBuilder.buildFastAnimationsCommand(fast))
        return res.toOutcome(
            if (fast) "Animasi sistem dipercepat (0.5×)."
            else "Animasi sistem dikembalikan ke 1.0×."
        )
    }

    suspend fun cleanBackground(targetPackage: String? = null): ActionOutcome {
        val cmd = CommandBuilder.buildCleanBackgroundCommand(targetPackage, repository.whitelist.value)
        val res = executor.exec(cmd)
        if (!res.isSuccess) return ActionOutcome(false, res.output.ifBlank { "Gagal membersihkan background." })
        val count = Regex("CLEANED:(\\d+)").find(res.output)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return ActionOutcome(true, "$count app background ditutup + cache dibersihkan.")
    }

    suspend fun restoreSessionNormal(restoreAutoBrightness: Boolean = false): ActionOutcome {
        val ultra = repository.ultraBattery.value
        if (ultra.active) {
            return deactivateUltraBattery()
        }
        if (executor.resolveActiveBackend() == ActiveBackend.NONE) {
            if (NativeSystemHelper.hasDndPolicyAccess(appContext) && NativeSystemHelper.isDndEnabled(appContext)) {
                NativeSystemHelper.setFocusDndNative(appContext, false)
            }
            if (restoreAutoBrightness && NativeSystemHelper.canWriteSystemSettings(appContext)) {
                NativeSystemHelper.setLockBrightnessNative(appContext, false)
            }
            SessionNotificationHelper.dismiss(appContext)
            return ActionOutcome(true, "Pengaturan Standar dipulihkan ke normal.")
        }
        val base = CommandBuilder.buildRestoreSessionNormal(capabilities)
        val cmd = if (restoreAutoBrightness) "$base\n${CommandBuilder.buildLockBrightnessCommand(false)}" else base
        val res = executor.exec(cmd)
        if (res.isSuccess) {
            repository.setActiveSystemSessionLabel(null)
        }
        SessionNotificationHelper.dismiss(appContext)
        return res.toOutcome("Sistem dipulihkan ke normal (Hz adaptif, animasi 1×, DND off).")
    }

    // === HEMAT BATERAI ULTRA (100% Manual App Selection + "Buka 5 Menit" Auto Re-Freeze) ===

    suspend fun activateUltraBattery(
        options: UltraBatteryOptions,
        userKeepPackages: Set<String>
    ): ActionOutcome {
        if (repository.ultraBattery.value.active) {
            return ActionOutcome(true, "Hemat Baterai Ultra sudah aktif.")
        }

        repository.setUltraKeepPackages(userKeepPackages)

        // 1. Snapshot current system settings
        val bakRes = executor.exec(UltraBatteryEngine.buildBackupSettingsCommand())
        if (!bakRes.isSuccess) {
            return ActionOutcome(false, bakRes.output.ifBlank { "Gagal backup pengaturan sebelum aktivasi." })
        }
        val settingsBackup = UltraBatteryEngine.parseBackupOutput(bakRes.output)

        // 2. Discover 3rd-party packages to freeze (keeping ONLY core safety + user's chosen apps)
        val frozenTargets = if (options.layerFreezeApps) {
            val listRes = executor.exec(UltraBatteryEngine.buildListThirdPartyPackagesCommand())
            if (listRes.isSuccess) {
                val allThirdParty = listRes.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
                UltraBatteryEngine.filterFreezeTargets(allThirdParty, userKeepPackages)
            } else emptyList()
        } else emptyList()

        // Save snapshot BEFORE applying changes so recovery is always guaranteed
        val snapshot = UltraBatterySnapshot(
            active = true,
            activatedAtMs = System.currentTimeMillis(),
            options = options,
            settingsBackup = settingsBackup,
            frozenPackages = frozenTargets,
            keptPackages = userKeepPackages.sorted(),
            tempUnlockedUntilMs = emptyMap()
        )
        repository.saveUltraBatterySnapshot(snapshot)

        // 3. Apply Layer 1–3 (Display/Haptic, Battery Saver + Aggressive Doze, Radio/Scan)
        val layerRes = executor.exec(UltraBatteryEngine.buildActivateLayersCommand(options, capabilities))
        if (!layerRes.isSuccess) {
            return ActionOutcome(false, layerRes.output.ifBlank { "Gagal menerapkan layer Hemat Ultra." })
        }

        // 4. Freeze apps with native "Buka 5 Menit" dialog
        if (frozenTargets.isNotEmpty()) {
            executor.exec(UltraBatteryEngine.buildFreezePackagesCommand(frozenTargets))
        }

        // 5. Start UltraBatteryWatcherService to handle "Buka 5 Menit" & auto re-freeze
        repository.setActiveSystemSessionLabel("Hemat Ultra")
        SessionNotificationHelper.dismiss(appContext)
        UltraBatteryWatcherService.start(appContext)

        return ActionOutcome(
            true,
            "Hemat Baterai Ultra aktif! ${frozenTargets.size} app dibekukan, ${userKeepPackages.size} app tetap aktif."
        )
    }

    /**
     * Triggered from Yonbox UI ("Buka 5 Menit"): unsuspends, starts 5-minute countdown, and launches app.
     */
    suspend fun tempUnlockFrozenAppFiveMinutes(packageName: String, launchAfter: Boolean = true): ActionOutcome {
        val current = repository.ultraBattery.value
        val res = executor.exec(UltraBatteryEngine.buildAllowSinglePackageCommand(packageName))
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal membuka app sementara." })
        }
        val deadline = System.currentTimeMillis() + UltraBatteryEngine.TEMP_UNLOCK_DURATION_MS
        val updated = current.copy(
            frozenPackages = current.frozenPackages.filterNot { it == packageName },
            tempUnlockedUntilMs = current.tempUnlockedUntilMs + (packageName to deadline)
        )
        repository.saveUltraBatterySnapshot(updated)
        if (current.active) UltraBatteryWatcherService.start(appContext)
        if (launchAfter) launchPackage(packageName)
        return ActionOutcome(true, "Dibuka 5 menit — akan otomatis dibekukan lagi.")
    }

    /**
     * Triggered by `UltraBatteryWatcherService` when user taps "Buka 5 Menit" directly
     * on Android's native suspended-app dialog (Android already unsuspended it!).
     */
    suspend fun registerExternalFiveMinuteUnlock(packageName: String) {
        val current = repository.ultraBattery.value
        if (!current.active) return
        val deadline = System.currentTimeMillis() + UltraBatteryEngine.TEMP_UNLOCK_DURATION_MS
        val updated = current.copy(
            frozenPackages = current.frozenPackages.filterNot { it == packageName },
            tempUnlockedUntilMs = current.tempUnlockedUntilMs + (packageName to deadline)
        )
        repository.saveUltraBatterySnapshot(updated)
        executor.exec(UltraBatteryEngine.buildRestoreBackgroundOnlyCommand(packageName))
    }

    suspend fun extendTempUnlockFiveMinutes(packageName: String): ActionOutcome {
        val current = repository.ultraBattery.value
        if (!current.active) return ActionOutcome(false, "Hemat Baterai Ultra tidak aktif.")
        val base = maxOf(System.currentTimeMillis(), current.tempUnlockedUntilMs[packageName] ?: System.currentTimeMillis())
        val newDeadline = base + UltraBatteryEngine.TEMP_UNLOCK_DURATION_MS
        repository.saveUltraBatterySnapshot(
            current.copy(tempUnlockedUntilMs = current.tempUnlockedUntilMs + (packageName to newDeadline))
        )
        return ActionOutcome(true, "Diperpanjang +5 menit.")
    }

    suspend fun refreezeTemporaryApp(packageName: String): ActionOutcome {
        val current = repository.ultraBattery.value
        if (!current.active) return ActionOutcome(false, "Hemat Baterai Ultra tidak aktif.")
        val res = executor.exec(UltraBatteryEngine.buildRefreezeSinglePackageCommand(packageName))
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal membekukan kembali app." })
        }
        val updated = current.copy(
            frozenPackages = (current.frozenPackages + packageName).distinct(),
            tempUnlockedUntilMs = current.tempUnlockedUntilMs - packageName
        )
        repository.saveUltraBatterySnapshot(updated)
        return ActionOutcome(true, "App kembali dibekukan.")
    }

    /**
     * Permanently keeps an app active during this Ultra session (also adds it to user's keep list).
     */
    suspend fun keepAppActiveDuringUltra(packageName: String, launchAfter: Boolean = true): ActionOutcome {
        val current = repository.ultraBattery.value
        val res = executor.exec(UltraBatteryEngine.buildAllowSinglePackageCommand(packageName))
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal membuka app." })
        }
        repository.addUltraKeepPackage(packageName)
        val updated = current.copy(
            frozenPackages = current.frozenPackages.filterNot { it == packageName },
            tempUnlockedUntilMs = current.tempUnlockedUntilMs - packageName,
            keptPackages = (current.keptPackages + packageName).distinct().sorted()
        )
        repository.saveUltraBatterySnapshot(updated)
        if (launchAfter) launchPackage(packageName)
        return ActionOutcome(true, "App dipindahkan ke daftar Aktif Terus.")
    }

    suspend fun deactivateUltraBattery(): ActionOutcome {
        val snapshot = repository.ultraBattery.value
        val cmd = UltraBatteryEngine.buildRestoreAllCommand(snapshot, capabilities)
        val res = executor.exec(cmd)
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal memulihkan Hemat Ultra." })
        }
        val count = (snapshot.frozenPackages + snapshot.tempUnlockedUntilMs.keys).distinct().size
        repository.clearUltraBatterySnapshot()
        repository.setActiveSystemSessionLabel(null)
        UltraBatteryWatcherService.stop(appContext)
        SessionNotificationHelper.dismiss(appContext)
        return ActionOutcome(true, "Hemat Ultra dimatikan! $count app dicairkan & semua setting kembali normal.")
    }

    suspend fun enterConsoleMode(
        options: ConsoleModeOptions,
        onProgress: (String) -> Unit = {}
    ): ActionOutcome {
        repository.saveConsoleOptions(options)

        if (repository.ultraBattery.value.active) {
            onProgress("Menonaktifkan Hemat Ultra terlebih dahulu...")
            deactivateUltraBattery()
        }

        onProgress("Mencadangkan pengaturan sistem...")
        val bakRes = executor.exec(ConsoleModeEngine.buildBackupConsoleStateCommand())
        if (!bakRes.isSuccess) {
            return ActionOutcome(
                false,
                bakRes.output.ifBlank { "ADB / Shizuku belum aktif. Hubungkan terlebih dahulu sebelum masuk Console Mode." }
            )
        }
        val parsed = ConsoleModeEngine.parseBackupOutput(bakRes.output, appContext.packageName)

        onProgress("Memindai aplikasi untuk isolasi total...")
        val apps = repository.loadLaunchableApps()
        val gamePkgs = apps.filter { it.isGame }.map { it.packageName }.toSet()
        val allowedPackages = (gamePkgs + options.keepBackgroundPackages + options.extraConsoleShelfPackages + appContext.packageName)

        // Combine BOTH all 3rd-party packages AND launchable preinstalled non-game apps (Chrome, YouTube, Play Store, etc.)
        val launchableNonGames = apps.filterNot { it.isGame }.map { it.packageName }
        val listRes = executor.exec(UltraBatteryEngine.buildListThirdPartyPackagesCommand())
        val thirdParty = if (listRes.isSuccess) {
            listRes.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
        } else emptyList()

        val isolatedTargets = ConsoleModeEngine.filterRestrictedTargets(
            allCandidates = thirdParty + launchableNonGames,
            allowedPackages = allowedPackages
        )
        val frozenTargets = if (options.freezeOtherApps) isolatedTargets else emptyList()
        val allowedNetPackages = (allowedPackages + ConsoleModeEngine.CONSOLE_SAFETY_PACKAGES).distinct().sorted()

        val snapshot = ConsoleModeSnapshot(
            active = true,
            activatedAtMs = System.currentTimeMillis(),
            activeGamePackage = null,
            originalHomePackage = parsed.originalHomePackage,
            originalHomeComponent = parsed.originalHomeComponent,
            originalRestrictBg = parsed.originalRestrictBg,
            options = options,
            settingsBackup = parsed.settingsBackup,
            restrictedPackages = isolatedTargets,
            frozenPackages = frozenTargets,
            allowedNetPackages = allowedNetPackages,
            pendingThawAfterReboot = false
        )
        repository.saveConsoleSnapshot(snapshot)

        onProgress("Membekukan ${frozenTargets.size} app, mengunci Home, Shade & notifikasi...")
        val enterRes = executor.exec(
            ConsoleModeEngine.buildEnterConsoleCommand(
                options = options,
                caps = capabilities,
                restrictedTargets = isolatedTargets,
                allowedNetPackages = allowedNetPackages,
                appPackageId = appContext.packageName
            )
        )
        if (!enterRes.isSuccess) {
            repository.clearConsoleSnapshot()
            return ActionOutcome(false, enterRes.output.ifBlank { "Gagal mengaktifkan Yonbox Console Mode." })
        }

        onProgress("Menyalakan Yonbox Sidekick & penjaga Console...")
        SessionNotificationHelper.dismiss(appContext)
        ConsoleGuardService.start(appContext)
        onProgress("Yonbox Console Siap!")
        return ActionOutcome(
            true,
            "Yonbox Console aktif (${options.targetHz}Hz)! ${frozenTargets.size} app dibekukan & notifikasi diblokir."
        )
    }

    suspend fun updateActiveConsoleExceptions(updatedOptions: ConsoleModeOptions): ActionOutcome {
        repository.saveConsoleOptions(updatedOptions)
        val snap = repository.consoleSnapshot.value
        if (!snap.active) {
            return ActionOutcome(true, "Pengecualian Console disimpan.")
        }

        val nowExcepted = updatedOptions.keepBackgroundPackages + updatedOptions.extraConsoleShelfPackages
        val newlyFreed = (snap.frozenPackages + snap.restrictedPackages)
            .distinct()
            .filter { it in nowExcepted }

        newlyFreed.forEach { pkg ->
            executor.exec(ConsoleModeEngine.buildAllowSingleExceptionCommand(pkg))
        }

        repository.saveConsoleSnapshot(
            snap.copy(
                options = updatedOptions,
                frozenPackages = snap.frozenPackages.filterNot { it in nowExcepted },
                restrictedPackages = snap.restrictedPackages.filterNot { it in nowExcepted },
                allowedNetPackages = (snap.allowedNetPackages + nowExcepted).distinct().sorted()
            )
        )
        ConsoleGuardService.refreshNotification(appContext)
        return ActionOutcome(
            true,
            if (newlyFreed.isNotEmpty()) {
                "${newlyFreed.size} app dicairkan & ditambahkan ke Yonbox Sidekick."
            } else {
                "Daftar pengecualian Yonbox Console diperbarui."
            }
        )
    }

    suspend fun launchFloatingExceptionApp(packageName: String): ActionOutcome {
        val dm = appContext.resources.displayMetrics
        val w = maxOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1280)
        val h = minOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(720)
        val winH = (h * 0.86f).toInt()
        val winW = (winH * 0.56f).toInt().coerceIn((w * 0.30f).toInt(), (w * 0.44f).toInt())
        val left = (w - winW - (w * 0.05f).toInt()).coerceAtLeast(20)
        val top = ((h - winH) / 2).coerceAtLeast(20)
        val right = left + winW
        val bottom = top + winH

        val res = executor.exec(
            ConsoleModeEngine.buildLaunchFloatingWindowCommand(
                packageName = packageName,
                left = left,
                top = top,
                right = right,
                bottom = bottom
            )
        )
        return if (res.isSuccess) {
            ActionOutcome(true, "Membuka $packageName dalam jendela melayang.")
        } else {
            val ok = launchPackage(packageName)
            ActionOutcome(ok, if (ok) "Membuka $packageName." else "Gagal membuka $packageName.")
        }
    }

    suspend fun toggleConsoleWifi(enable: Boolean): ActionOutcome {
        val res = executor.exec(ConsoleModeEngine.buildToggleWifiCommand(enable))
        return res.toOutcome(if (enable) "Wi-Fi dinyalakan." else "Wi-Fi dimatikan.")
    }

    suspend fun toggleConsoleBluetooth(enable: Boolean): ActionOutcome {
        val res = executor.exec(ConsoleModeEngine.buildToggleBluetoothCommand(enable))
        return res.toOutcome(if (enable) "Bluetooth dinyalakan." else "Bluetooth dimatikan.")
    }

    suspend fun setConsoleBrightness(value0To255: Int): ActionOutcome {
        val res = executor.exec(ConsoleModeEngine.buildSetBrightnessCommand(value0To255))
        return res.toOutcome("Kecerahan diperbarui.")
    }

    suspend fun toggleConsoleDnd(enable: Boolean): ActionOutcome {
        val current = repository.consoleSnapshot.value
        val res = executor.exec(
            ConsoleModeEngine.buildSetDndToggleCommand(
                enable = enable,
                totalSilence = current.options.totalSilenceDnd
            )
        )
        if (res.isSuccess && current.active) {
            val nextOpts = current.options.copy(focusDnd = enable)
            repository.saveConsoleOptions(nextOpts)
            repository.saveConsoleSnapshot(current.copy(options = nextOpts))
        }
        return res.toOutcome(if (enable) "Blokir notifikasi aktif." else "Blokir notifikasi dijeda sementara.")
    }

    suspend fun setConsolePerfMode(wildBoost: Boolean, targetHz: Int): ActionOutcome {
        val cmd = if (wildBoost) {
            CommandBuilder.buildSessionWildBoost(targetHz, capabilities)
        } else {
            CommandBuilder.buildSessionCoolLockHz(targetHz, capabilities)
        }
        val res = executor.exec(cmd)
        if (res.isSuccess) {
            val current = repository.consoleSnapshot.value
            val nextOpts = current.options.copy(wildBoost = wildBoost, targetHz = targetHz)
            repository.saveConsoleOptions(nextOpts)
            if (current.active) {
                repository.saveConsoleSnapshot(current.copy(options = nextOpts))
                ConsoleGuardService.refreshNotification(appContext)
            }
        }
        val modeLabel = if (wildBoost) "Booster" else "Adem"
        return res.toOutcome("Mode $modeLabel ${targetHz}Hz aktif.")
    }

    suspend fun captureConsoleScreenshot(): ActionOutcome {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "Yonbox_Console_$stamp.png"
        val res = executor.exec(ConsoleModeEngine.buildCaptureScreenshotCommand(name))
        return if (res.isSuccess && res.output.contains("SHOT_OK")) {
            ActionOutcome(true, "Screenshot tersimpan di DCIM/Screenshots/$name")
        } else {
            ActionOutcome(false, "Gagal mengambil screenshot.")
        }
    }

    suspend fun isPackageRunning(packageName: String): Boolean {
        if (!CommandBuilder.isValidPackageName(packageName)) return false
        val res = executor.exec(ConsoleModeEngine.buildIsPackageRunningCommand(packageName))
        return res.isSuccess && res.output.contains("RUNNING")
    }

    suspend fun refreshRunningConsoleGames(candidatePackages: List<String>) {
        if (candidatePackages.isEmpty()) {
            _runningConsoleGames.value = emptySet()
            return
        }
        val res = executor.exec("ps -A -o NAME 2>/dev/null | sed 's/:.*//' | sort -u")
        if (!res.isSuccess) return
        val runningSet = res.output.lineSequence().map { it.trim() }.toHashSet()
        _runningConsoleGames.value = candidatePackages.filter { it in runningSet }.toSet()
    }

    suspend fun closeGameFromConsole(packageName: String): ActionOutcome {
        val res = executor.exec(ConsoleModeEngine.buildForceStopGameCommand(packageName))
        _runningConsoleGames.value = _runningConsoleGames.value - packageName
        val current = repository.consoleSnapshot.value
        if (current.active && current.activeGamePackage == packageName) {
            repository.saveConsoleSnapshot(current.copy(activeGamePackage = null))
            ConsoleGuardService.refreshNotification(appContext)
        }
        return res.toOutcome("Game ditutup bersih.")
    }

    suspend fun thawPendingConsoleApps(): ActionOutcome {
        val snap = repository.consoleSnapshot.value
        val targets = (snap.frozenPackages + snap.restrictedPackages).distinct()
        val res = executor.exec(
            ConsoleModeEngine.buildExitConsoleCommand(
                snapshot = snap,
                caps = capabilities,
                appPackageId = appContext.packageName
            )
        )
        runCatching {
            val alias = ComponentName(appContext.packageName, ConsoleModeEngine.CONSOLE_HOME_CLASS)
            appContext.packageManager.setComponentEnabledSetting(
                alias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal mencairkan aplikasi. Pastikan ADB / Shizuku aktif." })
        }
        repository.clearConsoleSnapshot()
        return ActionOutcome(true, "${targets.size} aplikasi & pengaturan sistem berhasil dipulihkan normal.")
    }

    /**
     * Smart Launch / Resume from Yonbox Console:
     * - If the game is ALREADY running in memory (`pidof` active) and `forceRestart == false`,
     *   resumes the existing task directly (`REORDER_TO_FRONT`) with ZERO `am force-stop` / relogin!
     * - Applies per-app profile only on cold launch or explicit `forceRestart`.
     */
    suspend fun launchGameFromConsole(
        packageName: String,
        telemetry: DeviceTelemetry,
        reportedGameFps: Int? = null,
        forceRestart: Boolean = false
    ): ActionOutcome {
        val current = repository.consoleSnapshot.value
        val hasShell = executor.resolveActiveBackend() != ActiveBackend.NONE
        if (current.active) {
            repository.saveConsoleSnapshot(current.copy(activeGamePackage = packageName))
            ConsoleGuardService.refreshNotification(appContext)
        }

        if (!hasShell) {
            val launched = resumeOrLaunchPackage(packageName)
            return if (launched) {
                ActionOutcome(true, "Membuka game di Yonbox Console Lite.")
            } else {
                ActionOutcome(false, "Gagal membuka $packageName.")
            }
        }

        val alreadyRunning = !forceRestart && isPackageRunning(packageName)
        if (!alreadyRunning) {
            val savedProfile = repository.profiles.value.firstOrNull { it.packageName == packageName }
            if (savedProfile != null) {
                applyProfile(savedProfile, telemetry, reportedGameFps, launchAfter = false)
            }
        }

        val launched = resumeOrLaunchPackage(packageName)
        if (launched) {
            _runningConsoleGames.value = _runningConsoleGames.value + packageName
        }
        return if (launched) {
            ActionOutcome(
                true,
                if (alreadyRunning) "Melanjutkan sesi game tanpa relogin." else "Membuka game di Yonbox Console."
            )
        } else {
            ActionOutcome(false, "Gagal membuka $packageName.")
        }
    }

    private fun resumeOrLaunchPackage(packageName: String): Boolean {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
        return runCatching {
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun markConsoleShelfForeground() {
        val current = repository.consoleSnapshot.value
        if (current.active && current.activeGamePackage != null) {
            repository.saveConsoleSnapshot(current.copy(activeGamePackage = null))
            ConsoleGuardService.refreshNotification(appContext)
        }
    }

    suspend fun cleanConsoleBackgroundRam(): ActionOutcome {
        val res = executor.exec("set +e\nam kill-all >/dev/null 2>&1\npm trim-caches 512M >/dev/null 2>&1\necho CLEAN_OK")
        return res.toOutcome("RAM & cache latar dibersihkan untuk fokus game.")
    }

    suspend fun exitConsoleMode(): ActionOutcome {
        val snapshot = repository.consoleSnapshot.value
        ConsoleGuardService.stop(appContext)

        val res = executor.exec(
            ConsoleModeEngine.buildExitConsoleCommand(
                snapshot = snapshot,
                caps = capabilities,
                appPackageId = appContext.packageName
            )
        )

        // Extra local failsafe to ensure ConsoleHomeAlias is disabled even if shell was interrupted
        runCatching {
            val alias = ComponentName(appContext.packageName, ConsoleModeEngine.CONSOLE_HOME_CLASS)
            appContext.packageManager.setComponentEnabledSetting(
                alias,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }

        SessionNotificationHelper.dismiss(appContext)

        return if (res.isSuccess) {
            repository.clearConsoleSnapshot()
            repository.setActiveSystemSessionLabel(null)
            ActionOutcome(true, "Keluar dari Yonbox Console. Semua aplikasi cair, Home, Shade, notifikasi & sidebar pulih normal.")
        } else {
            if (snapshot.frozenPackages.isNotEmpty()) {
                repository.saveConsoleSnapshot(
                    snapshot.copy(active = false, activeGamePackage = null, pendingThawAfterReboot = true)
                )
            } else {
                repository.clearConsoleSnapshot()
            }
            ActionOutcome(
                false,
                res.output.ifBlank { "Home alias sudah dimatikan secara lokal, namun sebagian app masih perlu dicairkan setelah ADB terhubung ulang." }
            )
        }
    }

    suspend fun readThermalHeadroom(): Float? {
        if (!capabilities.supportsThermalHeadroom) return null
        NativeSystemHelper.readThermalHeadroomNative(appContext)?.let { return it }
        if (executor.resolveActiveBackend() == ActiveBackend.NONE) return null
        val res = executor.exec(CommandBuilder.buildReadThermalHeadroomCommand())
        if (!res.isSuccess) return null
        return Regex("([0-9]+\\.[0-9]+|[0-9]+)").find(res.output.substringAfter("seconds:", res.output))
            ?.groupValues?.getOrNull(1)?.toFloatOrNull()
    }

    fun launchGameStandard(profile: AppProfile): ActionOutcome {
        val ok = launchPackage(profile.packageName)
        return if (ok) {
            ActionOutcome(true, "${profile.appLabel} dibuka (Mode Standar).")
        } else {
            ActionOutcome(false, "Gagal membuka ${profile.appLabel}.")
        }
    }

    suspend fun measureNetworkPing(): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        val samples = mutableListOf<Long>()
        val targets = listOf("1.1.1.1" to 443, "8.8.8.8" to 443)
        repeat(4) { i ->
            val (host, port) = targets[i % targets.size]
            val t0 = System.nanoTime()
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), 1500)
                }
                true
            }.getOrDefault(false)
            if (ok) {
                samples += (System.nanoTime() - t0) / 1_000_000L
            }
        }
        if (samples.isEmpty()) return@withContext null
        val avg = samples.average().roundToInt()
        val jitter = if (samples.size >= 2) {
            samples.zipWithNext { a, b -> abs(a - b) }.average().roundToInt()
        } else 0
        avg to jitter
    }

    fun launchPackage(packageName: String): Boolean {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            appContext.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    private fun ExecResult.toOutcome(successMsg: String): ActionOutcome {
        return if (isSuccess) ActionOutcome(true, successMsg)
        else ActionOutcome(false, output.ifBlank { "Perintah gagal (exit $exitCode)" })
    }
}

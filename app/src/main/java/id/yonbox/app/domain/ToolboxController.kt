package id.yonbox.app.domain

import android.content.Context
import android.content.Intent
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.ProfileRepository
import id.yonbox.app.data.SmartProfileMode
import id.yonbox.app.service.SessionNotificationHelper
import id.yonbox.app.shell.ExecResult
import id.yonbox.app.shell.HybridCommandExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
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
            SessionNotificationHelper.showActiveSession(appContext, "Sesi Sistem · Adem", null, "Layar", "${hz}Hz")
        }
        return res.toOutcome("Sistem: Mode Adem ${hz}Hz aktif (Balanced + Smart FPS off).")
    }

    suspend fun setSessionWildBoost(targetHz: Int): ActionOutcome {
        val hz = CommandBuilder.pickClosestSupportedHz(targetHz, capabilities.supportedRefreshRates)
        val res = executor.exec(CommandBuilder.buildSessionWildBoost(hz, capabilities))
        if (res.isSuccess) {
            SessionNotificationHelper.showActiveSession(appContext, "Sesi Sistem · Booster", null, "Layar", "${hz}Hz")
        }
        return res.toOutcome("Sistem: Booster ${hz}Hz aktif — pantau suhu baterai.")
    }

    suspend fun setFocusDnd(enable: Boolean): ActionOutcome {
        val res = executor.exec(CommandBuilder.buildFocusDndCommand(enable))
        return res.toOutcome(if (enable) "Sistem: Focus DND aktif." else "Sistem: Focus DND dimatikan.")
    }

    suspend fun setLockBrightness(lockManual: Boolean): ActionOutcome {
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
        val base = CommandBuilder.buildRestoreSessionNormal(capabilities)
        val cmd = if (restoreAutoBrightness) "$base\n${CommandBuilder.buildLockBrightnessCommand(false)}" else base
        val res = executor.exec(cmd)
        SessionNotificationHelper.dismiss(appContext)
        return res.toOutcome("Sistem dipulihkan ke normal (Hz adaptif, animasi 1×, DND off).")
    }

    // === HEMAT BATERAI ULTRA PRO MAX (100% Reversible with Auto-Backup) ===

    suspend fun activateUltraBattery(options: UltraBatteryOptions): ActionOutcome {
        if (repository.ultraBattery.value.active) {
            return ActionOutcome(true, "Hemat Ultra Pro Max sudah aktif.")
        }

        // 1. Snapshot current system settings
        val bakRes = executor.exec(UltraBatteryEngine.buildBackupSettingsCommand())
        if (!bakRes.isSuccess) {
            return ActionOutcome(false, bakRes.output.ifBlank { "Gagal backup pengaturan sebelum aktivasi." })
        }
        val settingsBackup = UltraBatteryEngine.parseBackupOutput(bakRes.output)

        // 2. Discover 3rd-party packages to freeze (respecting essentials + user whitelist)
        val frozenTargets = if (options.layerFreezeApps) {
            val listRes = executor.exec(UltraBatteryEngine.buildListThirdPartyPackagesCommand())
            if (listRes.isSuccess) {
                val allThirdParty = listRes.output.lines().map { it.trim() }.filter { it.isNotEmpty() }
                UltraBatteryEngine.filterFreezeTargets(allThirdParty, repository.whitelist.value)
            } else emptyList()
        } else emptyList()

        val socialTargets = if (options.restrictSocialBackground) {
            UltraBatteryEngine.SOCIAL_RESTRICT_PACKAGES
        } else emptyList()

        // Save snapshot BEFORE applying destructive/freeze changes so recovery is always possible
        val snapshot = UltraBatterySnapshot(
            active = true,
            activatedAtMs = System.currentTimeMillis(),
            options = options,
            settingsBackup = settingsBackup,
            frozenPackages = frozenTargets,
            restrictedSocialPackages = socialTargets
        )
        repository.saveUltraBatterySnapshot(snapshot)

        // 3. Apply Layer 1–3 (Display/Haptic, Battery Saver + Aggressive Doze, Radio/Scan)
        val layerRes = executor.exec(UltraBatteryEngine.buildActivateLayersCommand(options, capabilities))
        if (!layerRes.isSuccess) {
            return ActionOutcome(false, layerRes.output.ifBlank { "Gagal menerapkan layer Hemat Ultra." })
        }

        // 4. Freeze non-whitelisted apps & restrict social background
        if (frozenTargets.isNotEmpty() || socialTargets.isNotEmpty()) {
            executor.exec(UltraBatteryEngine.buildFreezePackagesCommand(frozenTargets, socialTargets))
        }

        SessionNotificationHelper.showActiveSession(
            appContext,
            "Hemat Ultra Pro Max",
            null,
            "60Hz · Doze",
            "${frozenTargets.size} app beku"
        )
        return ActionOutcome(true, "Hemat Ultra Pro Max aktif! (${frozenTargets.size} app dibekukan, 100% bisa dipulihkan).")
    }

    suspend fun allowSingleFrozenApp(packageName: String, launchAfter: Boolean = true): ActionOutcome {
        val current = repository.ultraBattery.value
        val res = executor.exec(UltraBatteryEngine.buildAllowSinglePackageCommand(packageName))
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal membuka app darurat." })
        }
        val updated = current.copy(frozenPackages = current.frozenPackages.filterNot { it == packageName })
        repository.saveUltraBatterySnapshot(updated)
        if (launchAfter) launchPackage(packageName)
        return ActionOutcome(true, "App dicairkan & dibuka sementara.")
    }

    suspend fun deactivateUltraBattery(): ActionOutcome {
        val snapshot = repository.ultraBattery.value
        val cmd = UltraBatteryEngine.buildRestoreAllCommand(snapshot, capabilities)
        val res = executor.exec(cmd)
        if (!res.isSuccess) {
            return ActionOutcome(false, res.output.ifBlank { "Gagal memulihkan Hemat Ultra." })
        }
        val count = snapshot.frozenPackages.size
        repository.clearUltraBatterySnapshot()
        SessionNotificationHelper.dismiss(appContext)
        return ActionOutcome(true, "Hemat Ultra dimatikan! $count app dicairkan & semua setting kembali normal.")
    }

    suspend fun readThermalHeadroom(): Float? {
        if (!capabilities.supportsThermalHeadroom) return null
        val res = executor.exec(CommandBuilder.buildReadThermalHeadroomCommand())
        if (!res.isSuccess) return null
        return Regex("([0-9]+\\.[0-9]+|[0-9]+)").find(res.output.substringAfter("seconds:", res.output))
            ?.groupValues?.getOrNull(1)?.toFloatOrNull()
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

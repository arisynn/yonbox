package id.yonbox.app.domain

import android.content.Context
import android.content.Intent
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.LaunchPerfMode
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

    suspend fun applyProfile(
        profile: AppProfile,
        telemetry: DeviceTelemetry,
        launchAfter: Boolean = false
    ): ActionOutcome {
        val resolved = SmartModeEngine.resolve(profile, capabilities, telemetry)
        val effectiveProfile = profile.copy(
            downscale = resolved.downscale,
            fpsTarget = resolved.fpsTarget,
            launchPerfMode = resolved.launchPerfMode,
            cleanBackgroundOnLaunch = resolved.cleanBackground,
            enableDndOnLaunch = resolved.enableDnd
        )
        repository.upsertProfile(profile)

        val steps = mutableListOf<String>()
        if (profile.smartMode == SmartProfileMode.NORMAL) {
            steps += CommandBuilder.buildResetPerAppProfile(profile.packageName, capabilities)
            if (launchAfter) {
                steps += CommandBuilder.buildRestoreSessionNormal(capabilities)
            }
        } else {
            if (capabilities.supportsPerAppDownscale || capabilities.supportsGameManager) {
                steps += CommandBuilder.buildApplyPerAppProfile(effectiveProfile, capabilities)
            }
            if (launchAfter) {
                val targetHz = if (resolved.fpsTarget.fps > 0) {
                    resolved.fpsTarget.fps
                } else {
                    capabilities.supportedRefreshRates.maxOrNull() ?: 60
                }
                when (resolved.launchPerfMode) {
                    LaunchPerfMode.COOL_MATCH_HZ -> steps += CommandBuilder.buildSessionCoolLockHz(targetHz, capabilities)
                    LaunchPerfMode.WILD_BOOST -> steps += CommandBuilder.buildSessionWildBoost(targetHz, capabilities)
                    LaunchPerfMode.NONE -> Unit
                }
                if (resolved.cleanBackground) {
                    steps += CommandBuilder.buildCleanBackgroundCommand(profile.packageName, repository.whitelist.value)
                }
                if (resolved.enableDnd) {
                    steps += CommandBuilder.buildFocusDndCommand(true)
                }
            }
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
            if (profile.smartMode != SmartProfileMode.NORMAL &&
                (resolved.launchPerfMode != LaunchPerfMode.NONE || resolved.enableDnd)
            ) {
                SessionNotificationHelper.showActiveSession(
                    appContext,
                    profile.appLabel,
                    profile.packageName,
                    "${profile.smartMode.label} · ${resolved.downscale.shortLabel}",
                    resolved.fpsTarget.label
                )
            } else if (profile.smartMode == SmartProfileMode.NORMAL) {
                SessionNotificationHelper.dismiss(appContext)
            }
            launchPackage(profile.packageName)
            return ActionOutcome(true, "${profile.appLabel} (${resolved.reason})")
        }

        return if (profile.smartMode == SmartProfileMode.NORMAL) {
            ActionOutcome(true, "${profile.appLabel} diset ke Normal (bawaan HP).")
        } else {
            ActionOutcome(true, "${profile.appLabel} siap · ${resolved.reason}")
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
        return ActionOutcome(true, "${profile.appLabel} dikembalikan ke Normal (bawaan HP).")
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

    suspend fun setSessionCoolHz(targetHz: Int): ActionOutcome {
        val hz = CommandBuilder.pickClosestSupportedHz(targetHz, capabilities.supportedRefreshRates)
        val res = executor.exec(CommandBuilder.buildSessionCoolLockHz(hz, capabilities))
        if (res.isSuccess) {
            SessionNotificationHelper.showActiveSession(appContext, "Sesi Adem", null, "Per-App", "${hz}Hz")
        }
        return res.toOutcome("Mode Adem ${hz}Hz aktif (Balanced + Smart FPS off).")
    }

    suspend fun setSessionWildBoost(targetHz: Int): ActionOutcome {
        val hz = CommandBuilder.pickClosestSupportedHz(targetHz, capabilities.supportedRefreshRates)
        val res = executor.exec(CommandBuilder.buildSessionWildBoost(hz, capabilities))
        if (res.isSuccess) {
            SessionNotificationHelper.showActiveSession(appContext, "Wild Booster", null, "Per-App", "${hz}Hz")
        }
        return res.toOutcome("Wild Booster ${hz}Hz aktif — pantau suhu baterai.")
    }

    suspend fun setFocusDnd(enable: Boolean): ActionOutcome {
        val res = executor.exec(CommandBuilder.buildFocusDndCommand(enable))
        return res.toOutcome(if (enable) "Focus DND aktif (notifikasi disenyapkan)." else "Focus DND dimatikan.")
    }

    suspend fun cleanBackground(targetPackage: String? = null): ActionOutcome {
        val cmd = CommandBuilder.buildCleanBackgroundCommand(targetPackage, repository.whitelist.value)
        val res = executor.exec(cmd)
        if (!res.isSuccess) return ActionOutcome(false, res.output.ifBlank { "Gagal membersihkan background." })
        val count = Regex("CLEANED:(\\d+)").find(res.output)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return ActionOutcome(true, "$count aplikasi background ditutup (target & musik tetap aman).")
    }

    suspend fun restoreSessionNormal(): ActionOutcome {
        val res = executor.exec(CommandBuilder.buildRestoreSessionNormal(capabilities))
        SessionNotificationHelper.dismiss(appContext)
        return res.toOutcome("Sesi dipulihkan ke normal (Hz adaptif, thermal normal, DND off).")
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

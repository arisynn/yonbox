package id.yonbox.app.domain

import android.os.Build
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.SmartProfileMode

enum class HardwareTier(val label: String) {
    ENTRY("Entry / Ringan"),
    MID("Menengah"),
    FLAGSHIP("Flagship")
}

/**
 * Pure per-app tuning result (strictly scoped to the target app — NEVER changes global system Hz/thermal/DND!).
 */
data class ResolvedTuning(
    val downscale: DownscalePreset,
    val fpsTarget: FpsTarget,
    val maxSupportedFps: Int,
    val isFpsCapVerified: Boolean,
    val reason: String
)

object SmartModeEngine {

    fun classifyHardwareTier(
        totalRamGb: Float,
        cpuCores: Int,
        maxRefreshRateHz: Int,
        socModel: String = ""
    ): HardwareTier {
        val soc = socModel.uppercase()
        val isFlagshipSoc = FLAGSHIP_SOC_HINTS.any { soc.contains(it) }
        val isMidSoc = MID_SOC_HINTS.any { soc.contains(it) }

        return when {
            isFlagshipSoc || (totalRamGb >= 9.5f && maxRefreshRateHz >= 120) -> HardwareTier.FLAGSHIP
            isMidSoc || (totalRamGb >= 5.5f && cpuCores >= 8) -> HardwareTier.MID
            else -> HardwareTier.ENTRY
        }
    }

    fun resolve(
        profile: AppProfile,
        caps: DeviceCapabilities,
        telemetry: DeviceTelemetry,
        reportedGameFps: Int? = null
    ): ResolvedTuning {
        val deviceMaxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
        val fpsCap = GameFpsCatalog.detectMaxFps(
            packageName = profile.packageName,
            deviceMaxHz = deviceMaxHz,
            gameManagerReportedFps = reportedGameFps
        )
        val effectiveMaxFps = if (profile.unlockAllFpsOptions) deviceMaxHz else fpsCap.maxSupportedFps

        val temp = telemetry.batteryTempC
        val lowBattery = telemetry.batteryLevel in 1..18 && !telemetry.isCharging
        val warm = temp >= 40.0f || (telemetry.isCharging && temp >= 38.5f)
        val hot = temp >= 42.5f
        val tier = caps.hardwareTier

        return when (profile.smartMode) {
            SmartProfileMode.NORMAL -> ResolvedTuning(
                downscale = DownscalePreset.ORIGINAL,
                fpsTarget = FpsTarget.DEFAULT,
                maxSupportedFps = fpsCap.maxSupportedFps,
                isFpsCapVerified = fpsCap.isVerified,
                reason = "Normal · Bawaan game (maks ${fpsCap.maxSupportedFps} FPS)"
            )

            SmartProfileMode.AUTO -> resolveAuto(
                tier = tier,
                effectiveMaxFps = effectiveMaxFps,
                capInfo = fpsCap,
                displayWidth = telemetry.displayWidth,
                supportsDownscale = caps.supportsPerAppDownscale,
                supportsGameMgr = caps.supportsGameManager,
                hot = hot,
                warm = warm,
                lowBattery = lowBattery,
                tempC = temp
            )

            SmartProfileMode.COOL -> {
                val scale = when {
                    !caps.supportsPerAppDownscale -> DownscalePreset.ORIGINAL
                    telemetry.displayWidth >= 1080 -> DownscalePreset.P65
                    telemetry.displayWidth >= 720 -> DownscalePreset.P75
                    else -> DownscalePreset.ORIGINAL
                }
                val rawFps = when {
                    hot || lowBattery -> pickMaxFpsTarget(effectiveMaxFps, cap = 60)
                    tier == HardwareTier.FLAGSHIP && !warm -> pickMaxFpsTarget(effectiveMaxFps, cap = 90)
                    else -> pickMaxFpsTarget(effectiveMaxFps, cap = 60)
                }
                val fps = if (caps.supportsGameManager) rawFps else FpsTarget.DEFAULT
                ResolvedTuning(
                    downscale = scale,
                    fpsTarget = fps,
                    maxSupportedFps = fpsCap.maxSupportedFps,
                    isFpsCapVerified = fpsCap.isVerified,
                    reason = "Adem · ${tier.label} → ${scale.shortLabel} · ${fps.label}"
                )
            }

            SmartProfileMode.COMPETITIVE -> {
                val rawScale = when (tier) {
                    HardwareTier.FLAGSHIP -> if (hot) DownscalePreset.P50 else DownscalePreset.P65
                    HardwareTier.MID -> if (warm) DownscalePreset.P50 else DownscalePreset.P60
                    HardwareTier.ENTRY -> DownscalePreset.P45
                }
                val scale = if (caps.supportsPerAppDownscale) rawScale else DownscalePreset.ORIGINAL
                val rawFps = pickMaxFpsTarget(effectiveMaxFps, cap = if (tier == HardwareTier.ENTRY) 60 else 120)
                val fps = if (caps.supportsGameManager) rawFps else FpsTarget.DEFAULT
                ResolvedTuning(
                    downscale = scale,
                    fpsTarget = fps,
                    maxSupportedFps = fpsCap.maxSupportedFps,
                    isFpsCapVerified = fpsCap.isVerified,
                    reason = "Kompetitif · ${tier.label} → ${scale.shortLabel} · ${fps.label}"
                )
            }

            SmartProfileMode.CUSTOM -> {
                val clampedFps = if (!profile.unlockAllFpsOptions && profile.fpsTarget.fps > effectiveMaxFps) {
                    pickMaxFpsTarget(effectiveMaxFps, cap = effectiveMaxFps)
                } else {
                    profile.fpsTarget
                }
                ResolvedTuning(
                    downscale = if (caps.supportsPerAppDownscale) profile.downscale else DownscalePreset.ORIGINAL,
                    fpsTarget = if (caps.supportsGameManager) clampedFps else FpsTarget.DEFAULT,
                    maxSupportedFps = fpsCap.maxSupportedFps,
                    isFpsCapVerified = fpsCap.isVerified,
                    reason = "Kustom · ${profile.downscale.shortLabel} · ${clampedFps.label}"
                )
            }
        }
    }

    private fun resolveAuto(
        tier: HardwareTier,
        effectiveMaxFps: Int,
        capInfo: GameFpsCatalog.FpsCapability,
        displayWidth: Int,
        supportsDownscale: Boolean,
        supportsGameMgr: Boolean,
        hot: Boolean,
        warm: Boolean,
        lowBattery: Boolean,
        tempC: Float
    ): ResolvedTuning {
        val tempTag = if (tempC > 0f) "${"%.1f".format(java.util.Locale.US, tempC)}°C" else "Normal"

        val (rawScale, rawFps, desc) = when (tier) {
            HardwareTier.FLAGSHIP -> when {
                hot || lowBattery -> Triple(
                    DownscalePreset.P50,
                    pickMaxFpsTarget(effectiveMaxFps, cap = 60),
                    "Otomatis ($tempTag) · Jaga suhu"
                )
                warm -> Triple(
                    DownscalePreset.P65,
                    pickMaxFpsTarget(effectiveMaxFps, cap = 90),
                    "Otomatis ($tempTag) · Seimbang"
                )
                else -> Triple(
                    if (displayWidth >= 1080) DownscalePreset.P80 else DownscalePreset.ORIGINAL,
                    pickMaxFpsTarget(effectiveMaxFps, cap = 120),
                    "Otomatis · Flagship ($tempTag)"
                )
            }

            HardwareTier.MID -> when {
                hot || lowBattery -> Triple(
                    DownscalePreset.P45,
                    pickMaxFpsTarget(effectiveMaxFps, cap = 60),
                    "Otomatis ($tempTag) · Adem"
                )
                warm -> Triple(
                    DownscalePreset.P60,
                    pickMaxFpsTarget(effectiveMaxFps, cap = 60),
                    "Otomatis ($tempTag) · Stabil"
                )
                else -> Triple(
                    if (displayWidth >= 1080) DownscalePreset.P70 else DownscalePreset.P80,
                    pickMaxFpsTarget(effectiveMaxFps, cap = 90),
                    "Otomatis · Menengah ($tempTag)"
                )
            }

            HardwareTier.ENTRY -> {
                val scale = if (hot || displayWidth >= 1080) DownscalePreset.P45 else DownscalePreset.P60
                val fps = if (hot || lowBattery) FpsTarget.FPS_30 else pickMaxFpsTarget(effectiveMaxFps, cap = 60)
                Triple(scale, fps, "Otomatis · HP Ringan ($tempTag)")
            }
        }

        val scale = if (supportsDownscale) rawScale else DownscalePreset.ORIGINAL
        val fps = if (supportsGameMgr) rawFps else FpsTarget.DEFAULT

        return ResolvedTuning(
            downscale = scale,
            fpsTarget = fps,
            maxSupportedFps = capInfo.maxSupportedFps,
            isFpsCapVerified = capInfo.isVerified,
            reason = "$desc → ${scale.shortLabel} · ${fps.label}"
        )
    }

    private fun pickMaxFpsTarget(maxFps: Int, cap: Int): FpsTarget {
        val target = minOf(maxFps, cap)
        return when {
            target >= 120 -> FpsTarget.FPS_120
            target >= 90 -> FpsTarget.FPS_90
            target >= 60 -> FpsTarget.FPS_60
            target >= 45 -> FpsTarget.FPS_45
            else -> FpsTarget.FPS_30
        }
    }

    fun readSocModelSafe(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL ?: Build.HARDWARE ?: ""
        } else {
            Build.HARDWARE ?: ""
        }
    }

    private val FLAGSHIP_SOC_HINTS = listOf(
        "SM8750", "SM8650", "SM8550", "SM8475", "SM8450", "SM8635",
        "MT6991", "MT6989", "MT6985", "MT6983",
        "S5E9945", "S5E9935", "S5E9925",
        "TENSOR G4", "TENSOR G3"
    )

    private val MID_SOC_HINTS = listOf(
        "SM7675", "SM7550", "SM7475", "SM7450", "SM7325", "SM8250",
        "MT6897", "MT6896", "MT6895", "MT6893", "MT6886",
        "S5E8845", "S5E8835"
    )
}

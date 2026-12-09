package id.yonbox.app.domain

import android.os.Build
import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.LaunchPerfMode
import id.yonbox.app.data.SmartProfileMode

enum class HardwareTier(val label: String) {
    ENTRY("Entry / Ringan"),
    MID("Menengah"),
    FLAGSHIP("Flagship")
}

data class ResolvedTuning(
    val downscale: DownscalePreset,
    val fpsTarget: FpsTarget,
    val launchPerfMode: LaunchPerfMode,
    val cleanBackground: Boolean,
    val enableDnd: Boolean,
    val reason: String
)

/**
 * Adaptive device-aware tuning engine.
 * Inspects device RAM, SoC/CPU tier, native screen Hz/width, and live battery temp/level
 * to recommend the best anti-lag profile automatically for any Android phone.
 */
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
        telemetry: DeviceTelemetry
    ): ResolvedTuning {
        val maxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
        val temp = telemetry.batteryTempC
        val lowBattery = telemetry.batteryLevel in 1..18 && !telemetry.isCharging
        val warm = temp >= 40.0f || (telemetry.isCharging && temp >= 38.5f)
        val hot = temp >= 42.5f
        val tier = caps.hardwareTier

        return when (profile.smartMode) {
            SmartProfileMode.NORMAL -> ResolvedTuning(
                downscale = DownscalePreset.ORIGINAL,
                fpsTarget = FpsTarget.DEFAULT,
                launchPerfMode = LaunchPerfMode.NONE,
                cleanBackground = false,
                enableDnd = false,
                reason = "Bawaan HP · Tanpa batas skala atau FPS"
            )

            SmartProfileMode.AUTO -> resolveAuto(tier, maxHz, telemetry.displayWidth, hot, warm, lowBattery, temp)

            SmartProfileMode.COOL -> {
                val scale = when {
                    telemetry.displayWidth >= 1080 -> DownscalePreset.P65
                    telemetry.displayWidth >= 720 -> DownscalePreset.P75
                    else -> DownscalePreset.ORIGINAL
                }
                val fps = when {
                    hot || lowBattery -> FpsTarget.FPS_60
                    tier == HardwareTier.FLAGSHIP && maxHz >= 90 && !warm -> FpsTarget.FPS_90
                    else -> FpsTarget.FPS_60
                }
                ResolvedTuning(
                    downscale = if (caps.supportsPerAppDownscale) scale else DownscalePreset.ORIGINAL,
                    fpsTarget = if (caps.supportsGameManager) fps else FpsTarget.DEFAULT,
                    launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = false,
                    reason = "Adem · ${tier.label} → ${scale.shortLabel} · ${fps.label}"
                )
            }

            SmartProfileMode.COMPETITIVE -> {
                val scale = when (tier) {
                    HardwareTier.FLAGSHIP -> if (hot) DownscalePreset.P50 else DownscalePreset.P65
                    HardwareTier.MID -> if (warm) DownscalePreset.P50 else DownscalePreset.P60
                    HardwareTier.ENTRY -> DownscalePreset.P45
                }
                val fps = pickMaxFpsTarget(maxHz, cap = if (tier == HardwareTier.ENTRY) 60 else 120)
                ResolvedTuning(
                    downscale = if (caps.supportsPerAppDownscale) scale else DownscalePreset.ORIGINAL,
                    fpsTarget = if (caps.supportsGameManager) fps else FpsTarget.DEFAULT,
                    launchPerfMode = if (hot) LaunchPerfMode.COOL_MATCH_HZ else LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = true,
                    reason = "Kompetitif · ${tier.label} → ${scale.shortLabel} · ${fps.label} + DND"
                )
            }

            SmartProfileMode.CUSTOM -> ResolvedTuning(
                downscale = profile.downscale,
                fpsTarget = profile.fpsTarget,
                launchPerfMode = profile.launchPerfMode,
                cleanBackground = profile.cleanBackgroundOnLaunch,
                enableDnd = profile.enableDndOnLaunch,
                reason = "Kustom · ${profile.downscale.shortLabel} · ${profile.fpsTarget.label}"
            )
        }
    }

    private fun resolveAuto(
        tier: HardwareTier,
        maxHz: Int,
        displayWidth: Int,
        hot: Boolean,
        warm: Boolean,
        lowBattery: Boolean,
        tempC: Float
    ): ResolvedTuning {
        val tempTag = if (tempC > 0f) "${"%.1f".format(java.util.Locale.US, tempC)}°C" else "Normal"

        return when (tier) {
            HardwareTier.FLAGSHIP -> when {
                hot || lowBattery -> ResolvedTuning(
                    downscale = DownscalePreset.P50,
                    fpsTarget = FpsTarget.FPS_60,
                    launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = false,
                    reason = "Otomatis ($tempTag) · Mode jaga suhu → 50% · 60 FPS"
                )
                warm -> ResolvedTuning(
                    downscale = DownscalePreset.P65,
                    fpsTarget = pickMaxFpsTarget(maxHz, cap = 90),
                    launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = false,
                    reason = "Otomatis ($tempTag) · Seimbang hangat → 65% · ${pickMaxFpsTarget(maxHz, 90).label}"
                )
                else -> {
                    val fps = pickMaxFpsTarget(maxHz, cap = 120)
                    val scale = if (displayWidth >= 1080) DownscalePreset.P80 else DownscalePreset.ORIGINAL
                    ResolvedTuning(
                        downscale = scale,
                        fpsTarget = fps,
                        launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                        cleanBackground = false,
                        enableDnd = false,
                        reason = "Otomatis · Flagship ($tempTag) → ${scale.shortLabel} · ${fps.label}"
                    )
                }
            }

            HardwareTier.MID -> when {
                hot || lowBattery -> ResolvedTuning(
                    downscale = DownscalePreset.P45,
                    fpsTarget = FpsTarget.FPS_60,
                    launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = false,
                    reason = "Otomatis ($tempTag) · Ringan & adem → 45% · 60 FPS"
                )
                warm -> ResolvedTuning(
                    downscale = DownscalePreset.P60,
                    fpsTarget = FpsTarget.FPS_60,
                    launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = false,
                    reason = "Otomatis ($tempTag) · Stabil → 60% · 60 FPS"
                )
                else -> {
                    val fps = pickMaxFpsTarget(maxHz, cap = 90)
                    val scale = if (displayWidth >= 1080) DownscalePreset.P70 else DownscalePreset.P80
                    ResolvedTuning(
                        downscale = scale,
                        fpsTarget = fps,
                        launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                        cleanBackground = true,
                        enableDnd = false,
                        reason = "Otomatis · Menengah ($tempTag) → ${scale.shortLabel} · ${fps.label}"
                    )
                }
            }

            HardwareTier.ENTRY -> {
                val scale = if (hot || displayWidth >= 1080) DownscalePreset.P45 else DownscalePreset.P60
                val fps = if (hot || lowBattery) FpsTarget.FPS_45 else FpsTarget.FPS_60
                ResolvedTuning(
                    downscale = scale,
                    fpsTarget = fps,
                    launchPerfMode = LaunchPerfMode.COOL_MATCH_HZ,
                    cleanBackground = true,
                    enableDnd = false,
                    reason = "Otomatis · HP Ringan ($tempTag) → ${scale.shortLabel} · ${fps.label}"
                )
            }
        }
    }

    private fun pickMaxFpsTarget(maxHz: Int, cap: Int): FpsTarget {
        val target = minOf(maxHz, cap)
        return when {
            target >= 120 -> FpsTarget.FPS_120
            target >= 90 -> FpsTarget.FPS_90
            target >= 60 -> FpsTarget.FPS_60
            else -> FpsTarget.FPS_45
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
        "SM8750", "SM8650", "SM8550", "SM8475", "SM8450", "SM8635", // Snapdragon 8 Elite / 8 Gen 3 / 2 / 1 / 8s Gen 3
        "MT6991", "MT6989", "MT6985", "MT6983",                     // Dimensity 9400 / 9300 / 9200 / 9000
        "S5E9945", "S5E9935", "S5E9925",                            // Exynos 2400 / 2200
        "TENSOR G4", "TENSOR G3"
    )

    private val MID_SOC_HINTS = listOf(
        "SM7675", "SM7550", "SM7475", "SM7450", "SM7325", "SM8250",
        "MT6897", "MT6896", "MT6895", "MT6893", "MT6886",
        "S5E8845", "S5E8835"
    )
}

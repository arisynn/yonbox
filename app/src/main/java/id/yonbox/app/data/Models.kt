package id.yonbox.app.data

import android.os.Build
import id.yonbox.app.domain.HardwareTier
import id.yonbox.app.domain.SmartModeEngine
import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap")
}

@Serializable
enum class SmartProfileMode(val label: String, val tagline: String) {
    AUTO("Otomatis", "Menyesuaikan spek HP & suhu"),
    NORMAL("Normal", "Bawaan HP tanpa perubahan"),
    COOL("Adem", "Sejuk & hemat baterai"),
    COMPETITIVE("Kompetitif", "Fokus FPS stabil + DND"),
    CUSTOM("Kustom", "Atur skala & FPS manual")
}

enum class OemVendor(val displayName: String) {
    XIAOMI("Xiaomi / POCO / HyperOS"),
    SAMSUNG("Samsung One UI"),
    OPLUS("OPPO / Realme / OnePlus"),
    VIVO("vivo / iQOO"),
    GENERIC("Android Standar")
}

data class DeviceCapabilities(
    val sdkInt: Int,
    val androidRelease: String,
    val deviceLabel: String,
    val oem: OemVendor,
    val hardwareTier: HardwareTier,
    val totalRamGb: Float,
    val socModel: String,
    val supportsPerAppDownscale: Boolean,
    val supportsGameManager: Boolean,
    val supportsWirelessPairing: Boolean,
    val supportsThermalHeadroom: Boolean,
    val supportsFixedPerfMode: Boolean,
    val supportedRefreshRates: List<Int>
) {
    companion object {
        fun detect(
            sdkInt: Int = Build.VERSION.SDK_INT,
            release: String = Build.VERSION.RELEASE ?: "?",
            manufacturer: String = Build.MANUFACTURER ?: "",
            brand: String = Build.BRAND ?: "",
            model: String = Build.MODEL ?: "",
            refreshRates: List<Int> = listOf(60),
            totalRamGb: Float = 8f,
            cpuCores: Int = 8,
            socModel: String = ""
        ): DeviceCapabilities {
            val combined = "$manufacturer $brand".lowercase()
            val oem = when {
                combined.contains("xiaomi") || combined.contains("poco") || combined.contains("redmi") -> OemVendor.XIAOMI
                combined.contains("samsung") -> OemVendor.SAMSUNG
                combined.contains("oppo") || combined.contains("realme") || combined.contains("oneplus") -> OemVendor.OPLUS
                combined.contains("vivo") || combined.contains("iqoo") -> OemVendor.VIVO
                else -> OemVendor.GENERIC
            }
            val cleanRates = refreshRates.distinct().sorted().ifEmpty { listOf(60) }
            val maxHz = cleanRates.maxOrNull() ?: 60
            val tier = SmartModeEngine.classifyHardwareTier(
                totalRamGb = totalRamGb,
                cpuCores = cpuCores,
                maxRefreshRateHz = maxHz,
                socModel = socModel
            )
            return DeviceCapabilities(
                sdkInt = sdkInt,
                androidRelease = release,
                deviceLabel = listOf(brand, model).filter { it.isNotBlank() }.distinct().joinToString(" ").ifBlank { "Android" },
                oem = oem,
                hardwareTier = tier,
                totalRamGb = totalRamGb,
                socModel = socModel,
                supportsPerAppDownscale = sdkInt >= Build.VERSION_CODES.S, // Android 12+
                supportsGameManager = sdkInt >= Build.VERSION_CODES.S,     // Android 12+
                supportsWirelessPairing = sdkInt >= Build.VERSION_CODES.R, // Android 11+
                supportsThermalHeadroom = sdkInt >= Build.VERSION_CODES.R, // Android 11+
                supportsFixedPerfMode = sdkInt >= Build.VERSION_CODES.R,   // Android 11+
                supportedRefreshRates = cleanRates
            )
        }
    }
}

@Serializable
enum class DownscalePreset(
    val percent: Int,
    val ratio: Float,
    val compatChangeName: String?,
    val shortLabel: String,
    val approxTag: String
) {
    ORIGINAL(100, 1.0f, null, "Asli", "100%"),
    P90(90, 0.90f, "DOWNSCALE_90", "90%", "Ringan"),
    P80(80, 0.80f, "DOWNSCALE_80", "80%", "Tajam"),
    P75(75, 0.75f, "DOWNSCALE_75", "75%", "Seimbang"),
    P70(70, 0.70f, "DOWNSCALE_70", "70%", "~756p"),
    P65(65, 0.65f, "DOWNSCALE_65", "65%", "~720p"),
    P60(60, 0.60f, "DOWNSCALE_60", "60%", "~648p"),
    P50(50, 0.50f, "DOWNSCALE_50", "50%", "540p"),
    P45(45, 0.45f, "DOWNSCALE_45", "45%", "~480p"),
    P35(35, 0.35f, "DOWNSCALE_35", "35%", "~360p"),
    P30(30, 0.30f, "DOWNSCALE_30", "30%", "Ekstrem");

    fun scaledResolution(baseWidth: Int, baseHeight: Int): Pair<Int, Int> {
        if (this == ORIGINAL) return baseWidth to baseHeight
        val w = (baseWidth * ratio).roundToInt()
        val h = (baseHeight * ratio).roundToInt()
        return w to h
    }

    fun gpuPixelSavingsPercent(): Int {
        if (this == ORIGINAL) return 0
        return ((1.0f - ratio * ratio) * 100f).roundToInt().coerceIn(0, 99)
    }

    fun ratioArg(): String = if (this == ORIGINAL) "disable" else "%.2f".format(java.util.Locale.US, ratio).trimEnd('0').trimEnd('.')
}

@Serializable
enum class FpsTarget(val fps: Int, val label: String, val hint: String) {
    DEFAULT(0, "Default", "Bawaan game"),
    FPS_30(30, "30 FPS", "Paling hemat"),
    FPS_45(45, "45 FPS", "Hemat daya"),
    FPS_60(60, "60 FPS", "Adem & stabil"),
    FPS_90(90, "90 FPS", "Mulus & sejuk"),
    FPS_120(120, "120 FPS", "Maksimal")
}

@Serializable
enum class LaunchPerfMode(val label: String, val description: String) {
    NONE("Tidak ubah Hz", "Hanya pakai profil per-app"),
    COOL_MATCH_HZ("Adem · Match Hz", "Kunci Hz layar sesuai FPS target (Balanced)"),
    WILD_BOOST("Booster Maks", "Lock Hz + Performa penuh (lebih hangat)")
}

@Serializable
data class AppProfile(
    val packageName: String,
    val appLabel: String,
    val smartMode: SmartProfileMode = SmartProfileMode.AUTO,
    val downscale: DownscalePreset = DownscalePreset.ORIGINAL,
    val fpsTarget: FpsTarget = FpsTarget.DEFAULT,
    val launchPerfMode: LaunchPerfMode = LaunchPerfMode.NONE,
    val cleanBackgroundOnLaunch: Boolean = false,
    val enableDndOnLaunch: Boolean = false,
    val unlockAllFpsOptions: Boolean = false,
    val lastAppliedAtMs: Long? = null,
    val lastCompiledAtMs: Long? = null
) {
    val hasActiveOverride: Boolean
        get() = lastAppliedAtMs != null && (
            smartMode != SmartProfileMode.NORMAL &&
                (smartMode != SmartProfileMode.CUSTOM || downscale != DownscalePreset.ORIGINAL || fpsTarget != FpsTarget.DEFAULT)
            )
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isGame: Boolean
)

data class DeviceTelemetry(
    val batteryTempC: Float = 0f,
    val batteryLevel: Int = 0,
    val isCharging: Boolean = false,
    val batteryVoltageMv: Int = 0,
    val batteryCurrentMa: Int = 0,
    val batteryPowerWatts: Float = 0f,
    val availRamGb: Float = 0f,
    val totalRamGb: Float = 0f,
    val displayWidth: Int = 1080,
    val displayHeight: Int = 2400,
    val refreshRateHz: Int = 60,
    val thermalHeadroom: Float? = null,
    val pingMs: Int? = null,
    val jitterMs: Int? = null
)

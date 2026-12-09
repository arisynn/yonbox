package id.yonbox.app.domain

import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.SmartProfileMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartModeEngineTest {

    private val flagshipCaps = DeviceCapabilities.detect(
        sdkInt = 36,
        release = "16",
        manufacturer = "Xiaomi",
        brand = "POCO",
        model = "24117RK2CG",
        refreshRates = listOf(60, 90, 120),
        totalRamGb = 12f,
        cpuCores = 8,
        socModel = "SM8650"
    )

    private val entryCaps = DeviceCapabilities.detect(
        sdkInt = 33,
        release = "13",
        manufacturer = "Samsung",
        brand = "samsung",
        model = "SM-A045F",
        refreshRates = listOf(60),
        totalRamGb = 3.5f,
        cpuCores = 8,
        socModel = "MT6765"
    )

    @Test
    fun classifiesHardwareTiersAccurately() {
        assertEquals(HardwareTier.FLAGSHIP, flagshipCaps.hardwareTier)
        assertEquals(HardwareTier.ENTRY, entryCaps.hardwareTier)
        assertEquals(
            HardwareTier.MID,
            SmartModeEngine.classifyHardwareTier(totalRamGb = 8f, cpuCores = 8, maxRefreshRateHz = 90, socModel = "SM7550")
        )
    }

    @Test
    fun autoModeAdaptsToThermalAndDeviceTier() {
        val profile = AppProfile(packageName = "com.mobile.legends", appLabel = "ML", smartMode = SmartProfileMode.AUTO)

        // Cool flagship -> sharp 80% & 120 FPS
        val coolFlagship = SmartModeEngine.resolve(
            profile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 36.5f, batteryLevel = 75, displayWidth = 1080, displayHeight = 2400)
        )
        assertEquals(DownscalePreset.P80, coolFlagship.downscale)
        assertEquals(FpsTarget.FPS_120, coolFlagship.fpsTarget)

        // Warm flagship -> steps down smoothly to 65% & 90 FPS
        val warmFlagship = SmartModeEngine.resolve(
            profile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 41.0f, batteryLevel = 55, displayWidth = 1080, displayHeight = 2400)
        )
        assertEquals(DownscalePreset.P65, warmFlagship.downscale)
        assertEquals(FpsTarget.FPS_90, warmFlagship.fpsTarget)

        // Hot flagship -> protects battery with 50% & 60 FPS + cleaner
        val hotFlagship = SmartModeEngine.resolve(
            profile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 43.2f, batteryLevel = 40, displayWidth = 1080, displayHeight = 2400)
        )
        assertEquals(DownscalePreset.P50, hotFlagship.downscale)
        assertEquals(FpsTarget.FPS_60, hotFlagship.fpsTarget)
        assertTrue(hotFlagship.cleanBackground)

        // Entry phone -> automatically scales down for smooth 60 FPS + background cleanup
        val entryResolved = SmartModeEngine.resolve(
            profile,
            entryCaps,
            DeviceTelemetry(batteryTempC = 37.0f, batteryLevel = 60, displayWidth = 720, displayHeight = 1600)
        )
        assertEquals(DownscalePreset.P60, entryResolved.downscale)
        assertEquals(FpsTarget.FPS_60, entryResolved.fpsTarget)
        assertTrue(entryResolved.cleanBackground)
    }

    @Test
    fun normalModeResetsAllOverrides() {
        val profile = AppProfile(
            packageName = "com.mobile.legends",
            appLabel = "ML",
            smartMode = SmartProfileMode.NORMAL,
            downscale = DownscalePreset.P45,
            fpsTarget = FpsTarget.FPS_120
        )
        val resolved = SmartModeEngine.resolve(profile, flagshipCaps, DeviceTelemetry(batteryTempC = 38f, batteryLevel = 80))
        assertEquals(DownscalePreset.ORIGINAL, resolved.downscale)
        assertEquals(FpsTarget.DEFAULT, resolved.fpsTarget)
        assertFalse(resolved.cleanBackground)
        assertFalse(resolved.enableDnd)
    }

    @Test
    fun competitiveModeEnablesDndAndCleaner() {
        val profile = AppProfile(packageName = "com.mobile.legends", appLabel = "ML", smartMode = SmartProfileMode.COMPETITIVE)
        val resolved = SmartModeEngine.resolve(profile, flagshipCaps, DeviceTelemetry(batteryTempC = 38f, batteryLevel = 80))
        assertEquals(DownscalePreset.P65, resolved.downscale)
        assertEquals(FpsTarget.FPS_120, resolved.fpsTarget)
        assertTrue(resolved.cleanBackground)
        assertTrue(resolved.enableDnd)
    }
}

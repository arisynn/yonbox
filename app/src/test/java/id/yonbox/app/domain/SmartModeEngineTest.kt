package id.yonbox.app.domain

import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DeviceTelemetry
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.SmartProfileMode
import org.junit.Assert.assertEquals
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
    fun detectsPerGameFpsCapAccurately() {
        val ml = GameFpsCatalog.detectMaxFps("com.mobile.legends", 120)
        assertEquals(120, ml.maxSupportedFps)
        assertTrue(ml.isVerified)

        val efootball = GameFpsCatalog.detectMaxFps("jp.konami.pesam", 120)
        assertEquals(60, efootball.maxSupportedFps)
        assertTrue(efootball.isVerified)

        val genshin = GameFpsCatalog.detectMaxFps("com.mihoyo.genshinimpact", 120)
        assertEquals(60, genshin.maxSupportedFps)

        val parsed = GameFpsCatalog.parseGameManagerFpsHints(
            "[Name:jp.konami.pesam Modes: {4=[Game Mode:4,Scaling:-1.0,Use Angle:false,Fps:60,Loading Boost Duration:-1]}]"
        )
        assertEquals(60, parsed["jp.konami.pesam"])
    }

    @Test
    fun autoModeNeverExceedsGameFpsCap() {
        val efootballProfile = AppProfile(
            packageName = "jp.konami.pesam",
            appLabel = "eFootball",
            smartMode = SmartProfileMode.AUTO
        )
        val resolved = SmartModeEngine.resolve(
            efootballProfile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 36.0f, batteryLevel = 80, displayWidth = 1080, displayHeight = 2400)
        )
        // Even on a cool 120Hz flagship, eFootball is capped at 60 FPS!
        assertEquals(FpsTarget.FPS_60, resolved.fpsTarget)
        assertEquals(60, resolved.maxSupportedFps)
    }

    @Test
    fun autoModeAdaptsToThermalAndDeviceTier() {
        val mlProfile = AppProfile(packageName = "com.mobile.legends", appLabel = "ML", smartMode = SmartProfileMode.AUTO)

        val coolFlagship = SmartModeEngine.resolve(
            mlProfile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 36.5f, batteryLevel = 75, displayWidth = 1080, displayHeight = 2400)
        )
        assertEquals(DownscalePreset.P80, coolFlagship.downscale)
        assertEquals(FpsTarget.FPS_120, coolFlagship.fpsTarget)

        val warmFlagship = SmartModeEngine.resolve(
            mlProfile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 41.0f, batteryLevel = 55, displayWidth = 1080, displayHeight = 2400)
        )
        assertEquals(DownscalePreset.P65, warmFlagship.downscale)
        assertEquals(FpsTarget.FPS_90, warmFlagship.fpsTarget)

        val hotFlagship = SmartModeEngine.resolve(
            mlProfile,
            flagshipCaps,
            DeviceTelemetry(batteryTempC = 43.2f, batteryLevel = 40, displayWidth = 1080, displayHeight = 2400)
        )
        assertEquals(DownscalePreset.P50, hotFlagship.downscale)
        assertEquals(FpsTarget.FPS_60, hotFlagship.fpsTarget)

        val hotEntry = SmartModeEngine.resolve(
            mlProfile,
            entryCaps,
            DeviceTelemetry(batteryTempC = 43.0f, batteryLevel = 30, displayWidth = 720, displayHeight = 1600)
        )
        assertEquals(FpsTarget.FPS_30, hotEntry.fpsTarget)
    }

    @Test
    fun customModeSupports30FpsAndClampsUnsupportedFpsUnlessUnlocked() {
        val locked = AppProfile(
            packageName = "jp.konami.pesam",
            appLabel = "eFootball",
            smartMode = SmartProfileMode.CUSTOM,
            fpsTarget = FpsTarget.FPS_120,
            unlockAllFpsOptions = false
        )
        val resLocked = SmartModeEngine.resolve(locked, flagshipCaps, DeviceTelemetry())
        assertEquals(FpsTarget.FPS_60, resLocked.fpsTarget)

        val fps30 = locked.copy(fpsTarget = FpsTarget.FPS_30)
        val res30 = SmartModeEngine.resolve(fps30, flagshipCaps, DeviceTelemetry())
        assertEquals(FpsTarget.FPS_30, res30.fpsTarget)

        val unlocked = locked.copy(unlockAllFpsOptions = true)
        val resUnlocked = SmartModeEngine.resolve(unlocked, flagshipCaps, DeviceTelemetry())
        assertEquals(FpsTarget.FPS_120, resUnlocked.fpsTarget)
    }
}

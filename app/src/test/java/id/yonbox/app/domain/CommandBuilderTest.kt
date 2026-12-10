package id.yonbox.app.domain

import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.OemVendor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandBuilderTest {

    private val xiaomiAndroid16 = DeviceCapabilities.detect(
        sdkInt = 36,
        release = "16",
        manufacturer = "Xiaomi",
        brand = "POCO",
        model = "24117RK2CG",
        refreshRates = listOf(60, 90, 120)
    )

    private val legacyAndroid9 = DeviceCapabilities.detect(
        sdkInt = 28,
        release = "9",
        manufacturer = "Samsung",
        brand = "samsung",
        model = "SM-G960F",
        refreshRates = listOf(60)
    )

    @Test
    fun packageSanitizationRejectsInjection() {
        assertTrue(CommandBuilder.isValidPackageName("com.mobile.legends"))
        assertTrue(CommandBuilder.isValidPackageName("id.yonbox.app"))
        assertFalse(CommandBuilder.isValidPackageName("com.mobile.legends; rm -rf /"))
        assertFalse(CommandBuilder.isValidPackageName("com.bad\$(whoami)"))
        assertFalse(CommandBuilder.isValidPackageName("bad package"))
        assertFalse(CommandBuilder.isValidPackageName("singleword"))
    }

    @Test
    fun applyPerAppProfileGeneratesExactCompatAndGameCommands() {
        val profile = AppProfile(
            packageName = "com.mobile.legends",
            appLabel = "Mobile Legends",
            downscale = DownscalePreset.P65,
            fpsTarget = FpsTarget.FPS_90
        )
        val cmd = CommandBuilder.buildApplyPerAppProfile(profile, xiaomiAndroid16)
        assertTrue(cmd.contains("am compat reset-all com.mobile.legends"))
        assertTrue(cmd.contains("am compat enable DOWNSCALED com.mobile.legends"))
        assertTrue(cmd.contains("am compat enable DOWNSCALE_65 com.mobile.legends"))
        assertTrue(cmd.contains("cmd game set --downscale 0.65 --fps 90 com.mobile.legends"))
        assertTrue(cmd.contains("cmd game mode custom com.mobile.legends"))
    }

    @Test
    fun applyPerAppProfileGracefullyHandlesLegacyAndroid() {
        val profile = AppProfile(
            packageName = "com.mobile.legends",
            appLabel = "Mobile Legends",
            downscale = DownscalePreset.P50,
            fpsTarget = FpsTarget.FPS_60
        )
        val cmd = CommandBuilder.buildApplyPerAppProfile(profile, legacyAndroid9)
        assertFalse(cmd.contains("am compat"))
        assertFalse(cmd.contains("cmd game"))
        assertTrue(cmd.contains("UNSUPPORTED_ANDROID_VERSION"))
    }

    @Test
    fun resetPerAppProfileDisablesCompatAndGameOverride() {
        val cmd = CommandBuilder.buildResetPerAppProfile("com.mobile.legends", xiaomiAndroid16)
        assertTrue(cmd.contains("am compat reset-all com.mobile.legends"))
        assertTrue(cmd.contains("cmd game set --downscale disable --fps 0 com.mobile.legends"))
    }

    @Test
    fun coolLockMatches90HzOnXiaomiAnd60HzOnLegacySamsung() {
        val xiaomi90 = CommandBuilder.buildSessionCoolLockHz(90, xiaomiAndroid16)
        assertTrue(xiaomi90.contains("min_refresh_rate 90"))
        assertTrue(xiaomi90.contains("peak_refresh_rate 90"))
        assertTrue(xiaomi90.contains("is_smart_fps 0"))
        assertTrue(xiaomi90.contains("game_toolbox_wild_mode 0"))
        assertTrue(xiaomi90.contains("set-fixed-performance-mode-enabled false"))

        val samsung60 = CommandBuilder.buildSessionCoolLockHz(120, legacyAndroid9)
        assertEquals(OemVendor.SAMSUNG, legacyAndroid9.oem)
        assertTrue(samsung60.contains("min_refresh_rate 60"))
        assertFalse(samsung60.contains("is_smart_fps"))
        assertFalse(samsung60.contains("thermalservice"))
    }

    @Test
    fun cleanBackgroundProtectsTargetAndWhitelist() {
        val cmd = CommandBuilder.buildCleanBackgroundCommand(
            targetPackage = "com.mobile.legends",
            whitelist = setOf("com.spotify.music", "com.termux")
        )
        assertTrue(cmd.contains("id.yonbox.app"))
        assertTrue(cmd.contains("moe.shizuku.privileged.api"))
        assertTrue(cmd.contains("com.mobile.legends"))
        assertTrue(cmd.contains("com.spotify.music"))
        assertTrue(cmd.contains("com.termux"))
        assertTrue(cmd.contains("am force-stop"))
    }

    @Test
    fun downscaleResolutionAndGpuSavingsMath() {
        val (w65, h65) = DownscalePreset.P65.scaledResolution(1080, 2400)
        assertEquals(702, w65)
        assertEquals(1560, h65)
        assertEquals(58, DownscalePreset.P65.gpuPixelSavingsPercent())

        val (w35, h35) = DownscalePreset.P35.scaledResolution(1080, 2400)
        assertEquals(378, w35)
        assertEquals(840, h35)
        assertEquals(88, DownscalePreset.P35.gpuPixelSavingsPercent())
    }

    @Test
    fun autoDetectKnownGameExcludesPlayGamesLauncher() {
        assertTrue(id.yonbox.app.data.ProfileRepository.isKnownGamePackage("com.mobile.legends"))
        assertTrue(id.yonbox.app.data.ProfileRepository.isKnownGamePackage("com.game.silksong"))
        assertTrue(id.yonbox.app.data.ProfileRepository.isKnownGamePackage("jp.konami.pesam"))
        assertFalse(id.yonbox.app.data.ProfileRepository.isKnownGamePackage("com.google.android.play.games"))
    }

    @Test
    fun systemUtilityCommandsAndRestoreAreValid() {
        assertEquals("settings put system screen_brightness_mode 0", CommandBuilder.buildLockBrightnessCommand(true))
        assertEquals("settings put system screen_brightness_mode 1", CommandBuilder.buildLockBrightnessCommand(false))
        val fast = CommandBuilder.buildFastAnimationsCommand(true)
        assertTrue(fast.contains("window_animation_scale 0.5"))
        assertTrue(fast.contains("animator_duration_scale 0.5"))
        val restore = CommandBuilder.buildRestoreSessionNormal(xiaomiAndroid16)
        assertTrue(restore.contains("window_animation_scale 1.0"))
        assertTrue(restore.contains("cmd notification set_dnd off"))
    }

    @Test
    fun detectActiveSessionLabelFromOsIdentifiesLocked60HzAndNormalAdaptiveState() {
        val cool60 = """
            MIN_HZ=60
            PEAK_HZ=60
            USER_HZ=60
            MIUI_HZ=60
            SMART_FPS=0
            PERF_OPEN=0
            WILD_MODE=0
        """.trimIndent()
        assertEquals("Adem 60Hz", CommandBuilder.detectActiveSessionLabelFromOs(cool60, xiaomiAndroid16))

        val boost90 = """
            MIN_HZ=90
            PEAK_HZ=90
            USER_HZ=90
            MIUI_HZ=90
            SMART_FPS=0
            PERF_OPEN=1
            WILD_MODE=1
        """.trimIndent()
        assertEquals("Booster 90Hz", CommandBuilder.detectActiveSessionLabelFromOs(boost90, xiaomiAndroid16))

        val stale60 = """
            MIN_HZ=null
            PEAK_HZ=60
            USER_HZ=60
            MIUI_HZ=60
            SMART_FPS=0
            PERF_OPEN=0
            WILD_MODE=0
        """.trimIndent()
        assertEquals("Terkunci 60Hz", CommandBuilder.detectActiveSessionLabelFromOs(stale60, xiaomiAndroid16))

        val normal120 = """
            MIN_HZ=null
            PEAK_HZ=120
            USER_HZ=120
            MIUI_HZ=120
            SMART_FPS=1
            PERF_OPEN=0
            WILD_MODE=0
        """.trimIndent()
        assertEquals(null, CommandBuilder.detectActiveSessionLabelFromOs(normal120, xiaomiAndroid16))
    }
}

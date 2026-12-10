package id.yonbox.app.domain

import id.yonbox.app.data.DeviceCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UltraBatteryEngineTest {

    private val xiaomiCaps = DeviceCapabilities.detect(
        sdkInt = 36,
        release = "16",
        manufacturer = "Xiaomi",
        brand = "POCO",
        model = "24117RK2CG",
        refreshRates = listOf(60, 90, 120)
    )

    @Test
    fun filterFreezeTargetsRespectsOnlyCoreSafetyAndManualUserSelection() {
        val installed = listOf(
            "id.yonbox.app",
            "moe.shizuku.privileged.api",
            "com.whatsapp",
            "com.spotify.music",
            "com.instagram.android",
            "com.facebook.katana",
            "com.shopee.id",
            "com.custom.keep"
        )
        // User manually selects only WhatsApp and com.custom.keep
        val targets = UltraBatteryEngine.filterFreezeTargets(
            installed,
            setOf("com.whatsapp", "com.custom.keep")
        )
        // Core safety + manual picks stay active
        assertFalse(targets.contains("id.yonbox.app"))
        assertFalse(targets.contains("moe.shizuku.privileged.api"))
        assertFalse(targets.contains("com.whatsapp"))
        assertFalse(targets.contains("com.custom.keep"))
        // Everything else (even Spotify/Instagram if not chosen!) is frozen
        assertTrue(targets.contains("com.spotify.music"))
        assertTrue(targets.contains("com.instagram.android"))
        assertTrue(targets.contains("com.facebook.katana"))
        assertTrue(targets.contains("com.shopee.id"))
    }

    @Test
    fun freezeAndRefreezeCommandsInvokeSuspendAppHelperWithPmFallback() {
        val freezeCmd = UltraBatteryEngine.buildFreezePackagesCommand(
            targets = listOf("com.shopee.id", "com.facebook.katana"),
            hostPackageId = "id.yonbox.app.beta"
        )
        assertTrue(freezeCmd.contains("pm path id.yonbox.app.beta"))
        assertTrue(freezeCmd.contains("id.yonbox.app.shell.SuspendAppHelper suspend com.shopee.id com.facebook.katana"))
        assertTrue(freezeCmd.contains("pm suspend --user 0 com.shopee.id com.facebook.katana"))
        assertTrue(freezeCmd.contains("RUN_ANY_IN_BACKGROUND ignore"))

        val refreezeCmd = UltraBatteryEngine.buildRefreezeSinglePackageCommand(
            packageName = "com.shopee.id",
            hostPackageId = "id.yonbox.app.beta"
        )
        assertTrue(refreezeCmd.contains("pm path id.yonbox.app.beta"))
        assertTrue(refreezeCmd.contains("SuspendAppHelper suspend com.shopee.id"))
        assertTrue(refreezeCmd.contains("pm suspend --user 0 com.shopee.id"))
        assertTrue(refreezeCmd.contains("REFROZEN:com.shopee.id"))
    }

    @Test
    fun backupParserExtractsSettingsCleanly() {
        val raw = """
            PREV_NIGHT_MODE=yes
            PREV_PEAK_HZ=120
            PREV_LOW_POWER=0
            PREV_BT_ON=1
            PREV_BS_CONST=null
        """.trimIndent()
        val parsed = UltraBatteryEngine.parseBackupOutput(raw)
        assertEquals("yes", parsed["PREV_NIGHT_MODE"])
        assertEquals("120", parsed["PREV_PEAK_HZ"])
        assertEquals("1", parsed["PREV_BT_ON"])
        assertEquals("null", parsed["PREV_BS_CONST"])
    }

    @Test
    fun activateAndRestoreCommandsRespectBluetoothTempUnlockedAndNeverChangeWmSize() {
        val opts = UltraBatteryOptions(
            layerDisplayHaptic = true,
            layerSaverAndDoze = true,
            layerRadioScanOff = true,
            keepBluetoothOn = true,
            layerFreezeApps = true
        )
        val activateCmd = UltraBatteryEngine.buildActivateLayersCommand(opts, xiaomiCaps)
        assertFalse(activateCmd.contains("wm size"))
        assertFalse(activateCmd.contains("svc bluetooth disable"))
        assertTrue(activateCmd.contains("peak_refresh_rate 60"))
        assertTrue(activateCmd.contains("device_idle_constants"))
        assertTrue(activateCmd.contains("cmd power set-mode 1"))

        val snapshot = UltraBatterySnapshot(
            active = true,
            options = opts,
            settingsBackup = mapOf("PREV_PEAK_HZ" to "120", "PREV_LOW_POWER" to "0", "PREV_BT_ON" to "1"),
            frozenPackages = listOf("com.facebook.katana"),
            keptPackages = listOf("com.whatsapp"),
            tempUnlockedUntilMs = mapOf("com.instagram.android" to 999_999L)
        )
        val restoreCmd = UltraBatteryEngine.buildRestoreAllCommand(snapshot, xiaomiCaps)
        assertTrue(restoreCmd.contains("pm unsuspend --user 0 com.facebook.katana com.instagram.android"))
        assertTrue(restoreCmd.contains("settings put system peak_refresh_rate '120'"))
        assertTrue(restoreCmd.contains("svc bluetooth enable"))
    }

    @Test
    fun restoreNeverStaysStuckAt60HzWhenBackupHadNullOrDynamicIdle60() {
        // Case 1: stock HyperOS where peak/user/miui/smart_fps returned "null"
        val nullBackupSnap = UltraBatterySnapshot(
            active = true,
            settingsBackup = mapOf(
                "PREV_MIN_HZ" to "null",
                "PREV_PEAK_HZ" to "null",
                "PREV_USER_HZ" to "null",
                "PREV_MIUI_HZ" to "null",
                "PREV_SMART_FPS" to "null",
                "PREV_POWER_SAVE_OPEN" to "null"
            )
        )
        val restoreNull = UltraBatteryEngine.buildRestoreAllCommand(nullBackupSnap, xiaomiCaps)
        assertTrue(restoreNull.contains("settings delete system min_refresh_rate"))
        assertTrue(restoreNull.contains("settings put system peak_refresh_rate '120'"))
        assertTrue(restoreNull.contains("settings put system is_smart_fps '1'"))
        assertTrue(restoreNull.contains("settings put secure user_refresh_rate '120'"))
        assertTrue(restoreNull.contains("settings put secure miui_refresh_rate '120'"))
        assertTrue(restoreNull.contains("settings put system POWER_SAVE_MODE_OPEN '0'"))

        // Case 2: HyperOS dynamic 120Hz (is_smart_fps=1) idled miui_refresh_rate down to 60 at backup time
        val dynamicIdleSnap = UltraBatterySnapshot(
            active = true,
            settingsBackup = mapOf(
                "PREV_PEAK_HZ" to "120",
                "PREV_USER_HZ" to "120",
                "PREV_MIUI_HZ" to "60",
                "PREV_SMART_FPS" to "1"
            )
        )
        val restoreDynamic = UltraBatteryEngine.buildRestoreAllCommand(dynamicIdleSnap, xiaomiCaps)
        assertTrue(restoreDynamic.contains("settings put system is_smart_fps '1'"))
        assertTrue(restoreDynamic.contains("settings put secure user_refresh_rate '120'"))
        assertTrue(restoreDynamic.contains("settings put secure miui_refresh_rate '120'"))
        assertFalse(restoreDynamic.contains("settings put secure miui_refresh_rate '60'"))
    }
}

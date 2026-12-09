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
    fun filterFreezeTargetsProtectsEssentialsAndUserWhitelist() {
        val installed = listOf(
            "com.whatsapp",
            "id.yonbox.app",
            "moe.shizuku.privileged.api",
            "com.spotify.music",
            "com.instagram.android",
            "com.facebook.katana",
            "com.shopee.id",
            "com.custom.keep"
        )
        val targets = UltraBatteryEngine.filterFreezeTargets(installed, setOf("com.custom.keep"))
        assertFalse(targets.contains("com.whatsapp"))
        assertFalse(targets.contains("id.yonbox.app"))
        assertFalse(targets.contains("com.spotify.music"))
        assertFalse(targets.contains("com.instagram.android"))
        assertFalse(targets.contains("com.custom.keep"))
        assertTrue(targets.contains("com.facebook.katana"))
        assertTrue(targets.contains("com.shopee.id"))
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
    fun activateAndRestoreCommandsRespectBluetoothAndNeverChangeWmSize() {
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
            restrictedSocialPackages = listOf("com.instagram.android")
        )
        val restoreCmd = UltraBatteryEngine.buildRestoreAllCommand(snapshot, xiaomiCaps)
        assertTrue(restoreCmd.contains("pm unsuspend --user 0 com.facebook.katana"))
        assertTrue(restoreCmd.contains("settings put system peak_refresh_rate '120'"))
        assertTrue(restoreCmd.contains("svc bluetooth enable"))
    }
}

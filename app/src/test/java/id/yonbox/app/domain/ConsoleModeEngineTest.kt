package id.yonbox.app.domain

import id.yonbox.app.data.DeviceCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleModeEngineTest {

    private val xiaomi120Caps = DeviceCapabilities.detect(
        sdkInt = 35,
        release = "15",
        manufacturer = "Xiaomi",
        brand = "POCO",
        model = "F7 Pro",
        refreshRates = listOf(60, 90, 120),
        totalRamGb = 12f,
        cpuCores = 8,
        socModel = "SM8650"
    )

    @Test
    fun `isValidComponentName validates safe home component format and rejects shell injection`() {
        assertTrue(ConsoleModeEngine.isValidComponentName("com.mi.android.globallauncher/com.miui.home.launcher.Launcher"))
        assertTrue(ConsoleModeEngine.isValidComponentName("id.yonbox.app.beta/id.yonbox.app.ConsoleHomeAlias"))
        assertFalse(ConsoleModeEngine.isValidComponentName("com.foo; rm -rf /"))
        assertFalse(ConsoleModeEngine.isValidComponentName("invalid"))
        assertFalse(ConsoleModeEngine.isValidComponentName("com.foo/bar && echo pwn"))
    }

    @Test
    fun `parseBackupOutput reads original home role component restrict_bg and settings`() {
        val raw = """
            ORIG_HOME_ROLE=com.mi.android.globallauncher
            ORIG_HOME_CMP=com.mi.android.globallauncher/com.miui.home.launcher.Launcher
            ORIG_RESTRICT_BG=false
            PREV_PEAK_HZ=120.0
            PREV_WIFI_SCAN=1
            PREV_ANIM_WIN=1.0
        """.trimIndent()

        val parsed = ConsoleModeEngine.parseBackupOutput(raw, "id.yonbox.app.beta")
        assertEquals("com.mi.android.globallauncher", parsed.originalHomePackage)
        assertEquals("com.mi.android.globallauncher/com.miui.home.launcher.Launcher", parsed.originalHomeComponent)
        assertFalse(parsed.originalRestrictBg)
        assertEquals("120.0", parsed.settingsBackup["PREV_PEAK_HZ"])
        assertEquals("1", parsed.settingsBackup["PREV_WIFI_SCAN"])
        assertEquals("1.0", parsed.settingsBackup["PREV_ANIM_WIN"])
    }

    @Test
    fun `parseBackupOutput never records yonbox official or beta as original home fallback`() {
        val rawOfficial = """
            ORIG_HOME_ROLE=id.yonbox.app
            ORIG_HOME_CMP=id.yonbox.app/id.yonbox.app.ConsoleHomeAlias
            ORIG_RESTRICT_BG=true
        """.trimIndent()
        val parsedOfficial = ConsoleModeEngine.parseBackupOutput(rawOfficial, "id.yonbox.app")
        assertEquals("", parsedOfficial.originalHomePackage)
        assertEquals("", parsedOfficial.originalHomeComponent)
        assertTrue(parsedOfficial.originalRestrictBg)

        val rawBeta = """
            ORIG_HOME_ROLE=id.yonbox.app.beta
            ORIG_HOME_CMP=id.yonbox.app.beta/id.yonbox.app.ConsoleHomeAlias
            ORIG_RESTRICT_BG=false
        """.trimIndent()
        val parsedBeta = ConsoleModeEngine.parseBackupOutput(rawBeta, "id.yonbox.app.beta")
        assertEquals("", parsedBeta.originalHomePackage)
        assertEquals("", parsedBeta.originalHomeComponent)
    }

    @Test
    fun `filterRestrictedTargets protects both official beta safety packages games and user kept apps`() {
        val thirdParty = listOf(
            "com.mobile.legends",
            "com.whatsapp",
            "com.spotify.music",
            "id.yonbox.app",
            "id.yonbox.app.beta",
            "moe.shizuku.privileged.api",
            "com.google.android.inputmethod.latin",
            "com.instagram.android",
            "invalid pkg; echo x"
        )
        val allowed = setOf("com.mobile.legends", "com.spotify.music")

        val restricted = ConsoleModeEngine.filterRestrictedTargets(thirdParty, allowed)
        assertEquals(listOf("com.whatsapp", "com.instagram.android"), restricted)
    }

    @Test
    fun `buildEnterConsoleCommand targets beta package dynamically when invoked as beta flavor`() {
        val opts = ConsoleModeOptions(
            targetHz = 120,
            wildBoost = false,
            focusNetwork = true,
            focusDnd = true,
            keepBackgroundPackages = setOf("com.discord"),
            extraConsoleShelfPackages = emptySet()
        )
        val cmd = ConsoleModeEngine.buildEnterConsoleCommand(
            options = opts,
            caps = xiaomi120Caps,
            restrictedTargets = listOf("com.instagram.android"),
            allowedNetPackages = listOf("com.mobile.legends", "com.discord"),
            appPackageId = "id.yonbox.app.beta"
        )

        val expectedAlias = "id.yonbox.app.beta/id.yonbox.app.ConsoleHomeAlias"
        assertTrue(cmd.contains("cmd appops set --user 0 id.yonbox.app.beta GET_USAGE_STATS allow"))
        assertTrue(cmd.contains("cmd appops set --user 0 id.yonbox.app.beta SYSTEM_ALERT_WINDOW allow"))
        assertTrue(cmd.contains("pm enable --user 0 $expectedAlias"))
        assertTrue(cmd.contains("cmd role add-role-holder --user 0 android.app.role.HOME id.yonbox.app.beta"))
        assertTrue(cmd.contains("cmd package set-home-activity --user 0 $expectedAlias"))
        assertTrue(cmd.contains("cmd netpolicy set restrict-background true"))
        assertTrue(cmd.contains("cmd wifi set-scan-always-available disabled"))
        assertTrue(cmd.contains("com.instagram.android"))
        assertTrue(cmd.contains("CONSOLE_ENTER_OK"))
    }

    @Test
    fun `buildExitConsoleCommand restores original home BEFORE disabling Beta ConsoleHomeAlias`() {
        val snapshot = ConsoleModeSnapshot(
            active = true,
            originalHomePackage = "com.mi.android.globallauncher",
            originalHomeComponent = "com.mi.android.globallauncher/com.miui.home.launcher.Launcher",
            originalRestrictBg = false,
            options = ConsoleModeOptions(targetHz = 120, focusNetwork = true, focusDnd = true),
            settingsBackup = mapOf("PREV_WIFI_SCAN" to "1", "PREV_PEAK_HZ" to "120.0"),
            restrictedPackages = listOf("com.instagram.android"),
            allowedNetPackages = listOf("com.mobile.legends")
        )

        val expectedAlias = "id.yonbox.app.beta/id.yonbox.app.ConsoleHomeAlias"
        val exitCmd = ConsoleModeEngine.buildExitConsoleCommand(
            snapshot = snapshot,
            caps = xiaomi120Caps,
            appPackageId = "id.yonbox.app.beta"
        )
        val restoreRoleIdx = exitCmd.indexOf("cmd role add-role-holder --user 0 android.app.role.HOME com.mi.android.globallauncher")
        val removeBetaIdx = exitCmd.indexOf("cmd role remove-role-holder --user 0 android.app.role.HOME id.yonbox.app.beta")
        val setOrigHomeIdx = exitCmd.indexOf("cmd package set-home-activity --user 0 com.mi.android.globallauncher/com.miui.home.launcher.Launcher")
        val disableAliasIdx = exitCmd.indexOf("pm disable --user 0 $expectedAlias")

        assertTrue(restoreRoleIdx >= 0)
        assertTrue(removeBetaIdx > restoreRoleIdx)
        assertTrue(setOrigHomeIdx > removeBetaIdx)
        assertTrue(disableAliasIdx > setOrigHomeIdx)
        assertTrue(exitCmd.contains("cmd netpolicy set restrict-background false"))
        assertTrue(exitCmd.contains("cmd wifi set-scan-always-available enabled"))
        assertTrue(exitCmd.contains("settings put global wifi_scan_always_enabled '1'"))
        assertTrue(exitCmd.contains("CONSOLE_EXIT_OK"))
    }
}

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
            PREV_HEADS_UP=1
            PREV_DOCK_SWITCH=1
        """.trimIndent()

        val parsed = ConsoleModeEngine.parseBackupOutput(raw, "id.yonbox.app.beta")
        assertEquals("com.mi.android.globallauncher", parsed.originalHomePackage)
        assertEquals("com.mi.android.globallauncher/com.miui.home.launcher.Launcher", parsed.originalHomeComponent)
        assertFalse(parsed.originalRestrictBg)
        assertEquals("120.0", parsed.settingsBackup["PREV_PEAK_HZ"])
        assertEquals("1", parsed.settingsBackup["PREV_HEADS_UP"])
        assertEquals("1", parsed.settingsBackup["PREV_DOCK_SWITCH"])
    }

    @Test
    fun `parseBackupOutput never records yonbox official or beta as original home fallback`() {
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
    fun `filterRestrictedTargets freezes 3rd party and preinstalled bloat while protecting core OS games and exceptions`() {
        val allCandidates = listOf(
            "com.mobile.legends",
            "com.whatsapp",
            "com.android.chrome",
            "com.android.vending",
            "com.spotify.music",
            "com.android.settings",
            "com.android.systemui",
            "com.mi.android.globallauncher",
            "id.yonbox.app",
            "id.yonbox.app.beta",
            "moe.shizuku.privileged.api",
            "com.google.android.inputmethod.latin",
            "com.instagram.android",
            "invalid pkg; echo x"
        )
        val allowed = setOf("com.mobile.legends", "com.spotify.music")

        val isolated = ConsoleModeEngine.filterRestrictedTargets(allCandidates, allowed)
        assertEquals(
            listOf("com.whatsapp", "com.android.chrome", "com.android.vending", "com.instagram.android"),
            isolated
        )
    }

    @Test
    fun `buildEnterConsoleCommand freezes apps disables statusbar shade blocks notifications hides Xiaomi dock and enables freeform`() {
        val opts = ConsoleModeOptions(
            targetHz = 120,
            wildBoost = false,
            focusNetwork = true,
            focusDnd = true,
            totalSilenceDnd = false,
            freezeOtherApps = true,
            lockStatusBarShade = true,
            enableSidekickOverlay = true,
            keepBackgroundPackages = setOf("com.discord"),
            extraConsoleShelfPackages = emptySet()
        )
        val cmd = ConsoleModeEngine.buildEnterConsoleCommand(
            options = opts,
            caps = xiaomi120Caps,
            restrictedTargets = listOf("com.instagram.android", "com.android.chrome"),
            allowedNetPackages = listOf("com.mobile.legends", "com.discord"),
            appPackageId = "id.yonbox.app.beta"
        )

        val expectedAlias = "id.yonbox.app.beta/id.yonbox.app.ConsoleHomeAlias"
        assertTrue(cmd.contains("cmd appops set --user 0 id.yonbox.app.beta GET_USAGE_STATS allow"))
        assertTrue(cmd.contains("cmd appops set --user 0 id.yonbox.app.beta SYSTEM_ALERT_WINDOW allow"))
        assertTrue(cmd.contains("pm enable --user 0 $expectedAlias"))
        assertTrue(cmd.contains("cmd statusbar send-disable-flag statusbar-expansion quick-settings recents notification-peek search"))
        assertTrue(cmd.contains("cmd notification set_dnd alarms"))
        assertTrue(cmd.contains("settings put global heads_up_notifications_enabled 0"))
        assertTrue(cmd.contains("settings put secure notification_bubbles 0"))
        assertTrue(cmd.contains("settings put global enable_freeform_support 1"))
        assertTrue(cmd.contains("settings put global dock_switch_status 0"))
        assertTrue(cmd.contains("settings put global side_button 0"))
        assertFalse(cmd.contains("cmd appops set --user 0 com.miui.securitycenter SYSTEM_ALERT_WINDOW ignore"))
        assertTrue(cmd.contains("cmd appops set --user 0 com.miui.securityadd SYSTEM_ALERT_WINDOW ignore"))
        assertTrue(cmd.contains("cmd role set-bypassing-role-qualification true"))
        assertTrue(cmd.contains("SuspendAppHelper suspend_console com.instagram.android com.android.chrome"))
        assertTrue(cmd.contains("pm suspend --user 0 com.instagram.android com.android.chrome"))
        assertTrue(cmd.contains("CONSOLE_ENTER_OK"))
    }

    @Test
    fun `buildExitConsoleCommand restores statusbar home BEFORE disabling alias unsuspends frozen apps and restores settings`() {
        val snapshot = ConsoleModeSnapshot(
            active = true,
            originalHomePackage = "com.mi.android.globallauncher",
            originalHomeComponent = "com.mi.android.globallauncher/com.miui.home.launcher.Launcher",
            originalRestrictBg = false,
            options = ConsoleModeOptions(targetHz = 120, focusNetwork = true, focusDnd = true),
            settingsBackup = mapOf(
                "PREV_WIFI_SCAN" to "1",
                "PREV_HEADS_UP" to "1",
                "PREV_DOCK_SWITCH" to "1"
            ),
            restrictedPackages = listOf("com.instagram.android"),
            frozenPackages = listOf("com.instagram.android", "com.android.chrome"),
            allowedNetPackages = listOf("com.mobile.legends")
        )

        val expectedAlias = "id.yonbox.app.beta/id.yonbox.app.ConsoleHomeAlias"
        val exitCmd = ConsoleModeEngine.buildExitConsoleCommand(
            snapshot = snapshot,
            caps = xiaomi120Caps,
            appPackageId = "id.yonbox.app.beta"
        )
        val reenableBarIdx = exitCmd.indexOf("cmd statusbar send-disable-flag none")
        val restoreRoleIdx = exitCmd.indexOf("cmd role add-role-holder --user 0 android.app.role.HOME com.mi.android.globallauncher")
        val setOrigHomeIdx = exitCmd.indexOf("cmd package set-home-activity --user 0 com.mi.android.globallauncher/com.miui.home.launcher.Launcher")
        val disableAliasIdx = exitCmd.indexOf("pm disable --user 0 $expectedAlias")

        assertTrue(reenableBarIdx >= 0)
        assertTrue(restoreRoleIdx > reenableBarIdx)
        assertTrue(setOrigHomeIdx > restoreRoleIdx)
        assertTrue(disableAliasIdx > setOrigHomeIdx)
        assertTrue(exitCmd.contains("pm unsuspend --user 0 com.instagram.android com.android.chrome"))
        assertTrue(exitCmd.contains("cmd notification set_dnd off"))
        assertTrue(exitCmd.contains("settings put global heads_up_notifications_enabled '1'"))
        assertTrue(exitCmd.contains("settings put global dock_switch_status '1'"))
        val allowAppOpsIdx = exitCmd.indexOf("cmd appops set --user 0 com.miui.securitycenter SYSTEM_ALERT_WINDOW allow")
        val resetDockIdx = exitCmd.indexOf("settings put global dock_switch_status 0")
        val enableDockIdx = exitCmd.indexOf("settings put global dock_switch_status 1")
        assertTrue(allowAppOpsIdx >= 0)
        assertTrue(resetDockIdx > allowAppOpsIdx)
        assertTrue(enableDockIdx > resetDockIdx)
        assertTrue(exitCmd.contains("CONSOLE_EXIT_OK"))
    }

    @Test
    fun `sidekick floating window wifi bluetooth screenshot exception and thaw helpers produce valid commands`() {
        val floatCmd = ConsoleModeEngine.buildLaunchFloatingWindowCommand("com.discord", 1100, 75, 1620, 1003)
        assertTrue(floatCmd.contains("am start --windowingMode 5"))
        assertTrue(floatCmd.contains("am task resizeable"))
        assertTrue(floatCmd.contains("am task resize"))
        assertTrue(floatCmd.contains("1100 75 1620 1003"))

        val shotCmd = ConsoleModeEngine.buildCaptureScreenshotCommand("Yonbox_Console_test.png")
        assertTrue(shotCmd.contains("screencap -p"))
        assertTrue(shotCmd.contains("Yonbox_Console_test.png"))

        val runCmd = ConsoleModeEngine.buildIsPackageRunningCommand("com.supercell.clashofclans")
        assertTrue(runCmd.contains("pidof com.supercell.clashofclans"))

        val stopCmd = ConsoleModeEngine.buildForceStopGameCommand("com.supercell.clashofclans")
        assertTrue(stopCmd.contains("am force-stop --user 0 com.supercell.clashofclans"))

        val wifiCmd = ConsoleModeEngine.buildToggleWifiCommand(true)
        assertTrue(wifiCmd.contains("cmd wifi set-wifi-enabled enabled"))

        val btCmd = ConsoleModeEngine.buildToggleBluetoothCommand(false)
        assertTrue(btCmd.contains("cmd bluetooth_manager disable"))

        val allowCmd = ConsoleModeEngine.buildAllowSingleExceptionCommand("com.whatsapp")
        assertTrue(allowCmd.contains("pm unsuspend --user 0 com.whatsapp"))
        assertTrue(allowCmd.contains("RUN_ANY_IN_BACKGROUND default"))

        val thawCmd = ConsoleModeEngine.buildThawOnlyCommand(listOf("com.whatsapp", "com.android.chrome"))
        assertTrue(thawCmd.contains("cmd statusbar send-disable-flag none"))
        assertTrue(thawCmd.contains("pm unsuspend --user 0 com.whatsapp com.android.chrome"))
    }

    @Test
    fun `exitConsoleMode remains safe and recovers cleanly even with empty backup after crash or partial backup`() {
        val crashedSnapshot = ConsoleModeSnapshot(
            active = true,
            originalHomePackage = "",
            originalHomeComponent = "",
            originalRestrictBg = false,
            settingsBackup = emptyMap(),
            restrictedPackages = listOf("com.whatsapp"),
            frozenPackages = listOf("com.whatsapp", "com.android.chrome"),
            allowedNetPackages = emptyList(),
            pendingThawAfterReboot = true
        )
        val recoveryCmd = ConsoleModeEngine.buildExitConsoleCommand(
            snapshot = crashedSnapshot,
            caps = xiaomi120Caps,
            appPackageId = "id.yonbox.app"
        )
        assertTrue(recoveryCmd.contains("cmd statusbar send-disable-flag none"))
        assertTrue(recoveryCmd.contains("cmd role remove-role-holder --user 0 android.app.role.HOME id.yonbox.app"))
        assertTrue(recoveryCmd.contains("pm disable --user 0 id.yonbox.app/id.yonbox.app.ConsoleHomeAlias"))
        assertTrue(recoveryCmd.contains("pm unsuspend --user 0 com.whatsapp com.android.chrome"))
        assertTrue(recoveryCmd.contains("settings put global heads_up_notifications_enabled 1"))
        assertTrue(recoveryCmd.contains("cmd notification set_dnd off"))
        assertTrue(recoveryCmd.contains("CONSOLE_EXIT_OK"))
    }

    @Test
    fun `exitConsoleMode never traps Xiaomi at 60Hz from dynamic idle backup or leftover Yonbox session lock`() {
        // Case 1: HyperOS dynamic refresh rate idled miui_refresh_rate=60 when Console backup ran
        val dynamicIdleSnap = ConsoleModeSnapshot(
            active = true,
            settingsBackup = mapOf(
                "PREV_MIN_HZ" to "null",
                "PREV_PEAK_HZ" to "120",
                "PREV_USER_HZ" to "120",
                "PREV_MIUI_HZ" to "60",
                "PREV_SMART_FPS" to "1"
            )
        )
        val cmd1 = ConsoleModeEngine.buildExitConsoleCommand(dynamicIdleSnap, xiaomi120Caps, "id.yonbox.app")
        assertTrue(cmd1.contains("settings put secure miui_refresh_rate 120"))
        assertFalse(cmd1.contains("settings put secure miui_refresh_rate '60'"))
        assertFalse(cmd1.contains("settings put secure miui_refresh_rate 60"))

        // Case 2: User entered Console while Yonbox Session Mode had locked min_refresh_rate=60
        val leftoverSessionSnap = ConsoleModeSnapshot(
            active = true,
            settingsBackup = mapOf(
                "PREV_MIN_HZ" to "60",
                "PREV_PEAK_HZ" to "60",
                "PREV_USER_HZ" to "60",
                "PREV_MIUI_HZ" to "60",
                "PREV_SMART_FPS" to "0"
            )
        )
        val cmd2 = ConsoleModeEngine.buildExitConsoleCommand(leftoverSessionSnap, xiaomi120Caps, "id.yonbox.app")
        assertTrue(cmd2.contains("settings delete system min_refresh_rate"))
        assertTrue(cmd2.contains("settings put secure user_refresh_rate 120"))
        assertFalse(cmd2.contains("settings put secure user_refresh_rate 60"))
        assertFalse(cmd2.contains("settings put secure user_refresh_rate '60'"))

        // Case 3: User explicitly chose Custom 60Hz in HyperOS Display Settings (min_refresh_rate is null)
        val explicitUser60Snap = ConsoleModeSnapshot(
            active = true,
            settingsBackup = mapOf(
                "PREV_MIN_HZ" to "null",
                "PREV_PEAK_HZ" to "60",
                "PREV_USER_HZ" to "60",
                "PREV_MIUI_HZ" to "60",
                "PREV_SMART_FPS" to "0"
            )
        )
        val cmd3 = ConsoleModeEngine.buildExitConsoleCommand(explicitUser60Snap, xiaomi120Caps, "id.yonbox.app")
        assertTrue(cmd3.contains("settings put secure user_refresh_rate 60"))
        assertTrue(cmd3.contains("settings put system is_smart_fps 0"))
    }
}

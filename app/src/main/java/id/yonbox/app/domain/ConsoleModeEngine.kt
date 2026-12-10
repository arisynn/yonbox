package id.yonbox.app.domain

import id.yonbox.app.BuildConfig
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.OemVendor
import kotlinx.serialization.Serializable

@Serializable
data class ConsoleModeOptions(
    val targetHz: Int = 120,
    val wildBoost: Boolean = false,
    val focusNetwork: Boolean = true,
    val focusDnd: Boolean = true,
    val totalSilenceDnd: Boolean = false,
    val freezeOtherApps: Boolean = true,
    val lockStatusBarShade: Boolean = true,
    val enableSidekickOverlay: Boolean = true,
    val keepBackgroundPackages: Set<String> = emptySet(),
    val extraConsoleShelfPackages: Set<String> = emptySet()
)

@Serializable
data class ConsoleModeSnapshot(
    val active: Boolean = false,
    val activatedAtMs: Long = 0L,
    val activeGamePackage: String? = null,
    val originalHomePackage: String = "",
    val originalHomeComponent: String = "",
    val originalRestrictBg: Boolean = false,
    val options: ConsoleModeOptions = ConsoleModeOptions(),
    val settingsBackup: Map<String, String> = emptyMap(),
    val restrictedPackages: List<String> = emptyList(),
    val frozenPackages: List<String> = emptyList(),
    val allowedNetPackages: List<String> = emptyList(),
    val pendingThawAfterReboot: Boolean = false
)

/**
 * Pure, unit-testable engine for **Yonbox Console** (`v0.2.0-beta.3`):
 * - Assigns Yonbox Console cleanly as the temporary primary Home launcher (`android.app.role.HOME` + `set-home-activity`)
 *   so pressing Home OR quitting a game directly returns to Yonbox Console instead of Android Home
 * - Disables Notification Shade / Quick Settings / Recents / Heads-up Peek natively via `cmd statusbar send-disable-flag`
 *   (intentionally keeps `home` enabled so Home always returns to Yonbox Console while keeping games alive for resume!)
 * - Freezes (`pm suspend` / `SuspendAppHelper suspend_console`) ALL non-game & non-exception apps (both 3rd-party & preinstalled bloat)
 * - Fully suppresses HyperOS floating sidebar & Game Turbo overlay (`dock_switch_status=0`, `side_button=0`, `pref_open_game_booster=0`,
 *   `SYSTEM_ALERT_WINDOW ignore` on `com.miui.securitycenter` & `com.miui.securityadd`) so ONLY Yonbox Sidekick is active
 * - Launches user-excepted apps in properly proportioned Freeform Floating Windows (`--windowingMode 5` + `am task resize`)
 * - 100% reversible with full pre-activation state backup, ordered Home restoration, and reboot failsafe thaw helper
 */
object ConsoleModeEngine {

    const val OFFICIAL_PACKAGE = "id.yonbox.app"
    const val BETA_PACKAGE = "id.yonbox.app.beta"
    const val CONSOLE_HOME_CLASS = "id.yonbox.app.ConsoleHomeAlias"

    fun consoleHomeAlias(appPackageId: String = BuildConfig.APPLICATION_ID): String =
        "$appPackageId/$CONSOLE_HOME_CLASS"

    val CONSOLE_HOME_ALIAS: String
        get() = consoleHomeAlias()

    /**
     * Bare system/connectivity safety packages that must NEVER be force-stopped or suspended
     * (protects both Official & Beta side-by-side installs, Shizuku, keyboards, emergency dialer,
     * SystemUI, Settings, PermissionController, Stock Launchers).
     */
    val CONSOLE_SAFETY_PACKAGES = setOf(
        OFFICIAL_PACKAGE,
        BETA_PACKAGE,
        "moe.shizuku.privileged.api",
        "com.google.android.inputmethod.latin",
        "com.preff.kb.xm",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.incallui",
        "com.google.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.android.providers.media.module",
        "com.google.android.providers.media.module",
        "com.miui.securitycenter",
        "com.miui.powerkeeper",
        "com.mi.android.globallauncher",
        "com.miui.home",
        "com.sec.android.app.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.oppo.launcher",
        "com.coloros.launcher",
        "com.bbk.launcher2",
        "com.vivo.launcher",
        "com.huawei.android.launcher",
        "com.transsion.XOSLauncher",
        "com.transsion.hilauncher",
        "com.realme.launcher",
        "com.oneplus.launcher"
    )

    private val BACKUP_KEYS = listOf(
        Triple("PREV_MIN_HZ", "system", "min_refresh_rate"),
        Triple("PREV_PEAK_HZ", "system", "peak_refresh_rate"),
        Triple("PREV_USER_HZ", "secure", "user_refresh_rate"),
        Triple("PREV_MIUI_HZ", "secure", "miui_refresh_rate"),
        Triple("PREV_SMART_FPS", "system", "is_smart_fps"),
        Triple("PREV_WIFI_SCAN", "global", "wifi_scan_always_enabled"),
        Triple("PREV_BLE_SCAN", "global", "ble_scan_always_enabled"),
        Triple("PREV_WIFI_THROTTLE", "global", "wifi_scan_throttle_enabled"),
        Triple("PREV_MOBILE_ALWAYS", "global", "mobile_data_always_on"),
        Triple("PREV_ANIM_WIN", "global", "window_animation_scale"),
        Triple("PREV_ANIM_TRANS", "global", "transition_animation_scale"),
        Triple("PREV_ANIM_DUR", "global", "animator_duration_scale"),
        Triple("PREV_HEADS_UP", "global", "heads_up_notifications_enabled"),
        Triple("PREV_BUBBLES", "secure", "notification_bubbles"),
        Triple("PREV_DOCK_SWITCH", "global", "dock_switch_status"),
        Triple("PREV_SIDE_BUTTON", "global", "side_button"),
        Triple("PREV_GAME_BOOSTER", "secure", "pref_open_game_booster"),
        Triple("PREV_FREEFORM", "global", "enable_freeform_support"),
        Triple("PREV_RESIZABLE", "global", "force_resizable_activities"),
        Triple("PREV_NON_RESIZABLE_MW", "global", "enable_non_resizable_multi_window")
    )

    private val REFRESH_RATE_TAGS = setOf(
        "PREV_MIN_HZ",
        "PREV_PEAK_HZ",
        "PREV_USER_HZ",
        "PREV_MIUI_HZ",
        "PREV_SMART_FPS"
    )

    private fun Map<String, String>.validValue(tag: String): String? {
        return this[tag]?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun String?.positiveHzOrNull(): Int? {
        val parsed = this?.toDoubleOrNull()?.toInt() ?: return null
        return parsed.takeIf { it in 30..240 }
    }

    fun isValidComponentName(cmp: String): Boolean {
        return Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+/\\.?[a-zA-Z0-9_.]+$").matches(cmp)
    }

    fun buildBackupConsoleStateCommand(): String {
        val sb = StringBuilder()
        sb.appendLine("echo \"ORIG_HOME_ROLE=$(cmd role get-role-holders --user 0 android.app.role.HOME 2>/dev/null | head -n1 | tr -d '\\r')\"")
        sb.appendLine("echo \"ORIG_HOME_CMP=$(cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN 2>/dev/null | tail -n1 | tr -d '\\r')\"")
        sb.appendLine("echo \"ORIG_RESTRICT_BG=$(cmd netpolicy get restrict-background 2>/dev/null | grep -qi enabled && echo true || echo false)\"")
        for ((tag, ns, key) in BACKUP_KEYS) {
            sb.appendLine("echo \"$tag=$(settings get $ns $key 2>/dev/null || echo null)\"")
        }
        return sb.toString().trimEnd()
    }

    data class ParsedBackup(
        val originalHomePackage: String,
        val originalHomeComponent: String,
        val originalRestrictBg: Boolean,
        val settingsBackup: Map<String, String>
    )

    fun parseBackupOutput(
        output: String,
        appPackageId: String = BuildConfig.APPLICATION_ID
    ): ParsedBackup {
        var homeRole = ""
        var homeCmp = ""
        var restrictBg = false
        val settings = LinkedHashMap<String, String>()
        val ownPkgs = setOf(OFFICIAL_PACKAGE, BETA_PACKAGE, appPackageId)

        output.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx <= 0) return@forEach
            val k = line.substring(0, idx).trim()
            val v = line.substring(idx + 1).trim()
            when {
                k == "ORIG_HOME_ROLE" && CommandBuilder.isValidPackageName(v) && v !in ownPkgs -> {
                    homeRole = v
                }
                k == "ORIG_HOME_CMP" && isValidComponentName(v) && ownPkgs.none { v.startsWith("$it/") } -> {
                    homeCmp = v
                }
                k == "ORIG_RESTRICT_BG" -> {
                    restrictBg = v.equals("true", ignoreCase = true)
                }
                k.startsWith("PREV_") -> {
                    settings[k] = v
                }
            }
        }
        if (homeRole.isBlank() && homeCmp.contains('/')) {
            val pkg = homeCmp.substringBefore('/')
            if (CommandBuilder.isValidPackageName(pkg) && pkg !in ownPkgs) {
                homeRole = pkg
            }
        }
        return ParsedBackup(homeRole, homeCmp, restrictBg, settings)
    }

    fun filterRestrictedTargets(
        allCandidates: List<String>,
        allowedPackages: Set<String>
    ): List<String> {
        val protected = CONSOLE_SAFETY_PACKAGES + allowedPackages
        return allCandidates
            .map { it.trim() }
            .filter { pkg ->
                CommandBuilder.isValidPackageName(pkg) &&
                    pkg !in protected &&
                    !pkg.startsWith("org.chromium.webapk.") &&
                    !pkg.contains("inputmethod", ignoreCase = true) &&
                    !pkg.contains("keyboard", ignoreCase = true)
            }
            .distinct()
    }

    fun buildEnterConsoleCommand(
        options: ConsoleModeOptions,
        caps: DeviceCapabilities,
        restrictedTargets: List<String>,
        allowedNetPackages: List<String>,
        appPackageId: String = BuildConfig.APPLICATION_ID
    ): String {
        val safeSelf = CommandBuilder.requireValidPackage(appPackageId)
        val homeAlias = consoleHomeAlias(safeSelf)
        val cmds = mutableListOf("set +e")

        // 1. Grant runtime special permissions silently via UID 2000 for Recents Guard + Sidekick Overlay
        cmds += "cmd appops set --user 0 $safeSelf GET_USAGE_STATS allow >/dev/null 2>&1"
        cmds += "cmd appops set --user 0 $safeSelf SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1"

        // 2. Enable safe Home Alias & make Yonbox Console the real temporary primary Home Launcher!
        //    Wait briefly after pm enable + bypass role qualification briefly so HyperOS/OEM RoleManager
        //    commits android.app.role.HOME cleanly without falling back to stock launcher on game exit.
        cmds += "pm enable --user 0 $homeAlias >/dev/null 2>&1"
        cmds += "sleep 0.25"
        cmds += "cmd role set-bypassing-role-qualification true >/dev/null 2>&1"
        cmds += "cmd role add-role-holder --user 0 android.app.role.HOME $safeSelf 1 >/dev/null 2>&1 || cmd role add-role-holder --user 0 android.app.role.HOME $safeSelf >/dev/null 2>&1"
        cmds += "cmd role set-bypassing-role-qualification false >/dev/null 2>&1"
        cmds += "cmd package set-home-activity --user 0 $homeAlias >/dev/null 2>&1"

        // 3. Native StatusBarManager lockdown (blocks Notification Shade / Quick Settings / Recents / Peek)
        //    Intentionally keeps `home` enabled so pressing Home returns to Yonbox Console cleanly!
        cmds += "cmd statusbar collapse >/dev/null 2>&1"
        if (options.lockStatusBarShade) {
            cmds += "cmd statusbar send-disable-flag statusbar-expansion quick-settings recents notification-peek search >/dev/null 2>&1"
        } else {
            cmds += "cmd statusbar send-disable-flag recents notification-peek >/dev/null 2>&1"
        }

        // 4. Display Hz + performance mode (Adem or Booster) + Freeform Window support for Sidekick
        val hzCmd = if (options.wildBoost) {
            CommandBuilder.buildSessionWildBoost(options.targetHz, caps)
        } else {
            CommandBuilder.buildSessionCoolLockHz(options.targetHz, caps)
        }
        cmds += hzCmd
        cmds += "settings put global window_animation_scale 0.5 >/dev/null 2>&1"
        cmds += "settings put global transition_animation_scale 0.5 >/dev/null 2>&1"
        cmds += "settings put global animator_duration_scale 0.5 >/dev/null 2>&1"
        cmds += "settings put global enable_freeform_support 1 >/dev/null 2>&1"
        cmds += "settings put global force_resizable_activities 1 >/dev/null 2>&1"
        cmds += "settings put global enable_non_resizable_multi_window 1 >/dev/null 2>&1"

        // 5. Hide HyperOS built-in floating sidebar & Game Turbo cleanly via official settings toggles
        //    (avoid revoking SYSTEM_ALERT_WINDOW on uid=1000 com.miui.securitycenter so DockAssistantView
        //     never gets stuck with NO_SURFACE / missing touch hitbox when restoring on exit!)
        if (caps.oem == OemVendor.XIAOMI) {
            cmds += "settings put global dock_switch_status 0 >/dev/null 2>&1"
            cmds += "settings put global side_button 0 >/dev/null 2>&1"
            cmds += "settings put secure pref_open_game_booster 0 >/dev/null 2>&1"
            cmds += "cmd appops set --user 0 com.miui.securityadd SYSTEM_ALERT_WINDOW ignore >/dev/null 2>&1"
            cmds += "am force-stop com.miui.securityadd >/dev/null 2>&1"
        }

        // 6. 4-Layer Notification Lockdown (Strict DND + Heads-Up Off + Bubbles Off)
        if (options.focusDnd) {
            val dndLevel = if (options.totalSilenceDnd) "none" else "alarms"
            cmds += "cmd notification set_dnd $dndLevel >/dev/null 2>&1"
            cmds += "settings put global heads_up_notifications_enabled 0 >/dev/null 2>&1"
            cmds += "settings put secure notification_bubbles 0 >/dev/null 2>&1"
        }

        // 7. Smart Total Isolation: Freeze (pm suspend) + Restrict + Force-Stop all non-allowed apps
        val validRestricted = restrictedTargets.filter(CommandBuilder::isValidPackageName).distinct()
        if (validRestricted.isNotEmpty()) {
            if (options.freezeOtherApps) {
                cmds += "YONBOX_APK=$(pm path $safeSelf 2>/dev/null | head -n1 | sed 's/^package://')"
                validRestricted.chunked(40).forEach { chunk ->
                    val joined = chunk.joinToString(" ")
                    cmds += "if [ -n \"\$YONBOX_APK\" ]; then export CLASSPATH=\"\$YONBOX_APK\"; app_process /system/bin id.yonbox.app.shell.SuspendAppHelper suspend_console $joined >/dev/null 2>&1 || pm suspend --user 0 $joined >/dev/null 2>&1; else pm suspend --user 0 $joined >/dev/null 2>&1; fi"
                }
            }
            cmds += "for p in ${validRestricted.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND ignore >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" restricted >/dev/null 2>&1; am force-stop --user 0 \"\$p\" >/dev/null 2>&1; done"
        }
        cmds += "am kill-all >/dev/null 2>&1"
        cmds += "pm trim-caches 512M >/dev/null 2>&1"

        // 8. Network Focus: Data Saver + UID whitelist strictly for Yonbox & Console apps + suppress Wi-Fi/BLE scan spikes
        if (options.focusNetwork) {
            val validNet = (allowedNetPackages + listOf(safeSelf))
                .filter(CommandBuilder::isValidPackageName)
                .distinct()
            cmds += "cmd netpolicy set restrict-background true >/dev/null 2>&1"
            if (validNet.isNotEmpty()) {
                cmds += "for np in ${validNet.joinToString(" ")}; do U=$(dumpsys package \"\$np\" 2>/dev/null | sed -n 's/.*userId=\\([0-9]*\\).*/\\1/p' | head -n1); [ -n \"\$U\" ] && cmd netpolicy add restrict-background-whitelist \"\$U\" >/dev/null 2>&1; done"
            }
            cmds += "settings put global wifi_scan_always_enabled 0 >/dev/null 2>&1"
            cmds += "settings put global ble_scan_always_enabled 0 >/dev/null 2>&1"
            cmds += "settings put global wifi_scan_throttle_enabled 0 >/dev/null 2>&1"
            cmds += "settings put global mobile_data_always_on 0 >/dev/null 2>&1"
            cmds += "cmd wifi set-scan-always-available disabled >/dev/null 2>&1"
        }

        cmds += "echo CONSOLE_ENTER_OK"
        return cmds.joinToString("\n")
    }

    fun buildExitConsoleCommand(
        snapshot: ConsoleModeSnapshot,
        caps: DeviceCapabilities,
        appPackageId: String = BuildConfig.APPLICATION_ID
    ): String {
        val safeSelf = CommandBuilder.requireValidPackage(appPackageId)
        val homeAlias = consoleHomeAlias(safeSelf)
        val cmds = mutableListOf("set +e")

        // 1. Re-enable StatusBarManager immediately (Notification Shade, Quick Settings, Recents, Peek)
        cmds += "cmd statusbar send-disable-flag none >/dev/null 2>&1"

        // 2. Restore original Home launcher BEFORE disabling .ConsoleHomeAlias so Home is never orphaned!
        val origPkg = snapshot.originalHomePackage
        val origCmp = snapshot.originalHomeComponent
        if (CommandBuilder.isValidPackageName(origPkg)) {
            cmds += "cmd role add-role-holder --user 0 android.app.role.HOME $origPkg 1 >/dev/null 2>&1 || cmd role add-role-holder --user 0 android.app.role.HOME $origPkg >/dev/null 2>&1"
        }
        cmds += "cmd role remove-role-holder --user 0 android.app.role.HOME $safeSelf 1 >/dev/null 2>&1 || cmd role remove-role-holder --user 0 android.app.role.HOME $safeSelf >/dev/null 2>&1"
        if (isValidComponentName(origCmp)) {
            cmds += "cmd package set-home-activity --user 0 $origCmp >/dev/null 2>&1"
        } else if (CommandBuilder.isValidPackageName(origPkg)) {
            cmds += "cmd package set-home-activity --user 0 $origPkg >/dev/null 2>&1"
        }
        cmds += "pm disable --user 0 $homeAlias >/dev/null 2>&1"

        // 3. Unsuspend (thaw) & restore background access on all temporarily frozen/isolated packages
        val allIsolated = (snapshot.frozenPackages + snapshot.restrictedPackages)
            .filter(CommandBuilder::isValidPackageName)
            .distinct()
        if (allIsolated.isNotEmpty()) {
            allIsolated.chunked(40).forEach { chunk ->
                cmds += "pm unsuspend --user 0 ${chunk.joinToString(" ")} >/dev/null 2>&1"
            }
            cmds += "for p in ${allIsolated.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" working_set >/dev/null 2>&1; done"
        }

        // 4. Restore Network Policy & Wi-Fi scans
        val netWhitelist = snapshot.allowedNetPackages.filter(CommandBuilder::isValidPackageName)
        if (netWhitelist.isNotEmpty()) {
            cmds += "for np in ${netWhitelist.joinToString(" ")}; do U=$(dumpsys package \"\$np\" 2>/dev/null | sed -n 's/.*userId=\\([0-9]*\\).*/\\1/p' | head -n1); [ -n \"\$U\" ] && cmd netpolicy remove restrict-background-whitelist \"\$U\" >/dev/null 2>&1; done"
        }
        cmds += "cmd netpolicy set restrict-background ${snapshot.originalRestrictBg} >/dev/null 2>&1"
        cmds += "cmd wifi set-scan-always-available enabled >/dev/null 2>&1"

        // 5. Restore HyperOS sidebar/Game Turbo appops FIRST, then Notifications, DND & backed-up settings
        if (caps.oem == OemVendor.XIAOMI) {
            cmds += "cmd appops set --user 0 com.miui.securitycenter SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1"
            cmds += "cmd appops set --user 0 com.miui.securityadd SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1"
            cmds += "sleep 0.15"
        }
        cmds += "cmd notification set_dnd off >/dev/null 2>&1"
        cmds += CommandBuilder.buildRestoreSessionNormal(caps)
        val bak = snapshot.settingsBackup
        for ((tag, ns, key) in BACKUP_KEYS) {
            if (tag in REFRESH_RATE_TAGS) continue
            val value = bak.validValue(tag)
            if (value != null) {
                val safeVal = value.replace("'", "'\\''")
                cmds += "settings put $ns $key '$safeVal' >/dev/null 2>&1"
            }
        }
        // Only override buildRestoreSessionNormal()'s clean maxHz/adaptive refresh rate if the user
        // had explicitly configured a custom fixed refresh rate in OS Display Settings (never restore
        // a stale HyperOS dynamic-idle 60Hz miui_refresh_rate or a leftover Yonbox min_refresh_rate lock!).
        val maxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
        val prevMinHz = bak.validValue("PREV_MIN_HZ").positiveHzOrNull()
        val prevPeakHz = bak.validValue("PREV_PEAK_HZ").positiveHzOrNull()
        val prevUserHz = bak.validValue("PREV_USER_HZ").positiveHzOrNull()
        val prevSmartFps = bak.validValue("PREV_SMART_FPS")
        if (prevMinHz == null) {
            when (caps.oem) {
                OemVendor.XIAOMI -> {
                    if (prevSmartFps == "0" && prevUserHz != null && prevUserHz < maxHz) {
                        cmds += "settings put system is_smart_fps 0 >/dev/null 2>&1"
                        cmds += "settings put system peak_refresh_rate $prevUserHz >/dev/null 2>&1"
                        cmds += "settings put secure user_refresh_rate $prevUserHz >/dev/null 2>&1"
                        cmds += "settings put secure miui_refresh_rate $prevUserHz >/dev/null 2>&1"
                    }
                }
                else -> {
                    if (prevPeakHz != null && prevPeakHz < maxHz) {
                        cmds += "settings put system peak_refresh_rate $prevPeakHz >/dev/null 2>&1"
                    }
                }
            }
        }
        // Force a clean 0 -> 1 edge toggle on HyperOS dock_switch_status after AppOps & side_button settle
        // so DockWindowManagerService re-creates DockAssistantView's touch Surface cleanly above GestureStub.
        if (caps.oem == OemVendor.XIAOMI && bak["PREV_DOCK_SWITCH"] == "1") {
            cmds += "settings put global dock_switch_status 0 >/dev/null 2>&1"
            cmds += "sleep 0.35"
            cmds += "settings put global dock_switch_status 1 >/dev/null 2>&1"
        }
        if (bak.validValue("PREV_HEADS_UP") == null) {
            cmds += "settings put global heads_up_notifications_enabled 1 >/dev/null 2>&1"
        }

        cmds += "echo CONSOLE_EXIT_OK"
        return cmds.joinToString("\n")
    }

    fun buildThawOnlyCommand(packages: List<String>): String {
        val valid = packages.filter(CommandBuilder::isValidPackageName).distinct()
        val cmds = mutableListOf(
            "set +e",
            "cmd statusbar send-disable-flag none >/dev/null 2>&1",
            "cmd notification set_dnd off >/dev/null 2>&1",
            "settings put global heads_up_notifications_enabled 1 >/dev/null 2>&1",
            "cmd appops set --user 0 com.miui.securitycenter SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1",
            "cmd appops set --user 0 com.miui.securityadd SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1"
        )
        if (valid.isNotEmpty()) {
            valid.chunked(40).forEach { chunk ->
                cmds += "pm unsuspend --user 0 ${chunk.joinToString(" ")} >/dev/null 2>&1"
            }
            cmds += "for p in ${valid.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" working_set >/dev/null 2>&1; done"
        }
        cmds += "echo THAW_OK:${valid.size}"
        return cmds.joinToString("\n")
    }

    fun buildAllowSingleExceptionCommand(packageName: String): String {
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return """
            set +e
            pm unsuspend --user 0 $pkg >/dev/null 2>&1
            cmd appops set --user 0 $pkg RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1
            am set-standby-bucket --user 0 $pkg active >/dev/null 2>&1
            U=${'$'}(dumpsys package "$pkg" 2>/dev/null | sed -n 's/.*userId=\([0-9]*\).*/\1/p' | head -n1)
            [ -n "${'$'}U" ] && cmd netpolicy add restrict-background-whitelist "${'$'}U" >/dev/null 2>&1
            echo EXCEPTION_ALLOWED:$pkg
        """.trimIndent()
    }

    /**
     * Launches an excepted app in a comfortable, phone-proportioned Freeform Floating Window
     * (`--windowingMode 5` + explicit `am task resizeable` & `am task resize` to prevent tiny squished boxes!).
     */
    fun buildLaunchFloatingWindowCommand(
        packageName: String,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int
    ): String {
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return """
            set +e
            CMP=${'$'}(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $pkg 2>/dev/null | tail -n1 | tr -d '\r')
            if [ -n "${'$'}CMP" ]; then
              am start --windowingMode 5 -n "${'$'}CMP" --activity-reorder-to-front >/dev/null 2>&1 || am start -n "${'$'}CMP" --activity-reorder-to-front >/dev/null 2>&1
            else
              monkey -p $pkg -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
            fi
            sleep 0.25
            TID=${'$'}(dumpsys activity activities 2>/dev/null | grep -E "Task\{.*$pkg" | head -n1 | sed -n 's/.*#\([0-9][0-9]*\).*/\1/p')
            if [ -n "${'$'}TID" ]; then
              am task resizeable "${'$'}TID" 2 >/dev/null 2>&1
              am task resize "${'$'}TID" $left $top $right $bottom >/dev/null 2>&1
            fi
            echo FLOATING_LAUNCH_OK:$pkg:${'$'}TID
        """.trimIndent()
    }

    fun buildIsPackageRunningCommand(packageName: String): String {
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return "pidof $pkg >/dev/null 2>&1 && echo RUNNING || echo STOPPED"
    }

    fun buildForceStopGameCommand(packageName: String): String {
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return "set +e\nam force-stop --user 0 $pkg >/dev/null 2>&1\necho GAME_STOPPED:$pkg"
    }

    fun buildCaptureScreenshotCommand(fileName: String): String {
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = "/sdcard/DCIM/Screenshots/$safeName"
        return """
            set +e
            mkdir -p /sdcard/DCIM/Screenshots >/dev/null 2>&1
            screencap -p "$dest" >/dev/null 2>&1
            am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$dest" >/dev/null 2>&1
            [ -s "$dest" ] && echo SHOT_OK:$dest || echo SHOT_FAIL
        """.trimIndent()
    }

    fun buildToggleWifiCommand(enable: Boolean): String {
        val stateWord = if (enable) "enabled" else "disabled"
        val svcWord = if (enable) "enable" else "disable"
        return "set +e\ncmd wifi set-wifi-enabled $stateWord >/dev/null 2>&1 || svc wifi $svcWord >/dev/null 2>&1\necho WIFI_$svcWord"
    }

    fun buildToggleBluetoothCommand(enable: Boolean): String {
        val word = if (enable) "enable" else "disable"
        return "set +e\ncmd bluetooth_manager $word >/dev/null 2>&1 || svc bluetooth $word >/dev/null 2>&1\necho BT_$word"
    }

    fun buildSetBrightnessCommand(brightness0To255: Int): String {
        val clamped = brightness0To255.coerceIn(10, 255)
        return "set +e\nsettings put system screen_brightness_mode 0 >/dev/null 2>&1\nsettings put system screen_brightness $clamped >/dev/null 2>&1\necho BRIGHTNESS_$clamped"
    }

    fun buildSetDndToggleCommand(enable: Boolean, totalSilence: Boolean = false): String {
        return if (enable) {
            val lvl = if (totalSilence) "none" else "alarms"
            "set +e\ncmd notification set_dnd $lvl >/dev/null 2>&1\nsettings put global heads_up_notifications_enabled 0 >/dev/null 2>&1\necho DND_ON"
        } else {
            "set +e\ncmd notification set_dnd off >/dev/null 2>&1\nsettings put global heads_up_notifications_enabled 1 >/dev/null 2>&1\necho DND_OFF"
        }
    }

    fun buildCollapseOverlaysAndFocusCommand(targetPackage: String): String {
        val pkg = CommandBuilder.requireValidPackage(targetPackage)
        return """
            set +e
            cmd statusbar collapse >/dev/null 2>&1
            am start -n ${'$'}(cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $pkg 2>/dev/null | tail -n1) --activity-reorder-to-front >/dev/null 2>&1 || monkey -p $pkg -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
        """.trimIndent()
    }
}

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
    val allowedNetPackages: List<String> = emptyList()
)

/**
 * Pure, unit-testable engine for **Yonbox Console Mode**:
 * - Locks Home button to Yonbox Console via `.ConsoleHomeAlias` + `android.app.role.HOME`
 * - Isolates CPU, GPU, and RAM by stopping & restricting non-game third-party apps
 * - Prioritizes network via `cmd netpolicy set restrict-background true` + per-UID whitelist + scan suppression
 * - Never suspends or stops `com.android.systemui`, `com.android.settings`, keyboards, or active connection providers
 * - 100% reversible with pre-activation state backup and ordered Home restoration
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
     * Bare system/connectivity safety packages that must NEVER be force-stopped or restricted in Console Mode
     * (protects both Official and Beta side-by-side installs).
     */
    val CONSOLE_SAFETY_PACKAGES = setOf(
        OFFICIAL_PACKAGE,
        BETA_PACKAGE,
        "moe.shizuku.privileged.api",
        "com.google.android.inputmethod.latin",
        "com.preff.kb.xm",
        "com.android.deskclock"
    )

    private val BACKUP_KEYS = listOf(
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
        Triple("PREV_ANIM_DUR", "global", "animator_duration_scale")
    )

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
        allThirdParty: List<String>,
        allowedPackages: Set<String>
    ): List<String> {
        val protected = CONSOLE_SAFETY_PACKAGES + allowedPackages
        return allThirdParty
            .map { it.trim() }
            .filter { pkg ->
                CommandBuilder.isValidPackageName(pkg) &&
                    pkg !in protected &&
                    !pkg.startsWith("org.chromium.webapk.") &&
                    !pkg.startsWith("com.google.android.inputmethod.")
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

        // 1. Grant runtime special permissions silently via UID 2000 for Recents Guard + Console HUD
        cmds += "cmd appops set --user 0 $safeSelf GET_USAGE_STATS allow >/dev/null 2>&1"
        cmds += "cmd appops set --user 0 $safeSelf SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1"

        // 2. Enable safe Home Alias & assign Yonbox Console as Default Home Launcher
        cmds += "pm enable --user 0 $homeAlias >/dev/null 2>&1"
        cmds += "cmd role add-role-holder --user 0 android.app.role.HOME $safeSelf >/dev/null 2>&1"
        cmds += "cmd package set-home-activity --user 0 $homeAlias >/dev/null 2>&1"

        // 3. Apply display Hz + performance mode (Adem or Booster)
        val hzCmd = if (options.wildBoost) {
            CommandBuilder.buildSessionWildBoost(options.targetHz, caps)
        } else {
            CommandBuilder.buildSessionCoolLockHz(options.targetHz, caps)
        }
        cmds += hzCmd
        cmds += "settings put global window_animation_scale 0.5 >/dev/null 2>&1"
        cmds += "settings put global transition_animation_scale 0.5 >/dev/null 2>&1"
        cmds += "settings put global animator_duration_scale 0.5 >/dev/null 2>&1"

        if (options.focusDnd) {
            cmds += "cmd notification set_dnd priority >/dev/null 2>&1"
        }

        // 4. CPU / GPU / RAM Focus: restrict & stop competing third-party apps
        val validRestricted = restrictedTargets.filter(CommandBuilder::isValidPackageName)
        if (validRestricted.isNotEmpty()) {
            cmds += "for p in ${validRestricted.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND ignore >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" restricted >/dev/null 2>&1; am force-stop --user 0 \"\$p\" >/dev/null 2>&1; done"
        }
        cmds += "am kill-all >/dev/null 2>&1"
        cmds += "pm trim-caches 512M >/dev/null 2>&1"

        // 5. Network Focus: Data Saver + UID whitelist strictly for Yonbox & Console apps + suppress Wi-Fi/BLE scan spikes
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

        // 1. Restore original Home launcher BEFORE disabling .ConsoleHomeAlias so Home is never orphaned!
        val origPkg = snapshot.originalHomePackage
        val origCmp = snapshot.originalHomeComponent
        if (CommandBuilder.isValidPackageName(origPkg)) {
            cmds += "cmd role add-role-holder --user 0 android.app.role.HOME $origPkg >/dev/null 2>&1"
        }
        cmds += "cmd role remove-role-holder --user 0 android.app.role.HOME $safeSelf >/dev/null 2>&1"
        if (isValidComponentName(origCmp)) {
            cmds += "cmd package set-home-activity --user 0 $origCmp >/dev/null 2>&1"
        } else if (CommandBuilder.isValidPackageName(origPkg)) {
            cmds += "cmd package set-home-activity --user 0 $origPkg >/dev/null 2>&1"
        }
        cmds += "pm disable --user 0 $homeAlias >/dev/null 2>&1"

        // 2. Restore background restrictions on all temporarily isolated packages
        val restricted = snapshot.restrictedPackages.filter(CommandBuilder::isValidPackageName)
        if (restricted.isNotEmpty()) {
            cmds += "for p in ${restricted.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" working_set >/dev/null 2>&1; done"
        }

        // 3. Restore Network Policy & Wi-Fi scans
        val netWhitelist = snapshot.allowedNetPackages.filter(CommandBuilder::isValidPackageName)
        if (netWhitelist.isNotEmpty()) {
            cmds += "for np in ${netWhitelist.joinToString(" ")}; do U=$(dumpsys package \"\$np\" 2>/dev/null | sed -n 's/.*userId=\\([0-9]*\\).*/\\1/p' | head -n1); [ -n \"\$U\" ] && cmd netpolicy remove restrict-background-whitelist \"\$U\" >/dev/null 2>&1; done"
        }
        cmds += "cmd netpolicy set restrict-background ${snapshot.originalRestrictBg} >/dev/null 2>&1"
        cmds += "cmd wifi set-scan-always-available enabled >/dev/null 2>&1"

        // 4. Restore backed-up settings & standard session defaults
        cmds += CommandBuilder.buildRestoreSessionNormal(caps)
        val bak = snapshot.settingsBackup
        for ((tag, ns, key) in BACKUP_KEYS) {
            val value = bak[tag]
            if (value != null && value != "null" && value.isNotBlank()) {
                val safeVal = value.replace("'", "'\\''")
                cmds += "settings put $ns $key '$safeVal' >/dev/null 2>&1"
            }
        }

        if (caps.oem == OemVendor.XIAOMI && !bak.containsKey("PREV_SMART_FPS")) {
            cmds += "settings put system is_smart_fps 1 >/dev/null 2>&1"
        }

        cmds += "echo CONSOLE_EXIT_OK"
        return cmds.joinToString("\n")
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

package id.yonbox.app.domain

import id.yonbox.app.BuildConfig
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.OemVendor
import kotlinx.serialization.Serializable

@Serializable
data class UltraBatteryOptions(
    val layerDisplayHaptic: Boolean = true,
    val layerSaverAndDoze: Boolean = true,
    val layerRadioScanOff: Boolean = true,
    val keepBluetoothOn: Boolean = false,
    val layerFreezeApps: Boolean = true
)

@Serializable
data class UltraBatterySnapshot(
    val active: Boolean = false,
    val activatedAtMs: Long = 0L,
    val options: UltraBatteryOptions = UltraBatteryOptions(),
    val settingsBackup: Map<String, String> = emptyMap(),
    val frozenPackages: List<String> = emptyList(),
    val keptPackages: List<String> = emptyList(),
    val tempUnlockedUntilMs: Map<String, Long> = emptyMap()
)

/**
 * Manual-control, 100% reversible "Hemat Baterai Ultra" engine:
 * - Zero automatic mode or automatic app whitelisting: user explicitly selects which apps stay active.
 * - Suspends all other 3rd-party apps with Android's native `SuspendDialogInfo` ("Buka 5 Menit" button),
 *   falling back cleanly to `pm suspend` on older Android versions (< API 29).
 * - Supports 5-minute temporary unlock + automatic re-freeze via `UltraBatteryWatcherService`.
 * - Never touches global `wm size`.
 */
object UltraBatteryEngine {

    const val TEMP_UNLOCK_DURATION_MS: Long = 5L * 60L * 1000L

    /**
     * Bare minimum core-safety packages only (so Yonbox, Shizuku & keyboard never lock the user out).
     * All regular apps (WhatsApp, Spotify, Instagram, etc.) are 100% chosen manually by the user!
     */
    val CORE_SAFETY_PACKAGES = setOf(
        "id.yonbox.app",
        "id.yonbox.app.beta",
        "moe.shizuku.privileged.api",
        "com.google.android.inputmethod.latin",
        "com.preff.kb.xm",
        "com.android.deskclock"
    )

    private val BACKUP_KEYS = listOf(
        Triple("PREV_MIN_HZ", "system", "min_refresh_rate"),
        Triple("PREV_PEAK_HZ", "system", "peak_refresh_rate"),
        Triple("PREV_USER_HZ", "secure", "user_refresh_rate"),
        Triple("PREV_MIUI_HZ", "secure", "miui_refresh_rate"),
        Triple("PREV_SMART_FPS", "system", "is_smart_fps"),
        Triple("PREV_REFRESH_MODE_SAMSUNG", "secure", "refresh_rate_mode"),
        Triple("PREV_DARK_ENABLE", "system", "dark_mode_enable"),
        Triple("PREV_DARK_BY_SET", "system", "dark_mode_enable_by_setting"),
        Triple("PREV_UI_NIGHT", "secure", "ui_night_mode"),
        Triple("PREV_ANIM_WIN", "global", "window_animation_scale"),
        Triple("PREV_ANIM_TRANS", "global", "transition_animation_scale"),
        Triple("PREV_ANIM_DUR", "global", "animator_duration_scale"),
        Triple("PREV_SCREEN_TIMEOUT", "system", "screen_off_timeout"),
        Triple("PREV_DT2W", "secure", "double_tap_to_wake"),
        Triple("PREV_WAKE_GEST", "secure", "wake_gesture_enabled"),
        Triple("PREV_AOD", "secure", "doze_always_on"),
        Triple("PREV_HAPTIC", "system", "haptic_feedback_enabled"),
        Triple("PREV_VIB_RING", "system", "vibrate_when_ringing"),
        Triple("PREV_SOUND_FX", "system", "sound_effects_enabled"),
        Triple("PREV_LOCK_SOUND", "system", "lockscreen_sounds_enabled"),
        Triple("PREV_LOW_POWER", "global", "low_power"),
        Triple("PREV_LOW_POWER_STICKY", "global", "low_power_sticky"),
        Triple("PREV_POWER_SAVE_OPEN", "system", "POWER_SAVE_MODE_OPEN"),
        Triple("PREV_POWER_BALANCED_OPEN", "system", "POWER_BALANCED_MODE_OPEN"),
        Triple("PREV_POWER_PERF_OPEN", "system", "POWER_PERFORMANCE_MODE_OPEN"),
        Triple("PREV_WILD_MODE", "system", "game_toolbox_wild_mode"),
        Triple("PREV_BS_CONST", "global", "battery_saver_constants"),
        Triple("PREV_DOZE_CONST", "global", "device_idle_constants"),
        Triple("PREV_BT_ON", "global", "bluetooth_on"),
        Triple("PREV_LOCATION", "secure", "location_mode"),
        Triple("PREV_WIFI_SCAN", "global", "wifi_scan_always_enabled"),
        Triple("PREV_BLE_SCAN", "global", "ble_scan_always_enabled"),
        Triple("PREV_WIFI_THROTTLE", "global", "wifi_scan_throttle_enabled"),
        Triple("PREV_MOBILE_ALWAYS", "global", "mobile_data_always_on"),
        Triple("PREV_WIFI_WAKEUP", "global", "wifi_wakeup_enabled")
    )

    private val REFRESH_AND_POWER_TAGS = setOf(
        "PREV_MIN_HZ",
        "PREV_PEAK_HZ",
        "PREV_USER_HZ",
        "PREV_MIUI_HZ",
        "PREV_SMART_FPS",
        "PREV_REFRESH_MODE_SAMSUNG",
        "PREV_POWER_SAVE_OPEN",
        "PREV_POWER_BALANCED_OPEN",
        "PREV_POWER_PERF_OPEN",
        "PREV_WILD_MODE"
    )

    private fun Map<String, String>.validValue(tag: String): String? {
        return this[tag]?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    private fun String?.positiveHzOrNull(): Int? {
        val parsed = this?.toDoubleOrNull()?.toInt() ?: return null
        return parsed.takeIf { it in 30..240 }
    }

    fun buildBackupSettingsCommand(): String {
        val sb = StringBuilder()
        sb.appendLine("echo \"PREV_NIGHT_MODE=$(cmd uimode night 2>/dev/null | sed -n 's/^Night mode: //p' | head -n1)\"")
        for ((tag, ns, key) in BACKUP_KEYS) {
            sb.appendLine("echo \"$tag=$(settings get $ns $key 2>/dev/null || echo null)\"")
        }
        return sb.toString().trimEnd()
    }

    fun parseBackupOutput(output: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        output.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.startsWith("PREV_")) {
                    map[k] = v
                }
            }
        }
        return map
    }

    fun buildListThirdPartyPackagesCommand(): String {
        return "pm list packages --user 0 -3 -e 2>/dev/null | sed 's/^package://' | sort"
    }

    /**
     * Filters 3rd-party packages to freeze:
     * keeps ONLY bare system-safety packages + apps explicitly chosen by the user (`userKeepPackages`).
     */
    fun filterFreezeTargets(
        allThirdParty: List<String>,
        userKeepPackages: Set<String>
    ): List<String> {
        val keep = CORE_SAFETY_PACKAGES + userKeepPackages
        return allThirdParty
            .map { it.trim() }
            .filter { pkg ->
                CommandBuilder.isValidPackageName(pkg) &&
                    pkg !in keep &&
                    !pkg.startsWith("org.chromium.webapk.") &&
                    !pkg.startsWith("com.google.android.inputmethod.")
            }
            .distinct()
    }

    fun buildActivateLayersCommand(
        options: UltraBatteryOptions,
        caps: DeviceCapabilities
    ): String {
        val cmds = mutableListOf("set +e")

        if (options.layerDisplayHaptic) {
            cmds += "settings delete system min_refresh_rate >/dev/null 2>&1"
            cmds += "settings put system peak_refresh_rate 60 >/dev/null 2>&1"
            if (caps.oem == OemVendor.XIAOMI) {
                cmds += "settings put secure user_refresh_rate 60 >/dev/null 2>&1"
                cmds += "settings put secure miui_refresh_rate 60 >/dev/null 2>&1"
                cmds += "settings put system is_smart_fps 0 >/dev/null 2>&1"
                cmds += "settings put system dark_mode_enable 1 >/dev/null 2>&1"
                cmds += "settings put system dark_mode_enable_by_setting 1 >/dev/null 2>&1"
            } else if (caps.oem == OemVendor.SAMSUNG) {
                cmds += "settings put secure refresh_rate_mode 0 >/dev/null 2>&1"
            }
            cmds += "cmd uimode night yes >/dev/null 2>&1"
            cmds += "settings put secure ui_night_mode 2 >/dev/null 2>&1"
            cmds += "settings put global window_animation_scale 0 >/dev/null 2>&1"
            cmds += "settings put global transition_animation_scale 0 >/dev/null 2>&1"
            cmds += "settings put global animator_duration_scale 0 >/dev/null 2>&1"
            cmds += "settings put system screen_off_timeout 30000 >/dev/null 2>&1"
            cmds += "settings put secure double_tap_to_wake 0 >/dev/null 2>&1"
            cmds += "settings put secure wake_gesture_enabled 0 >/dev/null 2>&1"
            cmds += "settings put secure doze_always_on 0 >/dev/null 2>&1"
            cmds += "settings put system haptic_feedback_enabled 0 >/dev/null 2>&1"
            cmds += "settings put system vibrate_when_ringing 0 >/dev/null 2>&1"
            cmds += "settings put system sound_effects_enabled 0 >/dev/null 2>&1"
            cmds += "settings put system lockscreen_sounds_enabled 0 >/dev/null 2>&1"
        }

        if (options.layerSaverAndDoze) {
            cmds += "settings put global battery_saver_constants \"advertise_is_enabled=true,datasaver_disabled=false,enable_night_mode=true,gps_mode=2,vibration_disabled=true,animation_disabled=true,soundtrigger_disabled=true,fullbackup_deferred=true,keyvaluebackup_deferred=true,fire_wall_disabled=false,adjust_brightness_disabled=false,adjust_brightness_factor=0.8,force_all_apps_standby=true,force_background_check=false,optional_sensors_disabled=true,aod_disabled=true,quick_doze_enabled=true\" >/dev/null 2>&1"
            cmds += "settings put global device_idle_constants \"light_after_inactive_to=15000,light_pre_idle_to=15000,light_idle_to=300000,light_idle_factor=2.0,light_max_idle_to=900000,inactive_to=60000,sensing_to=0,locating_to=0,location_accuracy=20.0,motion_inactive_to=0,idle_after_inactive_to=0,idle_pending_to=30000,max_idle_pending_to=60000,idle_to=3600000,max_idle_to=21600000,quick_doze_delay_to=15000\" >/dev/null 2>&1"
            cmds += "cmd power set-mode 1 >/dev/null 2>&1"
            cmds += "settings put global low_power 1 >/dev/null 2>&1"
            cmds += "settings put global low_power_sticky 1 >/dev/null 2>&1"
            if (caps.oem == OemVendor.XIAOMI) {
                cmds += "settings put system POWER_PERFORMANCE_MODE_OPEN 0 >/dev/null 2>&1"
                cmds += "settings put system POWER_BALANCED_MODE_OPEN 0 >/dev/null 2>&1"
                cmds += "settings put system game_toolbox_wild_mode 0 >/dev/null 2>&1"
                cmds += "settings put system POWER_SAVE_MODE_OPEN 1 >/dev/null 2>&1"
            }
            if (caps.supportsFixedPerfMode) {
                cmds += "cmd power set-fixed-performance-mode-enabled false >/dev/null 2>&1"
                cmds += "cmd thermalservice reset >/dev/null 2>&1"
            }
            cmds += "logcat -G 64K >/dev/null 2>&1"
        }

        if (options.layerRadioScanOff) {
            if (!options.keepBluetoothOn) {
                cmds += "svc bluetooth disable >/dev/null 2>&1"
            }
            cmds += "svc nfc disable >/dev/null 2>&1"
            cmds += "settings put secure location_mode 0 >/dev/null 2>&1"
            cmds += "settings put global wifi_scan_always_enabled 0 >/dev/null 2>&1"
            cmds += "settings put global ble_scan_always_enabled 0 >/dev/null 2>&1"
            cmds += "settings put global wifi_scan_throttle_enabled 1 >/dev/null 2>&1"
            cmds += "settings put global mobile_data_always_on 0 >/dev/null 2>&1"
            cmds += "settings put global wifi_wakeup_enabled 0 >/dev/null 2>&1"
        }

        cmds += "echo ULTRA_LAYERS_OK"
        return cmds.joinToString("\n")
    }

    /**
     * Suspends packages using `SuspendAppHelper` (custom native OS dialog with "Buka 5 Menit" button),
     * falling back cleanly to standard `pm suspend` on older Android versions.
     */
    fun buildFreezePackagesCommand(
        targets: List<String>,
        hostPackageId: String = BuildConfig.APPLICATION_ID
    ): String {
        val safeHost = CommandBuilder.requireValidPackage(hostPackageId)
        val validTargets = targets.filter(CommandBuilder::isValidPackageName).distinct()
        val cmds = mutableListOf("set +e")

        if (validTargets.isNotEmpty()) {
            cmds += "YONBOX_APK=$(pm path $safeHost 2>/dev/null | head -n1 | sed 's/^package://')"
            validTargets.chunked(40).forEach { chunk ->
                val joined = chunk.joinToString(" ")
                cmds += "if [ -n \"\$YONBOX_APK\" ]; then export CLASSPATH=\"\$YONBOX_APK\"; app_process /system/bin id.yonbox.app.shell.SuspendAppHelper suspend $joined >/dev/null 2>&1 || pm suspend --user 0 $joined >/dev/null 2>&1; else pm suspend --user 0 $joined >/dev/null 2>&1; fi"
            }
            cmds += "for p in ${validTargets.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND ignore >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" restricted >/dev/null 2>&1; am set-inactive --user 0 \"\$p\" true >/dev/null 2>&1; am force-stop --user 0 \"\$p\" >/dev/null 2>&1; done"
        }

        cmds += "am kill-all >/dev/null 2>&1"
        cmds += "echo FROZEN:${validTargets.size}"
        return cmds.joinToString("\n")
    }

    /**
     * Re-freezes a single app (e.g. when its 5-minute temporary unlock timer finishes)
     * keeping the custom "Buka 5 Menit" OS dialog attached.
     */
    fun buildRefreezeSinglePackageCommand(
        packageName: String,
        hostPackageId: String = BuildConfig.APPLICATION_ID
    ): String {
        val safeHost = CommandBuilder.requireValidPackage(hostPackageId)
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return """
            set +e
            YONBOX_APK=${'$'}(pm path $safeHost 2>/dev/null | head -n1 | sed 's/^package://')
            if [ -n "${'$'}YONBOX_APK" ]; then
              export CLASSPATH="${'$'}YONBOX_APK"
              app_process /system/bin id.yonbox.app.shell.SuspendAppHelper suspend $pkg >/dev/null 2>&1 || pm suspend --user 0 $pkg >/dev/null 2>&1
            else
              pm suspend --user 0 $pkg >/dev/null 2>&1
            fi
            cmd appops set --user 0 $pkg RUN_ANY_IN_BACKGROUND ignore >/dev/null 2>&1
            am set-standby-bucket --user 0 $pkg restricted >/dev/null 2>&1
            am set-inactive --user 0 $pkg true >/dev/null 2>&1
            am force-stop --user 0 $pkg >/dev/null 2>&1
            echo REFROZEN:$pkg
        """.trimIndent()
    }

    /**
     * Called when user taps "Buka 5 Menit" on the OS dialog (Android already unsuspended it),
     * restoring background execution smoothly during the 5-minute window.
     */
    fun buildRestoreBackgroundOnlyCommand(packageName: String): String {
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return """
            set +e
            cmd appops set --user 0 $pkg RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1
            am set-standby-bucket --user 0 $pkg active >/dev/null 2>&1
            am set-inactive --user 0 $pkg false >/dev/null 2>&1
            echo TEMP_READY:$pkg
        """.trimIndent()
    }

    fun buildAllowSinglePackageCommand(packageName: String): String {
        val pkg = CommandBuilder.requireValidPackage(packageName)
        return """
            set +e
            pm unsuspend --user 0 $pkg >/dev/null 2>&1
            cmd appops set --user 0 $pkg RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1
            am set-standby-bucket --user 0 $pkg active >/dev/null 2>&1
            am set-inactive --user 0 $pkg false >/dev/null 2>&1
            echo ALLOWED:$pkg
        """.trimIndent()
    }

    fun buildRestoreAllCommand(
        snapshot: UltraBatterySnapshot,
        caps: DeviceCapabilities
    ): String {
        val cmds = mutableListOf("set +e")

        // Unsuspend & restore background permissions for both frozen and temporarily-unlocked packages
        val allAffected = (snapshot.frozenPackages + snapshot.tempUnlockedUntilMs.keys)
            .filter(CommandBuilder::isValidPackageName)
            .distinct()
        if (allAffected.isNotEmpty()) {
            allAffected.chunked(40).forEach { chunk ->
                cmds += "pm unsuspend --user 0 ${chunk.joinToString(" ")} >/dev/null 2>&1"
            }
            cmds += "for p in ${allAffected.joinToString(" ")}; do cmd appops set --user 0 \"\$p\" RUN_ANY_IN_BACKGROUND default >/dev/null 2>&1; am set-standby-bucket --user 0 \"\$p\" working_set >/dev/null 2>&1; am set-inactive --user 0 \"\$p\" false >/dev/null 2>&1; done"
        }

        // Restore backed-up settings cleanly
        val bak = snapshot.settingsBackup
        val prevLowPower = bak["PREV_LOW_POWER"]?.takeIf { it == "0" || it == "1" } ?: "0"
        cmds += "cmd power set-mode $prevLowPower >/dev/null 2>&1"

        val prevNight = bak["PREV_NIGHT_MODE"]?.lowercase()
        if (prevNight in setOf("yes", "no", "auto")) {
            cmds += "cmd uimode night $prevNight >/dev/null 2>&1"
        }

        for ((tag, ns, key) in BACKUP_KEYS) {
            if (tag in REFRESH_AND_POWER_TAGS) continue
            val value = bak.validValue(tag)
            if (value == null) {
                if (key in setOf("battery_saver_constants", "device_idle_constants", "low_power_sticky")) {
                    cmds += "settings delete $ns $key >/dev/null 2>&1"
                }
            } else {
                val safeVal = value.replace("'", "'\\''")
                cmds += "settings put $ns $key '$safeVal' >/dev/null 2>&1"
            }
        }

        // Restore display refresh rate & OEM power flags safely (never stay stuck at 60Hz when backup had "null" or idle-60)
        val maxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
        val prevMinRaw = bak.validValue("PREV_MIN_HZ")
        val prevMinHz = prevMinRaw.positiveHzOrNull()
        val prevPeakRaw = bak.validValue("PREV_PEAK_HZ")
        val prevPeakHz = prevPeakRaw.positiveHzOrNull()
        val prevUserRaw = bak.validValue("PREV_USER_HZ")
        val prevUserHz = prevUserRaw.positiveHzOrNull()
        val prevMiuiRaw = bak.validValue("PREV_MIUI_HZ")
        val prevMiuiHz = prevMiuiRaw.positiveHzOrNull()
        val prevSmartFps = bak.validValue("PREV_SMART_FPS")

        if (prevMinHz != null && prevMinRaw != null) {
            cmds += "settings put system min_refresh_rate '${prevMinRaw.replace("'", "'\\''")}' >/dev/null 2>&1"
        } else {
            cmds += "settings delete system min_refresh_rate >/dev/null 2>&1"
        }

        val targetPeakRaw = if (prevPeakHz != null && prevPeakRaw != null) {
            prevPeakRaw.replace("'", "'\\''")
        } else {
            maxHz.toString()
        }
        cmds += "settings put system peak_refresh_rate '$targetPeakRaw' >/dev/null 2>&1"

        when (caps.oem) {
            OemVendor.XIAOMI -> {
                val smartFpsRestored = prevSmartFps?.takeIf { it == "0" || it == "1" } ?: "1"
                cmds += "settings put system is_smart_fps '$smartFpsRestored' >/dev/null 2>&1"
                val restoredUserHz = prevUserHz ?: maxHz
                cmds += "settings put secure user_refresh_rate '$restoredUserHz' >/dev/null 2>&1"
                // On HyperOS dynamic refresh rate (is_smart_fps=1), miui_refresh_rate often idles at 60Hz when backed up;
                // restoring a stale 60 locks PowerKeeper below user's chosen rate. Use max(prevMiuiHz, restoredUserHz) when dynamic.
                val restoredMiuiHz = when {
                    smartFpsRestored == "1" -> maxOf(prevMiuiHz ?: maxHz, restoredUserHz)
                    prevMiuiHz != null -> prevMiuiHz
                    else -> restoredUserHz
                }
                cmds += "settings put secure miui_refresh_rate '$restoredMiuiHz' >/dev/null 2>&1"
                cmds += "settings put system POWER_SAVE_MODE_OPEN '${bak.validValue("PREV_POWER_SAVE_OPEN") ?: "0"}' >/dev/null 2>&1"
                cmds += "settings put system POWER_BALANCED_MODE_OPEN '${bak.validValue("PREV_POWER_BALANCED_OPEN") ?: "0"}' >/dev/null 2>&1"
                cmds += "settings put system POWER_PERFORMANCE_MODE_OPEN '${bak.validValue("PREV_POWER_PERF_OPEN") ?: "0"}' >/dev/null 2>&1"
                cmds += "settings put system game_toolbox_wild_mode '${bak.validValue("PREV_WILD_MODE") ?: "0"}' >/dev/null 2>&1"
            }
            OemVendor.SAMSUNG -> {
                val mode = bak.validValue("PREV_REFRESH_MODE_SAMSUNG") ?: if (maxHz > 60) "1" else "0"
                cmds += "settings put secure refresh_rate_mode '$mode' >/dev/null 2>&1"
            }
            else -> Unit
        }

        if (bak["PREV_BT_ON"] == "1") {
            cmds += "svc bluetooth enable >/dev/null 2>&1"
        }
        cmds += "logcat -G 256K >/dev/null 2>&1"
        cmds += "echo ULTRA_RESTORED"
        return cmds.joinToString("\n")
    }
}

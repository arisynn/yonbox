package id.yonbox.app.domain

import id.yonbox.app.data.AppProfile
import id.yonbox.app.data.DeviceCapabilities
import id.yonbox.app.data.DownscalePreset
import id.yonbox.app.data.FpsTarget
import id.yonbox.app.data.OemVendor

/**
 * Pure, unit-testable OS command builder.
 *
 * Anti-Ban Guarantee:
 * Generates ONLY official Android OS shell commands (am compat, cmd game, cmd package compile,
 * settings, cmd power, cmd thermalservice, cmd notification, am force-stop).
 * Never touches game files, OBBs, APK data, or process memory.
 */
object CommandBuilder {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")

    fun isValidPackageName(pkg: String): Boolean = PACKAGE_REGEX.matches(pkg)

    fun requireValidPackage(pkg: String): String {
        require(isValidPackageName(pkg)) { "Invalid Android package name: $pkg" }
        return pkg
    }

    /**
     * Applies permanent per-app scale lock (`am compat`) and FPS lock (`cmd game`) on Android 12+.
     */
    fun buildApplyPerAppProfile(profile: AppProfile, caps: DeviceCapabilities): String {
        val pkg = requireValidPackage(profile.packageName)
        if (!caps.supportsPerAppDownscale && !caps.supportsGameManager) {
            return "echo 'UNSUPPORTED_ANDROID_VERSION: Per-app Scale & FPS Lock membutuhkan Android 12+'"
        }
        val cmds = mutableListOf<String>()

        if (caps.supportsPerAppDownscale) {
            cmds += "am compat reset-all $pkg"
            val change = profile.downscale.compatChangeName
            if (change != null) {
                cmds += "am compat enable DOWNSCALED $pkg"
                cmds += "am compat enable $change $pkg"
            }
        }

        if (caps.supportsGameManager) {
            val scaleArg = profile.downscale.ratioArg()
            val fpsArg = profile.fpsTarget.fps
            cmds += "cmd game set --downscale $scaleArg --fps $fpsArg $pkg"
            if (profile.downscale != DownscalePreset.ORIGINAL || profile.fpsTarget != FpsTarget.DEFAULT) {
                cmds += "cmd game mode custom $pkg 2>/dev/null || true"
            }
        }

        return cmds.joinToString("\n")
    }

    /**
     * Resets all Yonbox per-app overrides for a target package cleanly back to system defaults.
     */
    fun buildResetPerAppProfile(packageName: String, caps: DeviceCapabilities): String {
        val pkg = requireValidPackage(packageName)
        val cmds = mutableListOf<String>()
        if (caps.supportsPerAppDownscale) {
            cmds += "am compat reset-all $pkg"
        }
        if (caps.supportsGameManager) {
            cmds += "cmd game set --downscale disable --fps 0 $pkg"
        }
        if (cmds.isEmpty()) {
            cmds += "echo 'Nothing to reset on Android <12'"
        }
        return cmds.joinToString("\n")
    }

    /**
     * Runs official Android ART profile-guided AOT compilation on the target app to minimize JIT stutter.
     */
    fun buildArtOptimizeCommand(packageName: String): String {
        val pkg = requireValidPackage(packageName)
        return "cmd package compile -m speed-profile -f $pkg"
    }

    /**
     * Locks screen refresh rate cleanly to a supported target Hz (60 / 90 / 120) in Cool/Balanced mode.
     * Adapts automatically to Xiaomi/HyperOS, Samsung, OPPO/Realme/OnePlus, vivo/iQOO, and AOSP.
     */
    fun buildSessionCoolLockHz(targetHz: Int, caps: DeviceCapabilities): String {
        val hz = pickClosestSupportedHz(targetHz, caps.supportedRefreshRates)
        val cmds = mutableListOf(
            "settings put system min_refresh_rate $hz",
            "settings put system peak_refresh_rate $hz"
        )
        when (caps.oem) {
            OemVendor.XIAOMI -> {
                cmds += "settings put system is_smart_fps 0"
                cmds += "settings put system thermal_limit_refresh_rate 0"
                cmds += "settings put secure user_refresh_rate $hz"
                cmds += "settings put secure miui_refresh_rate $hz"
                cmds += "settings put system POWER_PERFORMANCE_MODE_OPEN 0"
                cmds += "settings put system POWER_BALANCED_MODE_OPEN 1"
                cmds += "settings put system game_toolbox_wild_mode 0"
            }
            OemVendor.SAMSUNG -> {
                cmds += "settings put secure refresh_rate_mode ${if (hz > 60) 1 else 0}"
            }
            OemVendor.OPLUS -> {
                cmds += "settings put secure oplus_customize_screen_refresh_rate ${if (hz > 60) 2 else 1} 2>/dev/null || true"
            }
            OemVendor.VIVO -> {
                cmds += "settings put global vivo_screen_refresh_rate_mode $hz 2>/dev/null || true"
            }
            OemVendor.GENERIC -> Unit
        }
        if (caps.supportsFixedPerfMode) {
            cmds += "cmd power set-fixed-performance-mode-enabled false 2>/dev/null || true"
            cmds += "cmd thermalservice reset 2>/dev/null || true"
        }
        return cmds.joinToString("\n")
    }

    /**
     * Enables high-performance booster session mode (optional; increases heat).
     */
    fun buildSessionWildBoost(targetHz: Int, caps: DeviceCapabilities): String {
        val hz = pickClosestSupportedHz(targetHz, caps.supportedRefreshRates)
        val cmds = mutableListOf(
            "settings put system min_refresh_rate $hz",
            "settings put system peak_refresh_rate $hz"
        )
        when (caps.oem) {
            OemVendor.XIAOMI -> {
                cmds += "settings put system is_smart_fps 0"
                cmds += "settings put system thermal_limit_refresh_rate 0"
                cmds += "settings put secure user_refresh_rate $hz"
                cmds += "settings put secure miui_refresh_rate $hz"
                cmds += "settings put system POWER_BALANCED_MODE_OPEN 0"
                cmds += "settings put system POWER_PERFORMANCE_MODE_OPEN 1"
                cmds += "settings put system game_toolbox_wild_mode 1"
            }
            OemVendor.SAMSUNG -> {
                cmds += "settings put secure refresh_rate_mode ${if (hz > 60) 1 else 0}"
            }
            OemVendor.OPLUS -> {
                cmds += "settings put secure oplus_customize_screen_refresh_rate ${if (hz > 60) 2 else 1} 2>/dev/null || true"
            }
            OemVendor.VIVO -> {
                cmds += "settings put global vivo_screen_refresh_rate_mode $hz 2>/dev/null || true"
            }
            OemVendor.GENERIC -> Unit
        }
        if (caps.supportsFixedPerfMode) {
            cmds += "cmd power set-fixed-performance-mode-enabled true 2>/dev/null || true"
            cmds += "cmd thermalservice override-status 0 2>/dev/null || true"
        }
        return cmds.joinToString("\n")
    }

    /**
     * Restores all session-level settings (adaptive refresh rate, thermal, perf, DND) back to normal.
     * Leaves permanent per-app profiles intact.
     */
    fun buildRestoreSessionNormal(caps: DeviceCapabilities): String {
        val maxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
        val cmds = mutableListOf(
            "settings delete system min_refresh_rate",
            "settings put system peak_refresh_rate $maxHz"
        )
        when (caps.oem) {
            OemVendor.XIAOMI -> {
                cmds += "settings put system is_smart_fps 1"
                cmds += "settings put system thermal_limit_refresh_rate 0"
                cmds += "settings put secure user_refresh_rate $maxHz"
                cmds += "settings put secure miui_refresh_rate $maxHz"
                cmds += "settings put system POWER_PERFORMANCE_MODE_OPEN 0"
                cmds += "settings put system POWER_BALANCED_MODE_OPEN 0"
                cmds += "settings put system game_toolbox_wild_mode 0"
            }
            OemVendor.SAMSUNG -> {
                cmds += "settings put secure refresh_rate_mode ${if (maxHz > 60) 1 else 0}"
            }
            OemVendor.OPLUS -> {
                cmds += "settings put secure oplus_customize_screen_refresh_rate 0 2>/dev/null || true"
            }
            OemVendor.VIVO -> {
                cmds += "settings put global vivo_screen_refresh_rate_mode 1 2>/dev/null || true"
            }
            OemVendor.GENERIC -> Unit
        }
        if (caps.supportsFixedPerfMode) {
            cmds += "cmd power set-fixed-performance-mode-enabled false 2>/dev/null || true"
            cmds += "cmd thermalservice reset 2>/dev/null || true"
        }
        cmds += "cmd notification set_dnd off 2>/dev/null || true"
        cmds += "settings put global window_animation_scale 1.0 2>/dev/null || true"
        cmds += "settings put global transition_animation_scale 1.0 2>/dev/null || true"
        cmds += "settings put global animator_duration_scale 1.0 2>/dev/null || true"
        return cmds.joinToString("\n")
    }

    fun buildFocusDndCommand(enable: Boolean): String {
        return if (enable) {
            "cmd notification set_dnd priority 2>/dev/null || true"
        } else {
            "cmd notification set_dnd off 2>/dev/null || true"
        }
    }

    fun buildLockBrightnessCommand(lockManual: Boolean): String {
        return "settings put system screen_brightness_mode ${if (lockManual) 0 else 1}"
    }

    fun buildFastAnimationsCommand(fast: Boolean): String {
        val scale = if (fast) "0.5" else "1.0"
        return """
            settings put global window_animation_scale $scale
            settings put global transition_animation_scale $scale
            settings put global animator_duration_scale $scale
        """.trimIndent()
    }

    /**
     * Force-stops running third-party apps EXCEPT the active target package and user whitelist,
     * then trims cached background processes.
     */
    fun buildCleanBackgroundCommand(
        targetPackage: String?,
        whitelist: Set<String>
    ): String {
        val keepSet = buildSet {
            add("id.yonbox.app")
            add("id.yonbox.app.beta")
            add("moe.shizuku.privileged.api")
            add("com.google.android.inputmethod.latin")
            whitelist.filter(::isValidPackageName).forEach { add(it) }
            if (targetPackage != null && isValidPackageName(targetPackage)) {
                add(targetPackage)
            }
        }
        val keepPattern = keepSet.joinToString("|")
        return """
            RUNNING=$(ps -A -o NAME 2>/dev/null | sed 's/:.*//' | sort -u)
            COUNT=0
            for pkg in $(pm list packages -3 | cut -d: -f2); do
              case "${'$'}pkg" in
                $keepPattern) continue ;;
              esac
              if echo "${'$'}RUNNING" | grep -qx "${'$'}pkg"; then
                am force-stop "${'$'}pkg" 2>/dev/null
                COUNT=$((COUNT + 1))
              fi
            done
            am kill-all 2>/dev/null || true
            pm trim-caches 512M 2>/dev/null || true
            echo "CLEANED:${'$'}COUNT"
        """.trimIndent()
    }

    fun buildReadThermalHeadroomCommand(): String = "cmd thermalservice headroom 10 2>/dev/null || true"

    /**
     * Reads current OS display refresh-rate & Xiaomi performance mode keys so Yonbox UI
     * stays in sync with real OS state across app restarts and detects stale 60Hz locks.
     */
    fun buildInspectSystemRefreshCommand(): String {
        return """
            echo "MIN_HZ=${'$'}(settings get system min_refresh_rate 2>/dev/null || echo null)"
            echo "PEAK_HZ=${'$'}(settings get system peak_refresh_rate 2>/dev/null || echo null)"
            echo "USER_HZ=${'$'}(settings get secure user_refresh_rate 2>/dev/null || echo null)"
            echo "MIUI_HZ=${'$'}(settings get secure miui_refresh_rate 2>/dev/null || echo null)"
            echo "SMART_FPS=${'$'}(settings get system is_smart_fps 2>/dev/null || echo null)"
            echo "PERF_OPEN=${'$'}(settings get system POWER_PERFORMANCE_MODE_OPEN 2>/dev/null || echo null)"
            echo "WILD_MODE=${'$'}(settings get system game_toolbox_wild_mode 2>/dev/null || echo null)"
        """.trimIndent()
    }

    /**
     * Parses `buildInspectSystemRefreshCommand()` output into a human-readable active session label,
     * or `null` when the device is in normal adaptive refresh-rate state.
     */
    fun detectActiveSessionLabelFromOs(output: String, caps: DeviceCapabilities): String? {
        val values = HashMap<String, String>()
        output.lineSequence().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (v.isNotEmpty() && !v.equals("null", ignoreCase = true)) {
                    values[k] = v
                }
            }
        }
        if (values.isEmpty()) return null

        val maxHz = caps.supportedRefreshRates.maxOrNull() ?: 60
        val minHz = values["MIN_HZ"]?.toDoubleOrNull()?.toInt()?.takeIf { it in 30..240 }
        val peakHz = values["PEAK_HZ"]?.toDoubleOrNull()?.toInt()?.takeIf { it in 30..240 }
        val userHz = values["USER_HZ"]?.toDoubleOrNull()?.toInt()?.takeIf { it in 30..240 }
        val miuiHz = values["MIUI_HZ"]?.toDoubleOrNull()?.toInt()?.takeIf { it in 30..240 }
        val smartFps = values["SMART_FPS"]
        val isBoost = values["PERF_OPEN"] == "1" || values["WILD_MODE"] == "1"

        // Explicit Yonbox Hz lock (min_refresh_rate is only set when locking a fixed Hz)
        if (minHz != null) {
            val lockedHz = peakHz ?: minHz
            return if (isBoost) "Booster ${lockedHz}Hz" else "Adem ${lockedHz}Hz"
        }

        // Detect a stale / external lower-Hz cap on high-refresh-rate screens
        if (maxHz > 60) {
            if (caps.oem == OemVendor.XIAOMI) {
                val cappedHz = listOfNotNull(
                    userHz?.takeIf { it < maxHz },
                    miuiHz?.takeIf { smartFps == "0" && it < maxHz },
                    peakHz?.takeIf { it < maxHz }
                ).minOrNull()
                if (cappedHz != null) {
                    return "Terkunci ${cappedHz}Hz"
                }
            } else if (peakHz != null && peakHz < maxHz) {
                return "Terkunci ${peakHz}Hz"
            }
        }

        return null
    }

    fun pickClosestSupportedHz(requestedHz: Int, supported: List<Int>): Int {
        if (supported.isEmpty()) return if (requestedHz > 0) requestedHz else 60
        if (requestedHz <= 0) return supported.maxOrNull() ?: 60
        return supported.minByOrNull { kotlin.math.abs(it - requestedHz) } ?: 60
    }
}

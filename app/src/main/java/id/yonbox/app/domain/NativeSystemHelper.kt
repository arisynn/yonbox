package id.yonbox.app.domain

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import kotlin.math.abs
import kotlin.math.roundToInt

data class BatteryPowerMetrics(
    val currentMa: Int = 0,
    val voltageMv: Int = 0,
    val powerWatts: Float = 0f
)

/**
 * Pure Android-API system utilities that work 100% WITHOUT ADB or Shizuku.
 * Provides DND, brightness lock & presets, screen timeout, audio controls,
 * touch feedback mute, live power/RAM telemetry, overlay permission check,
 * and quick system settings shortcuts.
 */
object NativeSystemHelper {

    fun isDndEnabled(context: Context): Boolean {
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            val filter = nm.currentInterruptionFilter
            filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }.getOrDefault(false)
    }

    fun hasDndPolicyAccess(context: Context): Boolean {
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            nm.isNotificationPolicyAccessGranted
        }.getOrDefault(false)
    }

    fun setFocusDndNative(context: Context, enable: Boolean): ActionOutcome {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return ActionOutcome(false, "Layanan notifikasi tidak tersedia.")

        if (!nm.isNotificationPolicyAccessGranted) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
            return ActionOutcome(
                false,
                "Izinkan akses Jangan Ganggu (DND) untuk Yonbox, lalu ketuk Focus DND lagi."
            )
        }

        val target = if (enable) {
            NotificationManager.INTERRUPTION_FILTER_ALARMS
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        return runCatching {
            nm.setInterruptionFilter(target)
            ActionOutcome(
                true,
                if (enable) "Focus DND aktif." else "Focus DND dimatikan."
            )
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengubah status Focus DND.")
        }
    }

    fun isBrightnessLockedManual(context: Context): Boolean {
        return runCatching {
            val mode = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            )
            mode == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        }.getOrDefault(false)
    }

    fun canWriteSystemSettings(context: Context): Boolean {
        return runCatching { Settings.System.canWrite(context) }.getOrDefault(false)
    }

    private fun requestWriteSettingsPermission(context: Context, reason: String): ActionOutcome {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
        return ActionOutcome(false, "Izinkan 'Ubah pengaturan sistem' untuk Yonbox agar bisa $reason.")
    }

    fun setLockBrightnessNative(context: Context, lockManual: Boolean): ActionOutcome {
        if (!Settings.System.canWrite(context)) {
            return requestWriteSettingsPermission(context, "mengatur kecerahan layar")
        }

        val targetMode = if (lockManual) {
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        } else {
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                targetMode
            )
            ActionOutcome(
                true,
                if (lockManual) "Kecerahan dikunci manual." else "Auto-Brightness diaktifkan kembali."
            )
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengubah mode kecerahan.")
        }
    }

    fun brightnessPercentToSystemValue(percent: Int): Int {
        val clamped = percent.coerceIn(5, 100)
        return ((clamped / 100f) * 255f).roundToInt().coerceIn(12, 255)
    }

    fun systemValueToBrightnessPercent(value: Int): Int {
        return ((value.coerceIn(0, 255) / 255f) * 100f).roundToInt().coerceIn(1, 100)
    }

    fun getBrightnessPercent(context: Context): Int {
        return runCatching {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            systemValueToBrightnessPercent(raw)
        }.getOrDefault(50)
    }

    fun setBrightnessPercentNative(context: Context, percent: Int): ActionOutcome {
        if (!Settings.System.canWrite(context)) {
            return requestWriteSettingsPermission(context, "mengatur tingkat kecerahan")
        }
        val clamped = percent.coerceIn(5, 100)
        val raw = brightnessPercentToSystemValue(clamped)
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                raw
            )
            ActionOutcome(true, "Kecerahan layar diset ke $clamped%.")
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengatur kecerahan layar.")
        }
    }

    fun getScreenTimeoutMs(context: Context): Int {
        return runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        }.getOrDefault(60_000)
    }

    fun setScreenTimeoutNative(context: Context, timeoutMs: Int): ActionOutcome {
        if (!Settings.System.canWrite(context)) {
            return requestWriteSettingsPermission(context, "mengatur waktu layar mati")
        }
        val clamped = timeoutMs.coerceIn(15_000, 1_800_000)
        val label = when {
            clamped >= 60_000 -> "${clamped / 60_000} menit"
            else -> "${clamped / 1000} detik"
        }
        return runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, clamped)
            ActionOutcome(true, "Timeout layar diset ke $label.")
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengubah timeout layar.")
        }
    }

    fun isTouchFeedbackMuted(context: Context): Boolean {
        return runCatching {
            val haptic = Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
            val sound = Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1)
            haptic == 0 && sound == 0
        }.getOrDefault(false)
    }

    fun setTouchFeedbackMutedNative(context: Context, muted: Boolean): ActionOutcome {
        if (!Settings.System.canWrite(context)) {
            return requestWriteSettingsPermission(context, "mengatur getar & suara sentuhan")
        }
        val flag = if (muted) 0 else 1
        return runCatching {
            Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, flag)
            Settings.System.putInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, flag)
            ActionOutcome(
                true,
                if (muted) "Getar & suara sentuhan dimatikan." else "Getar & suara sentuhan dinyalakan."
            )
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengubah umpan balik sentuhan.")
        }
    }

    fun getMediaVolumePercent(context: Context): Int {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 50
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            ((cur * 100f) / max).roundToInt().coerceIn(0, 100)
        }.getOrDefault(50)
    }

    fun setMediaVolumePercentNative(context: Context, percent: Int): ActionOutcome {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionOutcome(false, "Layanan audio tidak tersedia.")
        val clamped = percent.coerceIn(0, 100)
        return runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            ActionOutcome(true, "Volume media diset ke $clamped%.")
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengatur volume media.")
        }
    }

    fun isRingerMuted(context: Context): Boolean {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
            am.ringerMode != AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
    }

    fun setRingerMutedNative(context: Context, mute: Boolean): ActionOutcome {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionOutcome(false, "Layanan audio tidak tersedia.")
        return runCatching {
            if (mute) {
                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                ActionOutcome(true, "Dering & notifikasi disenyapkan (media tetap aktif).")
            } else {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                ActionOutcome(true, "Mode dering dikembalikan ke normal.")
            }
        }.getOrElse {
            ActionOutcome(false, "Perlu izin Jangan Ganggu (DND) untuk mengubah mode dering.")
        }
    }

    fun normalizeCurrentMa(rawCurrentNow: Int): Int {
        if (rawCurrentNow == Int.MIN_VALUE || rawCurrentNow == 0) return 0
        val magnitude = abs(rawCurrentNow)
        return if (magnitude > 20_000) (magnitude / 1000f).roundToInt() else magnitude
    }

    fun computePowerWatts(currentMa: Int, voltageMv: Int): Float {
        if (currentMa <= 0 || voltageMv <= 0) return 0f
        return (currentMa / 1000f) * (voltageMv / 1000f)
    }

    fun readBatteryPowerMetrics(context: Context, voltageMv: Int): BatteryPowerMetrics {
        return runCatching {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val rawNow = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
            val ma = normalizeCurrentMa(rawNow)
            val watts = computePowerWatts(ma, voltageMv)
            BatteryPowerMetrics(currentMa = ma, voltageMv = voltageMv, powerWatts = watts)
        }.getOrDefault(BatteryPowerMetrics(voltageMv = voltageMv))
    }

    fun readMemoryGb(context: Context): Pair<Float, Float> {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0f to 0f
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val gb = 1024f * 1024f * 1024f
            (info.availMem / gb) to (info.totalMem / gb)
        }.getOrDefault(0f to 0f)
    }

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        } else true
    }

    fun openOverlayPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                )
            }
        }
    }

    fun openDisplaySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    fun openDeveloperOptions(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    fun openAppDetailsSettings(context: Context, packageName: String) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            )
        }
    }

    /**
     * Reads thermal headroom natively via Android 11+ PowerManager API (no ADB required!).
     */
    fun readThermalHeadroomNative(context: Context): Float? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return null
            val value = pm.getThermalHeadroom(10)
            if (value.isNaN() || value.isInfinite() || value < 0f) null else value
        }.getOrNull()
    }
}

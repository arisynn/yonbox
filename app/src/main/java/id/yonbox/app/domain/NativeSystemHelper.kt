package id.yonbox.app.domain

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/**
 * Pure Android-API system utilities that work 100% WITHOUT ADB or Shizuku.
 * Used as the Standard-mode implementation (and graceful fallback) for DND,
 * auto-brightness lock, and thermal headroom reading.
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
                if (enable) "Focus DND aktif (Tanpa ADB)." else "Focus DND dimatikan."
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

    fun setLockBrightnessNative(context: Context, lockManual: Boolean): ActionOutcome {
        if (!Settings.System.canWrite(context)) {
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
            return ActionOutcome(
                false,
                "Izinkan 'Ubah pengaturan sistem' untuk Yonbox agar bisa mengunci kecerahan tanpa ADB."
            )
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
                if (lockManual) {
                    "Kecerahan dikunci manual (Tanpa ADB)."
                } else {
                    "Auto-Brightness diaktifkan kembali."
                }
            )
        }.getOrElse { err ->
            ActionOutcome(false, err.message ?: "Gagal mengubah mode kecerahan.")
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

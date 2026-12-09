package id.yonbox.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import id.yonbox.app.BuildConfig
import id.yonbox.app.MainActivity
import id.yonbox.app.R
import id.yonbox.app.YonboxApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object SessionNotificationHelper {
    private const val CHANNEL_ID = "yonbox_session_controls"
    private const val NOTIFICATION_ID = 9021

    const val ACTION_COOL_120 = "${BuildConfig.APPLICATION_ID}.ACTION_COOL_120"
    const val ACTION_CLEAN_BG = "${BuildConfig.APPLICATION_ID}.ACTION_CLEAN_BG"
    const val ACTION_RESTORE_NORMAL = "${BuildConfig.APPLICATION_ID}.ACTION_RESTORE_NORMAL"
    const val EXTRA_TARGET_PKG = "target_pkg"

    fun showActiveSession(
        context: Context,
        titleLabel: String,
        targetPackage: String?,
        scaleLabel: String,
        fpsLabel: String
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val coolIntent = actionPendingIntent(context, ACTION_COOL_120, 1, targetPackage)
        val cleanIntent = actionPendingIntent(context, ACTION_CLEAN_BG, 2, targetPackage)
        val restoreIntent = actionPendingIntent(context, ACTION_RESTORE_NORMAL, 3, targetPackage)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_yonbox)
            .setContentTitle(titleLabel)
            .setContentText("$fpsLabel aktif · Ketuk Selesai untuk pulihkan")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(0, "Adem", coolIntent)
            .addAction(0, "Bersihkan", cleanIntent)
            .addAction(0, "Selesai", restoreIntent)
            .build()

        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }

    fun dismiss(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching { nm.cancel(NOTIFICATION_ID) }
    }

    private fun actionPendingIntent(
        context: Context,
        action: String,
        reqCode: Int,
        targetPackage: String?
    ): PendingIntent {
        val intent = Intent(context, SessionActionReceiver::class.java).apply {
            this.action = action
            if (targetPackage != null) putExtra(EXTRA_TARGET_PKG, targetPackage)
        }
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Yonbox Kontrol Sesi",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Kontrol cepat Yonbox saat sedang bermain"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }
}

class SessionActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? YonboxApp ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val targetPkg = intent.getStringExtra(SessionNotificationHelper.EXTRA_TARGET_PKG)

        scope.launch {
            try {
                val outcome = when (intent.action) {
                    SessionNotificationHelper.ACTION_COOL_120 -> {
                        val maxHz = app.controller.capabilities.supportedRefreshRates.maxOrNull() ?: 60
                        app.controller.setSessionCoolHz(maxHz)
                    }
                    SessionNotificationHelper.ACTION_CLEAN_BG -> app.controller.cleanBackground(targetPkg)
                    SessionNotificationHelper.ACTION_RESTORE_NORMAL -> app.controller.restoreSessionNormal()
                    else -> null
                }
                if (outcome != null) {
                    CoroutineScope(Dispatchers.Main).launch {
                        Toast.makeText(context.applicationContext, outcome.message, Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

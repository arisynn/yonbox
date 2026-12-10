package id.yonbox.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import id.yonbox.app.BuildConfig
import id.yonbox.app.MainActivity
import id.yonbox.app.R
import id.yonbox.app.YonboxApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Shizuku-style Foreground Pairing Service:
 * Listens for Android Wireless Debugging mDNS pairing broadcasts (`_adb-tls-pairing._tcp`)
 * while the user is in Developer Options, and pops an inline RemoteInput notification
 * so the 6-digit pairing code can be typed straight from the notification shade!
 */
class PairingNotificationService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopPairingGracefully()
            return START_NOT_STICKY
        }

        val app = applicationContext as? YonboxApp ?: run {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel(this)
        val initialNotif = buildSearchingNotification(this)
        startForegroundCompat(initialNotif)

        app.wirelessAdbExecutor.restartPairingDiscovery()

        collectorJob?.cancel()
        collectorJob = scope.launch {
            app.wirelessAdbExecutor.discoveredPairing.collectLatest { service ->
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return@collectLatest
                if (service != null) {
                    nm.notify(NOTIF_ID, buildEnterCodeNotification(this@PairingNotificationService, service.host, service.port, null))
                } else {
                    nm.notify(NOTIF_ID, buildSearchingNotification(this@PairingNotificationService))
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) {
        stopPairingGracefully()
    }

    override fun onDestroy() {
        collectorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun stopPairingGracefully() {
        collectorJob?.cancel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "yonbox_pairing_channel"
        const val NOTIF_ID = 9055
        const val KEY_PAIRING_CODE = "yonbox_pairing_code"
        const val ACTION_SUBMIT_CODE = "${BuildConfig.APPLICATION_ID}.ACTION_PAIRING_SUBMIT"
        const val ACTION_STOP = "${BuildConfig.APPLICATION_ID}.ACTION_PAIRING_STOP"
        const val EXTRA_HOST = "pair_host"
        const val EXTRA_PORT = "pair_port"

        fun start(context: Context) {
            val intent = Intent(context, PairingNotificationService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PairingNotificationService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Yonbox Pairing Langsung",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifikasi input kode pairing 6 digit langsung dari panel notifikasi"
                }
                nm.createNotificationChannel(channel)
            }
        }

        fun buildSearchingNotification(context: Context): Notification {
            val stopIntent = PendingIntent.getService(
                context,
                10,
                Intent(context, PairingNotificationService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_yonbox)
                .setContentTitle("Menunggu kode pairing")
                .setContentText("Buka Wireless Debugging → Pasangkan dengan kode")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "Buka Opsi Pengembang → Wireless Debugging → Pasangkan dengan kode. Kolom input 6 digit akan muncul otomatis di sini."
                    )
                )
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(0, "Batal", stopIntent)
                .build()
        }

        fun buildEnterCodeNotification(
            context: Context,
            host: String,
            port: Int,
            errorHint: String?
        ): Notification {
            val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE)
                .setLabel("Masukkan 6 digit kode pairing")
                .build()

            val replyIntent = Intent(context, PairingReplyReceiver::class.java).apply {
                action = ACTION_SUBMIT_CODE
                putExtra(EXTRA_HOST, host)
                putExtra(EXTRA_PORT, port)
            }
            val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val replyPendingIntent = PendingIntent.getBroadcast(context, 11, replyIntent, replyFlags)

            val replyAction = NotificationCompat.Action.Builder(
                0,
                "Input Kode",
                replyPendingIntent
            )
                .addRemoteInput(remoteInput)
                .setAllowGeneratedReplies(false)
                .build()

            val stopIntent = PendingIntent.getService(
                context,
                12,
                Intent(context, PairingNotificationService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val body = errorHint ?: "Ketuk Input Kode di bawah lalu ketik 6 digit angka."

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_yonbox)
                .setContentTitle("Masukkan kode pairing")
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(replyAction)
                .addAction(0, "Batal", stopIntent)
                .build()
        }

        fun buildResultNotification(context: Context, title: String, text: String): Notification {
            val openApp = PendingIntent.getActivity(
                context,
                13,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notif_yonbox)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(openApp)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        }
    }
}

class PairingReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != PairingNotificationService.ACTION_SUBMIT_CODE) return
        val app = context.applicationContext as? YonboxApp ?: return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val rawCode = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(PairingNotificationService.KEY_PAIRING_CODE)
            ?.toString()
            ?.filter(Char::isDigit)
            .orEmpty()

        val host = intent.getStringExtra(PairingNotificationService.EXTRA_HOST) ?: "127.0.0.1"
        val port = intent.getIntExtra(PairingNotificationService.EXTRA_PORT, -1)

        if (rawCode.length != 6 || port <= 0) {
            nm.notify(
                PairingNotificationService.NOTIF_ID,
                PairingNotificationService.buildEnterCodeNotification(
                    context,
                    host,
                    port.coerceAtLeast(1),
                    "Kode harus 6 digit angka. Coba ketik ulang kode dari Wireless Debugging."
                )
            )
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                nm.notify(
                    PairingNotificationService.NOTIF_ID,
                    PairingNotificationService.buildResultNotification(
                        context,
                        "Menghubungkan Yonbox...",
                        "Memeriksa kode pairing..."
                    )
                )
                val (paired, pairMsg) = app.wirelessAdbExecutor.pair(host, port, rawCode)
                if (paired) {
                    delay(600)
                    val (connected, _) = app.wirelessAdbExecutor.autoConnect()
                    if (connected) {
                        app.repository.setBackendPreference(id.yonbox.app.shell.BackendPreference.WIRELESS_ADB)
                        app.hybridExecutor.setPreference(id.yonbox.app.shell.BackendPreference.WIRELESS_ADB)
                    }
                    PairingNotificationService.stop(context)
                    delay(200)
                    nm.notify(
                        PairingNotificationService.NOTIF_ID + 1,
                        PairingNotificationService.buildResultNotification(
                            context,
                            if (connected) "Yonbox Terhubung" else "Pairing Berhasil",
                            if (connected) "Siap dipakai — ketuk untuk buka Yonbox." else "Buka Yonbox lalu ketuk Hubungkan."
                        )
                    )
                } else {
                    nm.notify(
                        PairingNotificationService.NOTIF_ID,
                        PairingNotificationService.buildEnterCodeNotification(
                            context,
                            host,
                            port,
                            "Kode salah atau kedaluwarsa ($pairMsg). Coba lagi."
                        )
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

package vn.tideus.remote.host

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

class HostStreamService : Service() {
    private var rtc: HostRtc? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TideusRemote:HostCpu").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent == null) return START_NOT_STICKY
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val server = intent.getStringExtra(EXTRA_SERVER) ?: BuildConfig.SIGNALING_URL
        val deviceId = intent.getStringExtra(EXTRA_DEVICE_ID).orEmpty()
        val token = intent.getStringExtra(EXTRA_TOKEN).orEmpty()
        if (resultCode != Activity.RESULT_OK || data == null || deviceId.isBlank() || token.isBlank()) {
            stopSelf(); return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        rtc?.stop()
        rtc = HostRtc(this, data, server, deviceId, token) { message -> sendStatus(message) }
        rtc?.start()
        sendStatus("Host đang chạy nền · Chờ Controller kết nối")
        return START_NOT_STICKY
    }

    private fun sendStatus(message: String) {
        sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, message))
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun buildNotification(status: String = "Host sẽ tiếp tục chạy khi thoát giao diện"): Notification {
        val channelId = "tideus_remote_host"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Tideus Remote Host", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val openPending = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), piFlags)
        val stopPending = PendingIntent.getService(this, 11,
            Intent(this, HostStreamService::class.java).setAction(ACTION_STOP), piFlags)
        return Notification.Builder(this, channelId)
            .setContentTitle("Tideus Remote Host đang chạy")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Dừng Host", stopPending)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        rtc?.stop(); rtc = null
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        wakeLock = null
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground service active when the user dismisses the app task.
        super.onTaskRemoved(rootIntent)
    }

    companion object {
        const val ACTION_STATUS = "vn.tideus.remote.host.STATUS"
        const val ACTION_STOP = "vn.tideus.remote.host.STOP"
        const val EXTRA_STATUS = "status"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_SERVER = "server"
        const val EXTRA_DEVICE_ID = "device_id"
        const val EXTRA_TOKEN = "token"
        private const val NOTIFICATION_ID = 205
    }
}
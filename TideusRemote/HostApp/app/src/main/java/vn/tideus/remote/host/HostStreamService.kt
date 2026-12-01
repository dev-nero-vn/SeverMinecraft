package vn.tideus.remote.host

import android.app.*
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

class HostStreamService : Service() {
    private var rtc: HostRtc? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        val server = intent.getStringExtra(EXTRA_SERVER) ?: ""
        if (resultCode != Activity.RESULT_OK || data == null) { stopSelf(); return START_NOT_STICKY }
        startForeground(NOTIFICATION_ID, buildNotification())
        rtc?.stop()
        rtc = HostRtc(this, data, server) { room ->
            getSharedPreferences("host", Context.MODE_PRIVATE).edit().putString("last_room", room).apply()
            sendBroadcast(Intent(ACTION_ROOM).setPackage(packageName).putExtra(EXTRA_ROOM, room))
        }
        rtc?.start()
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val channelId = "tideus_remote_session"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Tideus Remote đang chia sẻ", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val stopIntent = Intent(this, HostStreamService::class.java).setAction(ACTION_STOP)
        val immutableFlag = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        val pending = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or immutableFlag)
        return Notification.Builder(this, channelId)
            .setContentTitle("Tideus Remote đang hoạt động")
            .setContentText("Màn hình đang được chia sẻ. Chạm Dừng để kết thúc.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .addAction(android.R.drawable.ic_media_pause, "Dừng", pending)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        rtc?.stop(); rtc = null
        getSharedPreferences("host", Context.MODE_PRIVATE).edit().remove("last_room").apply()
        super.onDestroy()
    }

    companion object {
        const val ACTION_ROOM = "vn.tideus.remote.host.ROOM"
        const val ACTION_STOP = "vn.tideus.remote.host.STOP"
        const val EXTRA_ROOM = "room"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_SERVER = "server"
        private const val NOTIFICATION_ID = 205
    }

    override fun onTaskRemoved(rootIntent: Intent?) { stopSelf(); super.onTaskRemoved(rootIntent) }
}

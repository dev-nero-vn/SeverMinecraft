package vn.tideus.remote.host

import android.app.*
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import java.util.concurrent.Executors

class HostStreamService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var rtc: HostRtc? = null
    @Volatile private var stopping = false
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopping = true
            stopSelf(startId)
            return START_NOT_STICKY
        }

        // Enter foreground immediately. Screen-capture/WebRTC initialization can take time.
        try {
            startForeground(NOTIFICATION_ID, buildNotification("Đang chuẩn bị chia sẻ màn hình…"))
        } catch (error: Throwable) {
            sendStatus("Không thể tạo thông báo dịch vụ: ${error.message ?: error.javaClass.simpleName}")
            stopSelf(startId)
            return START_NOT_STICKY
        }

        acquireWakeLock()

        if (intent == null) {
            failStart(startId, "Thiếu dữ liệu khởi tạo Host.")
            return START_NOT_STICKY
        }

        @Suppress("DEPRECATION")
        val data = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val server = intent.getStringExtra(EXTRA_SERVER) ?: BuildConfig.SIGNALING_URL
        val deviceId = intent.getStringExtra(EXTRA_DEVICE_ID).orEmpty()
        val token = intent.getStringExtra(EXTRA_TOKEN).orEmpty()

        if (resultCode != Activity.RESULT_OK || data == null || deviceId.isBlank() || token.isBlank()) {
            failStart(startId, "Chưa nhận được quyền chia sẻ màn hình. Hãy bật Host lại và xác nhận hộp thoại Android.")
            return START_NOT_STICKY
        }

        stopping = false
        sendStatus("Đang khởi tạo bộ truyền màn hình…")

        // Keep native WebRTC creation and MediaProjection capture off Android's main thread.
        worker.execute {
            var newRtc: HostRtc? = null
            try {
                newRtc = HostRtc(this, data, server, deviceId, token) { message -> sendStatus(message) }
                if (stopping) {
                    newRtc.stop()
                    return@execute
                }
                val previous = rtc
                rtc = newRtc
                previous?.stop()
                newRtc.start()
                sendStatus("Host đang chạy · Chờ Controller kết nối")
            } catch (error: Throwable) {
                try { newRtc?.stop() } catch (_: Throwable) {}
                val reason = error.message ?: error.javaClass.simpleName
                releaseWakeLock()
                sendStatus("Host không khởi động được: $reason")
                mainHandler.post {
                    stopForeground(true)
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock?.isHeld == true) return
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TideusRemote:HostCpu").apply {
                setReferenceCounted(false)
                // Keep CPU/network callbacks alive while the user explicitly keeps Host enabled.
                // Battery usage is higher; the notification provides a visible Stop action.
                acquire()
            }
        } catch (error: Throwable) {
            sendStatus("Không bật được WakeLock: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun releaseWakeLock() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Throwable) {}
        wakeLock = null
    }

    private fun failStart(startId: Int, message: String) {
        releaseWakeLock()
        sendStatus(message)
        mainHandler.post {
            stopForeground(true)
            stopSelf(startId)
        }
    }

    private fun sendStatus(message: String) {
        try {
            sendBroadcast(Intent(ACTION_STATUS).setPackage(packageName).putExtra(EXTRA_STATUS, message))
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, buildNotification(message))
        } catch (_: Throwable) {
            // Status reporting must not crash the foreground streaming service.
        }
    }

    private fun buildNotification(status: String = "Host đang chờ Controller"): Notification {
        val channelId = "tideus_remote_host"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(channelId, "Tideus Remote Host", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val openPending = PendingIntent.getActivity(this, 10, Intent(this, MainActivity::class.java), piFlags)
        val stopPending = PendingIntent.getService(
            this, 11, Intent(this, HostStreamService::class.java).setAction(ACTION_STOP), piFlags
        )
        return Notification.Builder(this, channelId)
            .setContentTitle("Tideus Remote Host")
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Dừng Host", stopPending)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        stopping = true
        val active = rtc
        rtc = null
        try {
            worker.execute { try { active?.stop() } catch (_: Throwable) {} }
        } catch (_: Throwable) {
            try { active?.stop() } catch (_: Throwable) {}
        }
        worker.shutdown()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground service alive when the user dismisses the app task.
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
        @Volatile var running: Boolean = false
            private set

        fun isServiceRunning(context: android.content.Context): Boolean {
            if (running) return true
            val manager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            @Suppress("DEPRECATION")
            return manager.getRunningServices(Int.MAX_VALUE).any {
                it.service.className == HostStreamService::class.java.name
            }
        }
    }
}

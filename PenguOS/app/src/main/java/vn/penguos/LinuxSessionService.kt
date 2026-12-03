package vn.penguos

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import vn.penguos.runtime.EnvironmentState
import vn.penguos.runtime.LinuxEnvironmentStore
import vn.penguos.runtime.ProotRuntime
import java.util.concurrent.ConcurrentHashMap

class LinuxSessionService : Service() {
    companion object {
        const val ACTION_ENSURE_FOREGROUND = "vn.penguos.action.ENSURE_FOREGROUND"
        const val ACTION_STOP_ALL = "vn.penguos.action.STOP_ALL"
        const val ACTION_SESSION_CHANGED = "vn.penguos.action.SESSION_CHANGED"

        private const val CHANNEL_ID = "penguos_linux_sessions"
        private const val NOTIFICATION_ID = 4107
    }

    inner class LocalBinder : Binder() {
        fun service(): LinuxSessionService = this@LinuxSessionService
    }

    private val binder = LocalBinder()
    private lateinit var store: LinuxEnvironmentStore
    private lateinit var runtime: ProotRuntime
    private val activeLabels = ConcurrentHashMap<String, String>()
    private val stoppingIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var stopAllRequested = false
    @Volatile private var foregroundActive = false

    override fun onCreate() {
        super.onCreate()
        store = LinuxEnvironmentStore(this)
        runtime = ProotRuntime(this)

        // This runs once per service-process lifetime, not every time the Activity is recreated.
        store.markRecoveredAfterProcessDeath()

        runtime.onProcessExit = { environmentId, exitCode ->
            val message = if (exitCode == 0) null else "Linux shell thoát với mã " + exitCode
            runCatching {
                store.update(
                    environmentId,
                    EnvironmentState.STOPPED,
                    lastExitCode = exitCode,
                    lastError = message
                )
            }
            activeLabels.remove(environmentId)
            stoppingIds.remove(environmentId)
            if (runtime.runningCount() == 0) stopAllRequested = false
            sendBroadcast(
                Intent(ACTION_SESSION_CHANGED)
                    .setPackage(packageName)
                    .putExtra("environment_id", environmentId)
                    .putExtra("exit_code", exitCode)
            )
            refreshForegroundNotification()
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null && runtime.runningCount() == 0) {
            leaveForeground()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                stopAllSessions()
                return START_NOT_STICKY
            }
            else -> {
                enterForeground()
                return START_STICKY
            }
        }
    }

    fun inspectEngine(): ProotRuntime.EngineStatus = runtime.inspectEngine()

    fun validateRootfs(environmentId: String): String? {
        val environment = store.find(environmentId) ?: return "Không tìm thấy môi trường Linux."
        return runtime.validateRootfs(environment)
    }

    @Synchronized
    fun startEnvironment(environmentId: String): Process {
        enterForeground()

        val environment = store.find(environmentId)
            ?: throw IllegalArgumentException("Không tìm thấy môi trường Linux.")
        val existing = runtime.processFor(environmentId)
        if (existing != null) return existing

        val running = store.list().filter { runtime.processFor(it.id) != null }
        val memory = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
        val concurrentLimit = when {
            memory.totalMem < 6L * 1024L * 1024L * 1024L -> 1
            memory.totalMem < 8L * 1024L * 1024L * 1024L -> 2
            else -> 3
        }
        check(running.size < concurrentLimit) {
            "Thiết bị hiện chỉ được chạy tối đa $concurrentLimit môi trường Linux cùng lúc để hạn chế thiếu RAM và giật."
        }

        runtime.validateRootfs(environment)?.let { throw IllegalStateException(it) }
        store.update(
            environmentId,
            EnvironmentState.STARTING,
            lastStartedAt = System.currentTimeMillis(),
            lastError = null
        )

        try {
            val process = runtime.startCommand(environment, listOf("/bin/bash", "--login"))
            activeLabels[environmentId] = environment.name
            store.update(
                environmentId,
                EnvironmentState.RUNNING,
                lastStartedAt = System.currentTimeMillis(),
                lastError = null
            )
            refreshForegroundNotification()
            return process
        } catch (error: Exception) {
            store.update(environmentId, EnvironmentState.FAILED, lastError = error.message)
            if (runtime.runningCount() == 0) leaveForeground()
            throw error
        }
    }

    @Synchronized
    fun stopEnvironment(environmentId: String) {
        if (runtime.processFor(environmentId) == null) return
        runCatching { store.update(environmentId, EnvironmentState.STOPPING) }
        stoppingIds.add(environmentId)
        runtime.stop(environmentId)
        refreshForegroundNotification()
    }

    fun processFor(environmentId: String): Process? = runtime.processFor(environmentId)

    fun activeEnvironmentNames(): List<String> =
        activeLabels.values.toList().sorted()

    @Synchronized
    fun stopAllSessions() {
        stopAllRequested = true
        store.list().forEach { environment ->
            if (runtime.processFor(environment.id) != null) {
                runCatching { store.update(environment.id, EnvironmentState.STOPPING) }
                stoppingIds.add(environment.id)
                runtime.stop(environment.id, force = true)
            }
        }
        if (runtime.runningCount() == 0) {
            stopAllRequested = false
            stoppingIds.clear()
            activeLabels.clear()
            leaveForeground()
            stopSelf()
        } else {
            refreshForegroundNotification()
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "PenguOS Linux sessions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Thông báo cho các phiên Linux do bạn chủ động chạy."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val names = activeEnvironmentNames()
        val title = when {
            stopAllRequested -> "PenguOS · Đang dừng Linux…"
            stoppingIds.isNotEmpty() -> "PenguOS · Đang dừng phiên"
            names.isEmpty() -> "PenguOS · Linux supervisor"
            else -> "PenguOS · Linux đang chạy"
        }
        val content = if (names.isEmpty()) {
            "Dịch vụ quản lý phiên Linux đang hoạt động."
        } else {
            names.take(2).joinToString(", ") +
                if (names.size > 2) " và " + (names.size - 2) + " môi trường khác" else ""
        }

        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, LinuxSessionService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setContentIntent(openIntent)
            .setOngoing(names.isNotEmpty())
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Dừng Linux", stopIntent)
            .build()
    }

    @Synchronized
    private fun enterForeground() {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundActive = true
    }

    @Synchronized
    private fun refreshForegroundNotification() {
        if (runtime.runningCount() == 0) {
            leaveForeground()
            stopSelf()
            return
        }
        if (!foregroundActive) {
            enterForeground()
            return
        }
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification())
    }

    @Synchronized
    private fun leaveForeground() {
        if (!foregroundActive) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        foregroundActive = false
    }

    override fun onDestroy() {
        // Avoid orphaned guest processes if Android explicitly destroys this supervisor.
        runCatching {
            store.list().forEach { environment ->
                if (runtime.processFor(environment.id) != null) {
                    runtime.stop(environment.id, force = true)
                    runCatching {
                        store.update(
                            environment.id,
                            EnvironmentState.STOPPED,
                            lastError = "Supervisor bị hệ thống dừng."
                        )
                    }
                }
            }
        }
        super.onDestroy()
    }
}

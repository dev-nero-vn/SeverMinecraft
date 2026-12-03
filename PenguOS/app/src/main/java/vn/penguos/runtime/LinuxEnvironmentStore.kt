package vn.penguos.runtime

import android.content.Context
import android.system.Os
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

enum class EnvironmentState {
    CREATED,
    INSTALLING_ROOTFS,
    READY,
    STARTING,
    RUNNING,
    STOPPING,
    STOPPED,
    FAILED
}

data class LinuxEnvironment(
    val id: String,
    val name: String,
    val distroId: String,
    val architecture: String,
    val rootfsPath: String,
    val homePath: String,
    val state: EnvironmentState,
    val createdAt: Long,
    val lastStartedAt: Long,
    val lastExitCode: Int?,
    val lastError: String?
)

class LinuxEnvironmentStore(context: Context) {
    private val root = File(context.filesDir, "linux-environments").apply { mkdirs() }
    private val stateFile = AtomicFile(File(context.filesDir, "penguos-environments.json"))
    private val lock = ReentrantReadWriteLock()

    fun list(): List<LinuxEnvironment> = lock.read {
        readAll().sortedByDescending { it.createdAt }
    }

    fun find(id: String): LinuxEnvironment? = lock.read {
        readAll().firstOrNull { it.id == id }
    }

    fun create(name: String, distroId: String, architecture: String = "aarch64"): LinuxEnvironment = lock.write {
        val safeName = name.trim()
        require(safeName.matches(Regex("[A-Za-z][A-Za-z0-9 ._-]{1,27}"))) {
            "Tên môi trường phải có 2–28 ký tự và bắt đầu bằng chữ."
        }
        require(distroId.matches(Regex("[a-z0-9-]{2,24}"))) { "Mã distro không hợp lệ." }
        require(architecture == "aarch64") { "Bản hiện tại chỉ hỗ trợ ARM64." }
        val rows = readAll()
        require(rows.none { it.name.equals(safeName, ignoreCase = true) }) { "Tên môi trường đã tồn tại." }

        val id = UUID.randomUUID().toString()
        val instanceRoot = File(root, id)
        val rootfs = File(instanceRoot, "rootfs")
        val home = File(instanceRoot, "home")
        check(instanceRoot.mkdirs() && rootfs.mkdirs() && home.mkdirs()) {
            "Không tạo được thư mục môi trường trên bộ nhớ ứng dụng."
        }
        val row = LinuxEnvironment(
            id = id,
            name = safeName,
            distroId = distroId,
            architecture = architecture,
            rootfsPath = rootfs.absolutePath,
            homePath = home.absolutePath,
            state = EnvironmentState.CREATED,
            createdAt = System.currentTimeMillis(),
            lastStartedAt = 0L,
            lastExitCode = null,
            lastError = null
        )
        writeAll(rows + row)
        row
    }

    fun update(
        id: String,
        state: EnvironmentState,
        lastStartedAt: Long? = null,
        lastExitCode: Int? = null,
        lastError: String? = null
    ): LinuxEnvironment = lock.write {
        val rows = readAll()
        val index = rows.indexOfFirst { it.id == id }
        require(index >= 0) { "Không tìm thấy môi trường Linux." }
        val current = rows[index]
        val changed = current.copy(
            state = state,
            lastStartedAt = lastStartedAt ?: current.lastStartedAt,
            lastExitCode = lastExitCode,
            lastError = lastError?.take(500)
        )
        val updated = rows.toMutableList().apply { this[index] = changed }
        writeAll(updated)
        changed
    }

    fun markRecoveredAfterProcessDeath(): List<LinuxEnvironment> = lock.write {
        val rows = readAll()
        var changed = false
        val recovered = rows.map { row ->
            if (row.state == EnvironmentState.RUNNING ||
                row.state == EnvironmentState.STARTING ||
                row.state == EnvironmentState.STOPPING
            ) {
                changed = true
                row.copy(
                    state = EnvironmentState.STOPPED,
                    lastError = "Phiên trước không còn được giám sát sau khi ứng dụng khởi động lại."
                )
            } else row
        }
        if (changed) writeAll(recovered)
        recovered
    }

    fun delete(id: String) = lock.write {
        val rows = readAll()
        val row = rows.firstOrNull { it.id == id } ?: return@write
        require(row.state != EnvironmentState.RUNNING &&
            row.state != EnvironmentState.STARTING &&
            row.state != EnvironmentState.STOPPING
        ) { "Hãy dừng môi trường trước khi xóa." }

        val target = File(root, id).canonicalFile
        require(target.parentFile == root.canonicalFile) { "Đường dẫn môi trường không hợp lệ." }
        deleteTreeWithoutFollowingSymlinks(target)
        writeAll(rows.filterNot { it.id == id })
    }

    private fun deleteTreeWithoutFollowingSymlinks(target: File) {
        if (!target.exists() && !isSymlink(target)) return
        if (isSymlink(target)) {
            check(target.delete() || !isSymlink(target)) { "Không xóa được symlink." }
            return
        }
        if (target.isDirectory) {
            target.listFiles()?.forEach { deleteTreeWithoutFollowingSymlinks(it) }
        }
        check(target.delete() || !target.exists()) { "Không xóa được: ${target.name}" }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            Os.lstat(file.absolutePath)
            Os.readlink(file.absolutePath)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun readAll(): List<LinuxEnvironment> {
        if (!stateFile.baseFile.exists()) return emptyList()
        val input = stateFile.openRead()
        return try {
            val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val array = JSONArray(text)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val state = runCatching {
                        EnvironmentState.valueOf(item.optString("state", "CREATED"))
                    }.getOrDefault(EnvironmentState.FAILED)
                    add(
                        LinuxEnvironment(
                            id = item.getString("id"),
                            name = item.getString("name"),
                            distroId = item.getString("distroId"),
                            architecture = item.optString("architecture", "aarch64"),
                            rootfsPath = item.getString("rootfsPath"),
                            homePath = item.getString("homePath"),
                            state = state,
                            createdAt = item.optLong("createdAt"),
                            lastStartedAt = item.optLong("lastStartedAt"),
                            lastExitCode = if (item.isNull("lastExitCode")) null else item.optInt("lastExitCode"),
                            lastError = if (item.isNull("lastError")) null else item.optString("lastError")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            throw IllegalStateException("Tệp trạng thái PenguOS bị lỗi; dữ liệu gốc được giữ lại.", e)
        }
    }

    private fun writeAll(rows: List<LinuxEnvironment>) {
        val array = JSONArray()
        rows.forEach { row ->
            array.put(
                JSONObject()
                    .put("id", row.id)
                    .put("name", row.name)
                    .put("distroId", row.distroId)
                    .put("architecture", row.architecture)
                    .put("rootfsPath", row.rootfsPath)
                    .put("homePath", row.homePath)
                    .put("state", row.state.name)
                    .put("createdAt", row.createdAt)
                    .put("lastStartedAt", row.lastStartedAt)
                    .put("lastExitCode", row.lastExitCode ?: JSONObject.NULL)
                    .put("lastError", row.lastError ?: JSONObject.NULL)
            )
        }

        var output: java.io.FileOutputStream? = null
        try {
            output = stateFile.startWrite()
            output.write(array.toString().toByteArray(Charsets.UTF_8))
            output.fd.sync()
            stateFile.finishWrite(output)
        } catch (e: Exception) {
            if (output != null) stateFile.failWrite(output)
            throw IllegalStateException("Không lưu được trạng thái môi trường Linux.", e)
        }
    }
}

package vn.penguos.runtime

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class ProotRuntime(context: Context) {
    private val appContext = context.applicationContext
    private val nativeDirectory = File(appContext.applicationInfo.nativeLibraryDir)
    private val cacheDirectory = File(appContext.cacheDir, "penguos-proot").apply { mkdirs() }
    private val sharedDirectory = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "PenguOS-Share")
        .apply { mkdirs() }
    private val runningProcesses = ConcurrentHashMap<String, Process>()

    data class EngineStatus(
        val ready: Boolean,
        val reason: String,
        val executablePath: String,
        val loaderPath: String
    )

    fun inspectEngine(): EngineStatus {
        val executable = File(nativeDirectory, "libproot.so")
        val loader = File(nativeDirectory, "libproot-loader.so")
        val nativeFiles = nativeDirectory.listFiles()?.map { it.name }.orEmpty()
        val hasTalloc = nativeFiles.any { it.startsWith("libtalloc.so") }
        val hasAndroidShmem = nativeFiles.any { it.startsWith("libandroid-shmem.so") }
        val missing = buildList {
            if (!hasTalloc) add("libtalloc.so*")
            if (!hasAndroidShmem) add("libandroid-shmem.so*")
        }
        val reason = when {
            !executable.isFile -> "Thiếu PRoot ARM64 trong APK."
            !loader.isFile -> "Thiếu PRoot ELF loader trong APK."
            !executable.canExecute() -> "PRoot chưa có quyền thực thi trong nativeLibraryDir."
            missing.isNotEmpty() -> "Thiếu thư viện native: ${missing.joinToString()}."
            else -> "PRoot ARM64 đã được đóng gói."
        }
        return EngineStatus(
            ready = executable.isFile && loader.isFile && executable.canExecute() && missing.isEmpty(),
            reason = reason,
            executablePath = executable.absolutePath,
            loaderPath = loader.absolutePath
        )
    }

    fun validateRootfs(environment: LinuxEnvironment): String? {
        val root = File(environment.rootfsPath).canonicalFile
        val base = File(appContext.filesDir, "linux-environments/${environment.id}/rootfs").canonicalFile
        if (root != base) return "Đường dẫn rootfs nằm ngoài vùng dữ liệu của môi trường."
        if (!root.isDirectory) return "Chưa có Linux rootfs."
        if (!File(root, "etc/os-release").isFile) return "Rootfs thiếu /etc/os-release."
        if (!File(root, "bin/sh").exists() && !File(root, "usr/bin/bash").exists()) {
            return "Rootfs không có shell Linux."
        }
        if (!File(environment.homePath).isDirectory) return "Thư mục home không tồn tại."
        return null
    }

    @Synchronized
    fun startCommand(environment: LinuxEnvironment, command: List<String>): Process {
        require(command.isNotEmpty()) { "Lệnh Linux không được để trống." }
        check(runningProcesses[environment.id]?.isAlive != true) {
            "Môi trường này đang có tiến trình được giám sát."
        }

        val engine = inspectEngine()
        check(engine.ready) { engine.reason }
        validateRootfs(environment)?.let { error(it) }

        val root = File(environment.rootfsPath).canonicalPath
        val home = File(environment.homePath).canonicalPath
        val share = sharedDirectory.canonicalPath
        val temp = File(cacheDirectory, environment.id).apply { mkdirs() }.canonicalPath
        val args = mutableListOf(
            engine.executablePath,
            "--link2symlink",
            "-0",
            "-r", root,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "$share:/mnt",
            "-b", "$home:/root",
            "-b", "$temp:/tmp",
            "-w", "/root",
            "/usr/bin/env", "-i",
            "HOME=/root",
            "USER=root",
            "LOGNAME=root",
            "SHELL=/bin/bash",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "LC_ALL=C.UTF-8"
        )
        args.addAll(command)

        val processBuilder = ProcessBuilder(args)
            .redirectErrorStream(true)
        val env = processBuilder.environment()
        env["LD_LIBRARY_PATH"] = nativeDirectory.absolutePath
        env["PROOT_LOADER"] = engine.loaderPath
        env["PROOT_TMP_DIR"] = temp
        env["TMPDIR"] = temp
        env["HOME"] = home
        env["PATH"] = nativeDirectory.absolutePath

        val process = processBuilder.start()
        runningProcesses[environment.id] = process
        Thread({
            try {
                val exitCode = process.waitFor()
                runningProcesses.remove(environment.id, process)
                onProcessExit?.invoke(environment.id, exitCode)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }, "PenguOS-Proot-Wait-${environment.id.take(8)}").apply {
            isDaemon = true
            start()
        }
        return process
    }

    @Synchronized
    fun stop(environmentId: String, force: Boolean = false) {
        val process = runningProcesses[environmentId] ?: return
        if (force) {
            process.destroyForcibly()
        } else {
            process.destroy()
            Thread({
                try {
                    if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                    }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    process.destroyForcibly()
                }
            }, "PenguOS-Proot-Stop").apply {
                isDaemon = true
                start()
            }
        }
        // Keep the process registered until the waitFor monitor observes its real exit.
        // This prevents a second Linux instance from starting while the first is shutting down.
    }

    fun processFor(environmentId: String): Process? =
        runningProcesses[environmentId]?.takeIf { it.isAlive }

    fun runningCount(): Int = runningProcesses.values.count { it.isAlive }

    fun sharedFolder(): File = sharedDirectory

    @Volatile
    var onProcessExit: ((environmentId: String, exitCode: Int) -> Unit)? = null
}

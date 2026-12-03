package vn.penguos.runtime

import android.system.Os
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale

class SafeRootfsExtractor(
    private val maxExpandedBytes: Long = 8L * 1024L * 1024L * 1024L,
    private val maxEntries: Int = 1_000_000
) {
    data class Result(
        val sha256: String,
        val expandedBytes: Long,
        val files: Int,
        val directories: Int,
        val symlinks: Int,
        val hardlinks: Int
    )

    private data class DeferredLink(val path: String, val target: String, val hard: Boolean, val mode: Int)

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).buffered().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun extractXzTar(archive: File, expectedSha256: String, destination: File): Result {
        require(archive.isFile && archive.length() > 0L) { "Tệp rootfs không hợp lệ." }
        val expected = expectedSha256.trim().lowercase(Locale.ROOT)
        require(expected.matches(Regex("[a-f0-9]{64}"))) { "SHA-256 cần đúng 64 ký tự hex." }

        val actual = sha256(archive)
        require(MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            expected.toByteArray(Charsets.US_ASCII)
        )) { "SHA-256 không khớp. Không giải nén rootfs." }

        require(destination.exists() || destination.mkdirs()) {
            "Không tạo được thư mục giải nén."
        }
        require(destination.isDirectory && (destination.list()?.isEmpty() != false)) {
            "Thư mục đích phải trống."
        }

        val root = destination.canonicalFile
        val seen = HashSet<String>()
        val deferred = ArrayList<DeferredLink>()
        val deferredDirectoryModes = ArrayList<Pair<File, Int>>()
        var expanded = 0L
        var entryCount = 0
        var fileCount = 0
        var directoryCount = 0

        try {
            FileInputStream(archive).use { fileInput ->
                BufferedInputStream(fileInput, 128 * 1024).use { buffered ->
                    XZCompressorInputStream(buffered, true).use { xz ->
                        TarArchiveInputStream(xz, "UTF-8").use { tar ->
                            while (true) {
                                val entry = tar.nextTarEntry ?: break
                                entryCount++
                                require(entryCount <= maxEntries) { "Rootfs có quá nhiều mục tệp." }

                                val relative = normalizeEntryName(entry.name)
                                if (relative.isEmpty()) {
                                    require(entry.isDirectory) { "Mục root archive không hợp lệ." }
                                    continue
                                }
                                require(seen.add(relative) || entry.isDirectory) {
                                    "Archive chứa mục trùng đường dẫn: " + relative
                                }

                                val output = safeChild(root, relative)
                                ensureNoSymlinkAncestors(root, output.parentFile ?: root)

                                when {
                                    entry.isDirectory -> {
                                        require(output.exists() || output.mkdirs()) {
                                            "Không tạo được thư mục: " + relative
                                        }
                                        require(output.isDirectory) { "Đường dẫn thư mục bị xung đột: " + relative }
                                        deferredDirectoryModes.add(output to entry.mode)
                                        directoryCount++
                                    }

                                    entry.isSymbolicLink -> {
                                        require(entry.linkName.isNotBlank()) { "Symlink rỗng: " + relative }
                                        validateSymlinkTarget(entry.linkName)
                                        deferred.add(DeferredLink(relative, entry.linkName, false, entry.mode))
                                    }

                                    entry.isLink -> {
                                        val targetName = normalizeEntryName(entry.linkName)
                                        require(targetName.isNotEmpty()) { "Hardlink không hợp lệ: " + relative }
                                        deferred.add(DeferredLink(relative, targetName, true, entry.mode))
                                    }

                                    entry.isFile -> {
                                        require(entry.size >= 0L) { "Kích thước file không hợp lệ: " + relative }
                                        expanded += entry.size
                                        require(expanded <= maxExpandedBytes) {
                                            "Rootfs vượt giới hạn giải nén " + (maxExpandedBytes / (1024L * 1024L)) + " MB."
                                        }
                                        val parent = output.parentFile ?: root
                                        require(parent.mkdirs() || parent.isDirectory) {
                                            "Không tạo được thư mục cha của " + relative
                                        }
                                        ensureNoSymlinkAncestors(root, parent)
                                        require(!output.exists()) { "File đã tồn tại: " + relative }
                                        output.outputStream().buffered(128 * 1024).use { out ->
                                            copyEntry(tar, out, entry.size)
                                        }
                                        setMode(output, fileMode(entry.mode))
                                        fileCount++
                                    }

                                    else -> throw IllegalArgumentException(
                                        "Không hỗ trợ file đặc biệt trong rootfs: " + relative
                                    )
                                }
                            }
                        }
                    }
                }
            }

            var symlinks = 0
            var hardlinks = 0

            // Create links after ordinary files so archive links cannot redirect a later file write.
            deferred.filterNot { it.hard }.forEach { link ->
                val output = safeChild(root, link.path)
                ensureNoSymlinkAncestors(root, output.parentFile ?: root)
                require(!output.exists()) { "Symlink đè lên mục đã có: " + link.path }
                Os.symlink(link.target, output.absolutePath)
                symlinks++
            }

            deferred.filter { it.hard }.forEach { link ->
                val output = safeChild(root, link.path)
                val target = safeChild(root, link.target)
                ensureNoSymlinkAncestors(root, output.parentFile ?: root)
                ensureNoSymlinkAncestors(root, target.parentFile ?: root)
                require(target.isFile && !isSymlink(target)) {
                    "Hardlink không trỏ tới file thường: " + link.path
                }
                require(!output.exists()) { "Hardlink đè lên mục đã có: " + link.path }
                FileInputStream(target).use { input ->
                    output.outputStream().use { out -> input.copyTo(out, 64 * 1024) }
                }
                setMode(output, fileMode(link.mode))
                hardlinks++
            }

            // Apply directory permissions only after extracting every child. This prevents
            // a read-only directory entry from blocking later archive members.
            deferredDirectoryModes
                .sortedByDescending { it.first.absolutePath.count { ch -> ch == File.separatorChar } }
                .forEach { (directory, mode) -> setMode(directory, directoryMode(mode)) }

            require(File(root, "etc/os-release").isFile) {
                "Rootfs thiếu /etc/os-release."
            }
            require(
                File(root, "bin/sh").exists() ||
                    File(root, "usr/bin/sh").exists() ||
                    File(root, "usr/bin/bash").exists()
            ) { "Rootfs không có shell Linux." }

            return Result(actual, expanded, fileCount, directoryCount, symlinks, hardlinks)
        } catch (e: Exception) {
            throw IllegalStateException(
                "Giải nén rootfs thất bại: " + (e.message ?: e.javaClass.simpleName),
                e
            )
        }
    }

    private fun copyEntry(input: InputStream, output: java.io.OutputStream, expectedSize: Long) {
        val buffer = ByteArray(64 * 1024)
        var copied = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (count == 0) continue
            copied += count
            require(copied <= expectedSize) { "Dữ liệu file vượt kích thước tar đã khai báo." }
            output.write(buffer, 0, count)
        }
        require(copied == expectedSize) { "Archive bị cắt hoặc kích thước file không khớp." }
    }

    private fun normalizeEntryName(raw: String): String {
        require(raw.isNotBlank() && raw.none { it.code == 0 }) {
            "Tên mục archive rỗng hoặc chứa NUL."
        }
        require(!raw.startsWith("/") && !raw.startsWith("\\")) {
            "Không cho phép đường dẫn tuyệt đối trong rootfs."
        }
        val parts = raw.replace('\\', '/').split('/')
        require(parts.none { it == ".." }) { "Phát hiện path traversal trong rootfs." }
        return parts.filter { it.isNotEmpty() && it != "." }.joinToString("/")
    }

    private fun validateSymlinkTarget(raw: String) {
        require(raw.isNotBlank() && raw.none { it.code == 0 }) {
            "Symlink đích rỗng hoặc chứa NUL."
        }
        require(!raw.startsWith("\\")) { "Symlink chứa backslash không hợp lệ." }
        // Absolute symlinks are valid guest paths; extraction never follows their target on Android.
    }

    private fun safeChild(root: File, relative: String): File {
        val result = File(root, relative).canonicalFile
        val prefix = root.canonicalPath + File.separator
        require(result.path.startsWith(prefix)) { "Đường dẫn thoát khỏi rootfs: " + relative }
        return result
    }

    private fun ensureNoSymlinkAncestors(root: File, parent: File) {
        var current = parent
        val rootPath = root.canonicalPath
        while (current.canonicalPath != rootPath) {
            require(current.canonicalPath.startsWith(rootPath + File.separator)) {
                "Thư mục cha nằm ngoài rootfs."
            }
            require(!isSymlink(current)) { "Archive cố ghi qua symlink: " + current.path }
            current = current.parentFile ?: throw IllegalArgumentException("Đường dẫn cha sai.")
        }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            Os.readlink(file.absolutePath)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun directoryMode(mode: Int): Int = mode and 0x3FF // Preserve 01777 sticky /tmp.

    private fun fileMode(mode: Int): Int = mode and 0x1FF // Preserve 0777, drop setuid/setgid.

    private fun setMode(file: File, mode: Int) {
        Os.chmod(file.absolutePath, mode)
    }
}

package vn.penguos

import com.jcraft.jsch.ChannelExec
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.util.Base64
import java.util.Vector

class PenguSsh private constructor(private val session: Session) {
    data class HostKeyInfo(val fingerprint: String, val knownHostsLine: String)

    companion object {
        fun probeHostKey(host: String, port: Int): HostKeyInfo {
            val jsch = JSch()
            val probe = jsch.getSession("penguos-probe", host, port)
            probe.setConfig("StrictHostKeyChecking", "no")
            probe.connect(15_000)
            try {
                val key = probe.hostKey
                val raw = Base64.getDecoder().decode(key.key)
                val digest = MessageDigest.getInstance("SHA-256").digest(raw)
                val fingerprint = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
                val hostLabel = if (port == 22) host else "[$host]:$port"
                return HostKeyInfo(fingerprint, "$hostLabel ${key.type} ${key.key}")
            } finally {
                probe.disconnect()
            }
        }

        fun trustHost(host: String, port: Int, line: String, directory: File) {
            directory.mkdirs()
            val target = knownHostsFile(host, port, directory)
            target.writeText(line.trim() + "\n", Charsets.UTF_8)
        }

        private fun knownHostsFile(host: String, port: Int, directory: File): File {
            val token = MessageDigest.getInstance("SHA-256")
                .digest("$host:$port".toByteArray(Charsets.UTF_8))
                .take(12).joinToString("") { "%02x".format(it) }
            return File(directory, "known-host-$token")
        }

        fun connect(
            host: String,
            port: Int,
            username: String,
            password: String,
            directory: File
        ): PenguSsh {
            val knownHosts = knownHostsFile(host, port, directory)
            require(knownHosts.isFile) { "Chưa xác nhận SSH host key." }
            val jsch = JSch()
            jsch.setKnownHosts(knownHosts.absolutePath)
            val session = jsch.getSession(username, host, port)
            session.setPassword(password)
            session.setConfig("StrictHostKeyChecking", "yes")
            session.setConfig("PreferredAuthentications", "password,keyboard-interactive")
            session.serverAliveInterval = 20_000
            session.connect(20_000)
            return PenguSsh(session)
        }
    }

    @Synchronized
    fun exec(command: String, timeoutMs: Long = 60_000): String {
        check(session.isConnected) { "SSH đã ngắt kết nối." }
        val channel = session.openChannel("exec") as ChannelExec
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        channel.setCommand(command)
        channel.setInputStream(null)
        channel.setOutputStream(stdout)
        channel.setErrStream(stderr)
        try {
            channel.connect(10_000)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                Thread.sleep(50)
            }
            if (!channel.isClosed) {
                channel.disconnect()
                throw SocketTimeoutException("Lệnh SSH quá thời gian chờ.")
            }
            val result = stdout.toString("UTF-8")
            val error = stderr.toString("UTF-8").trim()
            val exit = channel.exitStatus
            if (exit != 0) {
                throw IllegalStateException(
                    (if (error.isNotBlank()) error else result).ifBlank { "Lệnh thất bại (exit $exit)." }
                )
            }
            return result.trim()
        } finally {
            if (channel.isConnected) channel.disconnect()
        }
    }

    @Synchronized
    fun runRootScript(password: String, script: String, timeoutMs: Long = 15 * 60_000): String {
        check(session.isConnected) { "SSH đã ngắt kết nối." }
        val uid = exec("id -u").trim()
        val command = if (uid == "0") "bash -s" else "sudo -S -p '' bash -s"
        val input = if (uid == "0") script else password + "\n" + script
        val channel = session.openChannel("exec") as ChannelExec
        val stdout = ByteArrayOutputStream()
        val stderr = ByteArrayOutputStream()
        channel.setCommand(command)
        channel.setInputStream(ByteArrayInputStream(input.toByteArray(Charsets.UTF_8)))
        channel.setOutputStream(stdout)
        channel.setErrStream(stderr)
        try {
            channel.connect(10_000)
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!channel.isClosed && System.currentTimeMillis() < deadline) {
                Thread.sleep(100)
            }
            if (!channel.isClosed) {
                channel.disconnect()
                throw SocketTimeoutException("Cài đặt host quá thời gian chờ.")
            }
            val out = stdout.toString("UTF-8").trim()
            val err = stderr.toString("UTF-8").trim()
            val exit = channel.exitStatus
            if (exit != 0) {
                throw IllegalStateException((err.ifBlank { out }).ifBlank { "Lệnh quản trị thất bại (exit $exit)." })
            }
            return out
        } finally {
            if (channel.isConnected) channel.disconnect()
        }
    }

    @Synchronized
    fun forward(localPort: Int, remotePort: Int) {
        check(session.isConnected) { "SSH đã ngắt kết nối." }
        session.setPortForwardingL(localPort, "127.0.0.1", remotePort)
    }

    @Synchronized
    fun removeForward(localPort: Int) {
        try { session.delPortForwardingL(localPort) } catch (_: Exception) {}
    }

    @Synchronized
    fun upload(input: InputStream, remotePath: String) {
        check(session.isConnected) { "SSH đã ngắt kết nối." }
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(10_000)
        try { channel.put(input, remotePath) } finally { channel.disconnect() }
    }

    @Synchronized
    fun download(remotePath: String, output: OutputStream) {
        check(session.isConnected) { "SSH đã ngắt kết nối." }
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(10_000)
        try { channel.get(remotePath, output) } finally { channel.disconnect() }
    }

    @Synchronized
    fun listFiles(remotePath: String): List<String> {
        check(session.isConnected) { "SSH đã ngắt kết nối." }
        val channel = session.openChannel("sftp") as ChannelSftp
        channel.connect(10_000)
        try {
            val rows = channel.ls(remotePath) as Vector<*>
            return rows.mapNotNull {
                val entry = it as? ChannelSftp.LsEntry ?: return@mapNotNull null
                if (entry.filename == "." || entry.filename == ".." || entry.attrs.isDir) null
                else entry.filename
            }.sorted()
        } finally {
            channel.disconnect()
        }
    }

    @Synchronized
    fun close() {
        try { session.disconnect() } catch (_: Exception) {}
    }

    fun isConnected(): Boolean = session.isConnected
}

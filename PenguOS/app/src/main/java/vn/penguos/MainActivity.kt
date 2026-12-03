package vn.penguos

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.StatFs
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import vn.penguos.runtime.EnvironmentState
import vn.penguos.runtime.LinuxEnvironment
import vn.penguos.runtime.LinuxEnvironmentStore
import vn.penguos.runtime.ProotRuntime
import vn.penguos.runtime.SafeRootfsExtractor
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    private val bg = Color.rgb(7, 13, 22)
    private val panel = Color.rgb(20, 30, 46)
    private val panel2 = Color.rgb(28, 41, 60)
    private val blue = Color.rgb(33, 177, 239)
    private val cyan = Color.rgb(77, 213, 255)
    private val white = Color.rgb(237, 245, 255)
    private val muted = Color.rgb(151, 166, 188)
    private val green = Color.rgb(49, 198, 129)
    private val orange = Color.rgb(255, 183, 77)

    private lateinit var store: LinuxEnvironmentStore
    private lateinit var runtime: ProotRuntime
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private var tab = 0
    private var pendingRootfsId: String? = null
    private var pendingExport: File? = null
    private var activeId: String? = null
    private var activeProcess: Process? = null
    private var terminalText: TextView? = null
    private var sessionService: LinuxSessionService? = null
    private var serviceBound = false
    private var pendingStartId: String? = null

    private val sessionConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val local = binder as? LinuxSessionService.LocalBinder ?: return
            sessionService = local.service()
            val pending = pendingStartId
            if (pending != null) {
                pendingStartId = null
                store.find(pending)?.let { startEnvironmentWithSupervisor(it) }
            }
            render()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            sessionService = null
            if (tab == 0) render()
        }
    }
    private val shareDir: File by lazy {
        File(getExternalFilesDir(null) ?: filesDir, "PenguOS-Share").apply { mkdirs() }
    }

    companion object {
        private const val PICK_ROOTFS = 801
        private const val PICK_SHARE = 802
        private const val EXPORT_SHARE = 803
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        store = LinuxEnvironmentStore(this)
        runtime = ProotRuntime(this)
        bindSessionSupervisor()
        root = buildShell()
        setContentView(root)
        render()
    }

    private fun bindSessionSupervisor() {
        if (serviceBound) return
        serviceBound = bindService(
            Intent(this, LinuxSessionService::class.java),
            sessionConnection,
            BIND_AUTO_CREATE
        )
    }

    private fun buildShell(): LinearLayout {
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(14), dp(17), dp(10))
        }
        header.addView(TextView(this).apply {
            text = "🐧"
            textSize = 27f
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(16, 47, 83), 16, Color.rgb(32, 151, 218))
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val logoText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
            addView(label("PenguOS", 22f, white, true))
            addView(label("LINUX ON ANDROID · NO ROOT", 9f, muted, true))
        }
        header.addView(logoText, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("LOCAL", 10f, cyan, true).apply {
            background = rounded(panel2, 20, Color.rgb(42, 80, 113))
            setPadding(dp(11), dp(7), dp(11), dp(7))
        })
        shell.addView(header)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(18))
        }
        scroll.addView(content)
        shell.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val nav = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(7), dp(6), dp(9))
            background = rounded(Color.rgb(17, 26, 41), 20, Color.rgb(37, 54, 77))
        }
        val names = listOf("Máy Linux", "Chia sẻ tệp", "Giám sát", "Cài đặt")
        val icons = listOf("▣", "▰", "⌁", "⚙")
        names.indices.forEach { i ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(5), dp(3), dp(3))
                setOnClickListener { tab = i; render() }
            }
            item.addView(label(icons[i], 21f, if (tab == i) cyan else muted, true))
            item.addView(label(names[i], 10f, if (tab == i) cyan else muted, true))
            nav.addView(item, LinearLayout.LayoutParams(0, dp(54), 1f))
        }
        shell.addView(nav, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(13); rightMargin = dp(13); bottomMargin = dp(7)
        })
        return shell
    }

    private fun render() {
        content.removeAllViews()
        when (tab) {
            0 -> renderEnvironments()
            1 -> renderShare()
            2 -> renderMonitor()
            else -> renderSettings()
        }
    }

    private fun renderEnvironments() {
        val engine = runtime.inspectEngine()
        val environments = store.list()
        content.addView(label("Không gian Linux", 24f, white, true).apply {
            setPadding(0, dp(7), 0, dp(3))
        })
        content.addView(label("Tạo nhiều môi trường Linux ARM64 độc lập trên cùng điện thoại.", 12f, muted))
        content.addView(resourceStrip())
        content.addView(card().apply {
            addView(label("PRoot ENGINE · ARM64", 10f, cyan, true))
            addView(label(if (engine.ready) "Engine đã sẵn sàng" else "Engine chưa sẵn sàng", 15f,
                if (engine.ready) green else orange, true).apply { setPadding(0, dp(4), 0, dp(2)) })
            addView(label(engine.reason, 11f, muted))
        })
        content.addView(action("＋  Tạo môi trường Linux", true) { createEnvironment() }.apply {
            setPadding(dp(8), dp(15), dp(8), dp(15))
        })
        content.addView(label("MÔI TRƯỜNG ĐÃ TẠO · " + environments.size, 10f, muted, true).apply {
            setPadding(dp(2), dp(15), 0, dp(6))
        })
        if (environments.isEmpty()) {
            content.addView(card().apply {
                addView(label("Chưa có môi trường Linux", 16f, white, true))
                addView(label("Tạo môi trường đầu tiên, sau đó nạp rootfs ARM64 dạng .tar.xz và nhập checksum do nguồn phát hành cung cấp.", 12f, muted))
            })
        } else environments.forEach { content.addView(environmentCard(it)) }

        content.addView(card().apply {
            addView(label("ĐÚNG BẢN CHẤT CỦA BẢN PRoot", 10f, cyan, true))
            addView(label("Linux userland dùng kernel Android hiện có. Không cần Root nhưng đây chưa phải máy ảo có kernel Linux độc lập. Trạng thái “Đang chạy” chỉ xuất hiện khi tiến trình PRoot thật còn sống.", 11f, muted))
        })
    }

    private fun resourceStrip(): View {
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val stat = StatFs(filesDir.absolutePath)
        val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val percent = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(11), dp(10), dp(11))
            background = rounded(panel, 16, Color.rgb(42, 59, 82))
        }
        val values = listOf(
            "RAM TRỐNG" to formatBytes(info.availMem),
            "Ổ TRỐNG" to formatBytes(stat.availableBytes),
            "PIN" to (if (percent >= 0) percent.toString() + "%" else "N/A") +
                (if (temp >= 0) " · " + (temp / 10f) + "°C" else "")
        )
        values.forEachIndexed { i, value ->
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            box.addView(label(value.first, 8f, muted, true))
            box.addView(label(value.second, 10f, white, true).apply { setPadding(0, dp(4), 0, 0) })
            row.addView(box, LinearLayout.LayoutParams(0, -2, 1f).apply {
                if (i > 0) leftMargin = dp(7)
            })
        }
        return row.apply {
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        }
    }

    private fun environmentCard(env: LinuxEnvironment): View {
        val problem = runtime.validateRootfs(env)
        val running = sessionService?.processFor(env.id) != null
        val ready = problem == null
        val state = when {
            running -> "Đang chạy"
            ready -> "Linux đã cài · Sẵn sàng"
            env.state == EnvironmentState.FAILED -> "Cài đặt lỗi"
            else -> "Chưa cài rootfs"
        }
        val color = when {
            running -> green
            ready -> cyan
            env.state == EnvironmentState.FAILED -> Color.rgb(255, 110, 110)
            else -> orange
        }
        val card = card()
        val heading = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(label("🐧", 24f, cyan, true), LinearLayout.LayoutParams(dp(47), dp(47)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
            addView(label(env.name, 16f, white, true))
            addView(label(env.distroId.uppercase() + " · " + env.architecture.uppercase(), 9f, muted))
            addView(label("● " + state, 10f, color, true).apply { setPadding(0, dp(3), 0, 0) })
        }
        heading.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(heading)
        if (!ready && !running) {
            card.addView(label(problem ?: "Chưa có rootfs.", 10f, muted).apply {
                setPadding(0, dp(8), 0, 0)
            })
        }
        val buttons = LinearLayout(this)
        if (running) {
            buttons.addView(action("Terminal", true) { openTerminal(env) },
                LinearLayout.LayoutParams(0, dp(42), 1f))
            buttons.addView(action("Dừng", false) { stopEnvironment(env) },
                LinearLayout.LayoutParams(0, dp(42), 0.75f).apply { leftMargin = dp(6) })
        } else if (ready) {
            buttons.addView(action("Chạy Linux", true) { openTerminal(env) },
                LinearLayout.LayoutParams(0, dp(42), 1f))
            buttons.addView(action("Desktop", false) {
                infoDialog("Desktop GUI chưa tích hợp", "Bản hiện tại mới có nền tảng PRoot và terminal Linux thật. XFCE/KDE, hiển thị màn hình, OTG pointer desktop và GPU acceleration chưa được nghiệm thu.")
            }, LinearLayout.LayoutParams(0, dp(42), 0.85f).apply { leftMargin = dp(6) })
        } else {
            buttons.addView(action("Nạp rootfs", true) { pickRootfs(env.id) },
                LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        buttons.addView(action("Xóa", false) { confirmDelete(env) },
            LinearLayout.LayoutParams(0, dp(42), 0.65f).apply { leftMargin = dp(6) })
        card.addView(buttons.apply { setPadding(0, dp(11), 0, 0) })
        return card
    }

    private fun createEnvironment() {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        val name = edit("Tên môi trường", "Pengu-Linux-" + (store.list().size + 1))
        val distro = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Debian ARM64", "Ubuntu ARM64", "Arch Linux ARM64", "Kali Linux ARM64", "openSUSE ARM64")
            )
        }
        wrap.addView(label("Tên môi trường", 11f, muted, true))
        wrap.addView(name, fieldParams())
        wrap.addView(label("Phân phối Linux", 11f, muted, true).apply { setPadding(0, dp(8), 0, 0) })
        wrap.addView(distro, LinearLayout.LayoutParams(-1, dp(48)))
        wrap.addView(label("Tạo cấu hình chỉ tạo thư mục riêng. Chỉ rootfs đã xác minh mới được tính là Linux đã cài.", 10f, muted).apply {
            setPadding(0, dp(8), 0, 0)
        })
        AlertDialog.Builder(this).setTitle("Tạo môi trường Linux")
            .setView(wrap).setNegativeButton("Hủy", null)
            .setPositiveButton("Tạo") { _, _ ->
                val distroName = distro.selectedItem.toString()
                val id = when {
                    distroName.startsWith("Debian") -> "debian"
                    distroName.startsWith("Ubuntu") -> "ubuntu"
                    distroName.startsWith("Arch") -> "archlinux"
                    distroName.startsWith("Kali") -> "kali"
                    else -> "opensuse"
                }
                runCatching { store.create(name.text.toString(), id) }
                    .onSuccess { toast("Đã tạo cấu hình. Linux chưa được cài."); render() }
                    .onFailure { infoDialog("Không tạo được môi trường", it.message ?: "Lỗi không xác định.") }
            }.show()
    }

    private fun pickRootfs(id: String) {
        pendingRootfsId = id
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }, PICK_ROOTFS)
    }

    private fun requestRootfsChecksum(uri: Uri, id: String) {
        val checksum = edit("SHA-256 (64 ký tự hex)", "")
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(label("Nhập checksum được nhà phát hành rootfs công bố. File sai checksum sẽ không được cài.", 11f, muted))
            addView(checksum, fieldParams())
        }
        val dialog = AlertDialog.Builder(this).setTitle("Xác minh Linux rootfs")
            .setView(wrap).setNegativeButton("Hủy", null).setPositiveButton("Kiểm tra & cài", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val hash = checksum.text.toString().trim()
                if (!hash.matches(Regex("[a-fA-F0-9]{64}"))) {
                    checksum.error = "Checksum phải có 64 ký tự"
                    return@setOnClickListener
                }
                dialog.dismiss()
                installRootfs(uri, id, hash)
            }
        }
        dialog.show()
    }

    private fun installRootfs(uri: Uri, id: String, expectedHash: String) {
        val progress = busyDialog("Đang kiểm tra checksum và giải nén rootfs…")
        thread {
            val archive = File(cacheDir, "rootfs-" + id + ".tar.xz")
            val envDir = File(filesDir, "linux-environments/" + id).canonicalFile
            val stage = File(envDir, "rootfs.installing")
            val current = File(envDir, "rootfs")
            val backup = File(envDir, "rootfs.previous")
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(archive).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var copied = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            require(copied <= 6L * 1024L * 1024L * 1024L) { "File nén vượt giới hạn 6 GB." }
                            output.write(buffer, 0, count)
                        }
                        output.fd.sync()
                    }
                } ?: throw IllegalStateException("Không mở được tệp rootfs.")
                safeDeleteTree(stage)
                check(stage.mkdirs()) { "Không tạo được thư mục staging." }
                val result = SafeRootfsExtractor().extractXzTar(archive, expectedHash, stage)
                safeDeleteTree(backup)
                if (current.exists()) check(current.renameTo(backup)) { "Không sao lưu được rootfs cũ." }
                if (!stage.renameTo(current)) {
                    if (backup.exists()) backup.renameTo(current)
                    throw IllegalStateException("Không thể đưa rootfs mới vào vị trí cài đặt.")
                }
                safeDeleteTree(backup)
                store.update(id, EnvironmentState.READY, lastError = null)
                runOnUiThread {
                    progress.dismiss()
                    toast("Rootfs đã được xác minh · giải nén " + formatBytes(result.expandedBytes))
                    render()
                }
            } catch (e: Exception) {
                runCatching { safeDeleteTree(stage) }
                runCatching { if (!current.exists() && backup.exists()) backup.renameTo(current) }
                runCatching { store.update(id, EnvironmentState.FAILED, lastError = e.message) }
                runOnUiThread {
                    progress.dismiss()
                    infoDialog("Không cài được rootfs", e.message ?: "Lỗi không xác định.")
                    render()
                }
            } finally {
                archive.delete()
            }
        }
    }

    private fun openTerminal(env: LinuxEnvironment) {
        val problem = runtime.validateRootfs(env)
        if (problem != null) {
            infoDialog("Linux chưa sẵn sàng", problem)
            return
        }
        val engine = runtime.inspectEngine()
        if (!engine.ready) {
            infoDialog("PRoot chưa sẵn sàng", engine.reason)
            return
        }

        pendingStartId = env.id
        try {
            ContextCompat.startForegroundService(
                this,
                Intent(this, LinuxSessionService::class.java)
                    .setAction(LinuxSessionService.ACTION_ENSURE_FOREGROUND)
            )
            bindSessionSupervisor()
            sessionService?.let {
                pendingStartId = null
                startEnvironmentWithSupervisor(env)
            }
        } catch (e: Exception) {
            pendingStartId = null
            infoDialog("Không khởi tạo được dịch vụ Linux", e.message ?: "Android đã từ chối foreground service.")
        }
    }

    private fun startEnvironmentWithSupervisor(env: LinuxEnvironment) {
        val supervisor = sessionService ?: return
        try {
            val process = supervisor.processFor(env.id) ?: supervisor.startEnvironment(env.id)
            activeId = env.id
            activeProcess = process
            showTerminal(env, process)
        } catch (e: Exception) {
            infoDialog("Không chạy được Linux", e.message ?: "Lỗi PRoot.")
            render()
        }
    }

    private fun showTerminal(env: LinuxEnvironment, process: Process) {
        activeId = env.id
        activeProcess = process
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(8), dp(9), dp(8))
            setBackgroundColor(Color.rgb(4, 9, 16))
        }
        val scroll = ScrollView(this)
        val output = TextView(this).apply {
            text = "PenguOS Linux shell\n" +
                "Environment: " + env.name + "\n" +
                "Linux userland: " + env.distroId + " / " + env.architecture + "\n" +
                "Kernel: Android host kernel (PRoot)\n\n"
            textSize = 12f
            setTextColor(Color.rgb(206, 229, 246))
            typeface = Typeface.MONOSPACE
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        terminalText = output
        scroll.addView(output)
        box.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val shortcuts = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val keys = LinearLayout(this)
        listOf("ESC", "TAB", "CTRL+C", "CTRL+D").forEach { key ->
            keys.addView(action(key, false) {
                val value = when (key) {
                    "ESC" -> Char(27).toString()
                    "TAB" -> "\t"
                    "CTRL+C" -> Char(3).toString()
                    else -> Char(4).toString()
                }
                sendTerminalInput(process, value, false)
            }, LinearLayout.LayoutParams(dp(76), dp(38)).apply { rightMargin = dp(5) })
        }
        shortcuts.addView(keys)
        box.addView(shortcuts, LinearLayout.LayoutParams(-1, dp(42)))

        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val command = edit("Nhập lệnh Linux…", "")
        row.addView(command, LinearLayout.LayoutParams(0, dp(48), 1f))
        row.addView(action("Gửi", true) {
            val value = command.text.toString()
            if (value.isNotEmpty()) {
                sendTerminalInput(process, value, true)
                command.setText("")
            }
        }, LinearLayout.LayoutParams(dp(70), dp(48)).apply { leftMargin = dp(6) })
        box.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })

        val dialog = AlertDialog.Builder(this).setTitle(env.name + " · Terminal")
            .setView(box).setNegativeButton("Đóng", null).setPositiveButton("Dừng Linux", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                stopEnvironment(env)
                dialog.dismiss()
            }
        }
        dialog.setOnDismissListener { terminalText = null }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.96f).toInt(),
            (resources.displayMetrics.heightPixels * 0.85f).toInt()
        )
        thread(name = "PenguOS-shell-reader") {
            try {
                process.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                    lines.forEach { line ->
                        runOnUiThread {
                            if (activeId == env.id) {
                                output.append(line + "\n")
                                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { output.append("\n" + (e.message ?: "Terminal stream closed")) }
            } finally {
                runOnUiThread {
                    if (activeId == env.id && !process.isAlive) {
                        output.append("\n[PenguOS] Tiến trình Linux đã kết thúc.")
                        if (tab == 0) render()
                    }
                }
            }
        }
    }

    private fun sendTerminalInput(process: Process, value: String, newline: Boolean) {
        thread {
            runCatching {
                process.outputStream.write((value + if (newline) "\n" else "").toByteArray(Charsets.UTF_8))
                process.outputStream.flush()
            }.onFailure { error ->
                runOnUiThread { terminalText?.append("\n[input] " + (error.message ?: "write failed")) }
            }
        }
    }

    private fun stopEnvironment(env: LinuxEnvironment) {
        sessionService?.stopEnvironment(env.id)
        toast("Đã gửi yêu cầu dừng " + env.name)
        render()
    }

    private fun deleteEnvironment(env: LinuxEnvironment) {
        AlertDialog.Builder(this).setTitle("Xóa môi trường?")
            .setMessage("Rootfs, home và các dữ liệu trong " + env.name + " sẽ bị xóa khỏi ứng dụng.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ ->
                runCatching { store.delete(env.id) }
                    .onSuccess { toast("Đã xóa."); render() }
                    .onFailure { infoDialog("Không xóa được", it.message ?: "Môi trường vẫn đang chạy.") }
            }.show()
    }

    private fun renderShare() {
        content.addView(label("Chia sẻ tệp", 24f, white, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        content.addView(label("Bridge này được bind vào /mnt/shared trong môi trường PRoot.", 12f, muted))
        content.addView(card().apply {
            addView(label("PENGUOS-SHARE", 10f, cyan, true))
            addView(label(shareDir.absolutePath, 10f, muted))
            addView(action("＋ Chọn tệp từ Android", true) {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }, PICK_SHARE)
            })
        })
        val files = shareDir.listFiles()?.filter { it.isFile }?.sortedBy { it.name }.orEmpty()
        if (files.isEmpty()) {
            content.addView(card().apply {
                addView(label("Chưa có tệp trong thư mục chia sẻ.", 12f, muted))
            })
        } else {
            files.forEach { file ->
                content.addView(card().apply {
                    val row = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL }
                    row.addView(label(file.name + "\n" + formatBytes(file.length()), 11f, white, true),
                        LinearLayout.LayoutParams(0, -2, 1f))
                    row.addView(action("Xuất", false) { exportShareFile(file) },
                        LinearLayout.LayoutParams(dp(80), dp(40)))
                    addView(row)
                })
            }
        }
    }

    private fun exportShareFile(file: File) {
        pendingExport = file
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, file.name)
        }, EXPORT_SHARE)
    }

    private fun renderMonitor() {
        content.addView(label("Giám sát", 24f, white, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        content.addView(label("Số liệu từ Android host và trạng thái môi trường cục bộ.", 12f, muted))
        val output = label("Đang đọc…", 12f, white).apply {
            typeface = Typeface.MONOSPACE
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(panel, 16, Color.rgb(44, 62, 86))
        }
        content.addView(output, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val mem = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mem)
        val stat = StatFs(filesDir.absolutePath)
        val battery = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val cpu = android.os.Build.SUPPORTED_ABIS.joinToString(", ")
        output.text = "ANDROID HOST\n" +
            "API: " + android.os.Build.VERSION.SDK_INT + "\n" +
            "ABI: " + cpu + "\n\n" +
            "MEMORY\n" +
            "RAM total: " + formatBytes(mem.totalMem) + "\n" +
            "RAM free: " + formatBytes(mem.availMem) + "\n\n" +
            "APP STORAGE\n" +
            "Free: " + formatBytes(stat.availableBytes) + "\n" +
            "Linux environments: " + store.list().size + "\n\n" +
            "BATTERY\n" +
            "Level: " + (if (level >= 0) "$level%" else "N/A") + "\n" +
            "Temperature: " + (if (temp >= 0) (temp / 10f).toString() + "°C" else "N/A") + "\n\n" +
            "PRoot\n" + runtime.inspectEngine().reason
        content.addView(action("↻  Cập nhật", true) { renderMonitor() })
    }

    private fun renderSettings() {
        content.addView(label("Cài đặt", 24f, white, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        content.addView(card().apply {
            addView(label("HIỂN THỊ", 10f, cyan, true))
            addView(switchRow("Tự xoay ngang khi desktop sẵn sàng", true) { })
        })
        content.addView(card().apply {
            addView(label("QUYỀN RIÊNG TƯ", 10f, cyan, true))
            addView(label("Linux userland chạy cục bộ bằng PRoot. Tệp nằm trong vùng lưu trữ ứng dụng; chỉ các tệp bạn chọn mới được sao chép vào /mnt/shared.", 11f, muted))
            addView(label("Không yêu cầu Root và không mở cổng VNC/SSH công khai.", 11f, muted).apply {
                setPadding(0, dp(7), 0, 0)
            })
        })
        content.addView(card().apply {
            addView(label("PENGUOS 0.2.0-ALPHA", 11f, white, true))
            addView(label("Desktop KDE/XFCE, GPU acceleration, kho ứng dụng và Play Store release chưa được nghiệm thu trong bản này.", 10f, muted))
        })
    }

    private fun switchRow(name: String, checked: Boolean, change: (Boolean) -> Unit): View {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(7), 0, dp(7)) }
        row.addView(label(name, 11f, white), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> change(value) }
        })
        return row
    }

    private fun confirmDelete(env: LinuxEnvironment) = deleteEnvironment(env)

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            PICK_ROOTFS -> {
                val id = pendingRootfsId ?: return
                pendingRootfsId = null
                requestRootfsChecksum(uri, id)
            }
            PICK_SHARE -> importShareFile(uri)
            EXPORT_SHARE -> {
                val file = pendingExport ?: return
                pendingExport = null
                thread {
                    try {
                        contentResolver.openOutputStream(uri)?.use { output ->
                            FileInputStream(file).use { input -> input.copyTo(output, 128 * 1024) }
                        } ?: throw IllegalStateException("Không mở được file đích.")
                        runOnUiThread { toast("Đã xuất " + file.name) }
                    } catch (e: Exception) {
                        runOnUiThread { infoDialog("Xuất file thất bại", e.message ?: "Lỗi file.") }
                    }
                }
            }
        }
    }

    private fun importShareFile(uri: Uri) {
        val name = displayName(uri).replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120)
        val outputFile = File(shareDir, name)
        val progress = busyDialog("Đang chép tệp…")
        thread {
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outputFile).use { output ->
                        input.copyTo(output, 128 * 1024)
                        output.fd.sync()
                    }
                } ?: throw IllegalStateException("Không mở được tệp nguồn.")
                runOnUiThread { progress.dismiss(); toast("Đã chép " + name); render() }
            } catch (e: Exception) {
                outputFile.delete()
                runOnUiThread { progress.dismiss(); infoDialog("Sao chép thất bại", e.message ?: "Lỗi file.") }
            }
        }
    }

    private fun displayName(uri: Uri): String {
        var name = "upload-" + System.currentTimeMillis()
        contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index) ?: name
            }
        }
        return name
    }

    private fun safeDeleteTree(target: File) {
        if (!target.exists() && !isSymlink(target)) return
        if (isSymlink(target)) {
            check(target.delete() || !isSymlink(target)) { "Không xóa được symlink." }
            return
        }
        if (target.isDirectory) target.listFiles()?.forEach { safeDeleteTree(it) }
        check(target.delete() || !target.exists()) { "Không xóa được " + target.name }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            android.system.Os.readlink(file.absolutePath)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun edit(hint: String, value: String): EditText = EditText(this).apply {
        this.hint = hint
        setText(value)
        setSingleLine(true)
        textSize = 13f
        setTextColor(white)
        setHintTextColor(Color.rgb(112, 128, 151))
        setPadding(dp(13), 0, dp(13), 0)
        background = rounded(Color.rgb(11, 19, 31), 12, Color.rgb(55, 72, 98))
    }

    private fun fieldParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, dp(49)).apply { topMargin = dp(7); bottomMargin = dp(4) }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1f)
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = rounded(panel, 18, Color.rgb(42, 59, 82))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(10); bottomMargin = dp(3)
        }
    }

    private fun action(text: String, primary: Boolean, click: () -> Unit): TextView =
        TextView(this).apply {
            this.text = text
            textSize = 11f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(if (primary) Color.WHITE else Color.rgb(204, 219, 239))
            background = if (primary) rounded(blue, 13, Color.rgb(85, 210, 255))
                else rounded(panel2, 13, Color.rgb(55, 73, 98))
            setPadding(dp(7), dp(8), dp(7), dp(8))
            setOnClickListener { click() }
        }

    private fun rounded(color: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), stroke)
        }

    private fun busyDialog(message: String): AlertDialog {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(16))
            addView(ProgressBar(this@MainActivity), LinearLayout.LayoutParams(dp(30), dp(30)))
            addView(label(message, 12f, white).apply { setPadding(dp(13), 0, 0, 0) })
        }
        return AlertDialog.Builder(this).setView(row).setCancelable(false).create().also { it.show() }
    }

    private fun infoDialog(title: String, message: String) {
        AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("Đóng", null).show()
    }

    private fun appendTerminal(text: String) {
        runOnUiThread { terminalText?.append(text + "\n") }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return bytes.toString() + " B"
        val units = listOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = "KB"
        for (item in units) {
            value /= 1024.0
            unit = item
            if (value < 1024.0) break
        }
        return String.format(java.util.Locale.US, "%.1f %s", value, unit)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (activeProcess?.isAlive == true && event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
                runCatching {
                    activeProcess?.outputStream?.write(27)
                    activeProcess?.outputStream?.flush()
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        if (serviceBound) {
            runCatching { unbindService(sessionConnection) }
            serviceBound = false
        }
        // The started foreground supervisor owns Linux processes after the Activity is closed.
        super.onDestroy()
    }
}

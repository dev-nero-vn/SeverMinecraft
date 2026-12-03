package vn.penguos

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.database.Cursor
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.net.ServerSocket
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

    private lateinit var appRoot: LinearLayout
    private lateinit var pageContent: LinearLayout
    private lateinit var hostField: EditText
    private lateinit var portField: EditText
    private lateinit var userField: EditText
    private lateinit var passwordField: EditText
    private var ssh: PenguSsh? = null
    private var sessionPassword = ""
    private var connectedHost = ""
    private var connectedUser = ""
    private var sharePath = ""
    private var currentPage = 0
    private var remoteMode = false
    private var remoteWeb: WebView? = null
    private var localForwardPort: Int? = null
    private var activeVmName = ""
    private var showExtraKeys = true
    private var autoRotate = true
    private val pressedKeys = HashMap<Int, Int>()
    private val prefs by lazy { getSharedPreferences("penguos", MODE_PRIVATE) }
    private var pendingDownload: String? = null

    companion object {
        private const val REQ_UPLOAD = 7101
        private const val REQ_DOWNLOAD = 7102
    }

    private data class VmRow(val name: String, val state: String, val cpus: String, val memory: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        showExtraKeys = prefs.getBoolean("extra_keys", true)
        autoRotate = prefs.getBoolean("auto_rotate", true)
        appRoot = buildAppShell()
        setContentView(appRoot)
        renderPage()
    }

    private fun buildAppShell(): LinearLayout {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(12))
        }
        header.addView(TextView(this).apply {
            text = "🐧"; textSize = 27f; gravity = Gravity.CENTER
            background = rounded(Color.rgb(16, 47, 83), 16, Color.rgb(32, 151, 218))
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(11), 0, 0, 0)
            addView(label("PenguOS", 21f, white, true))
            addView(label("LINUX VIRTUAL MACHINE CENTER", 9f, muted, true))
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            tag = "connection_badge"
            text = "● OFFLINE"; textSize = 10f; setTextColor(muted)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = rounded(panel2, 30, Color.rgb(54, 72, 98))
        })
        root.addView(header)

        val scroll = ScrollView(this).apply { isFillViewport = true }
        pageContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(18))
        }
        scroll.addView(pageContent)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val nav = LinearLayout(this).apply {
            gravity = Gravity.CENTER; setPadding(dp(7), dp(8), dp(7), dp(10))
            background = rounded(Color.rgb(17, 26, 41), 20, Color.rgb(37, 54, 77))
        }
        val labels = listOf("Máy ảo", "Chia sẻ tệp", "Giám sát", "Cài đặt")
        val icons = listOf("▣", "▰", "⌁", "⚙")
        for (i in labels.indices) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(4), dp(5), dp(4), dp(3))
                setOnClickListener { currentPage = i; renderPage() }
            }
            item.addView(label(icons[i], 21f, if (i == currentPage) cyan else muted, true))
            item.addView(label(labels[i], 10f, if (i == currentPage) cyan else muted, true))
            nav.addView(item, LinearLayout.LayoutParams(0, dp(55), 1f))
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(13); rightMargin = dp(13); bottomMargin = dp(8)
        })
        return root
    }

    private fun renderPage() {
        pageContent.removeAllViews()
        when (currentPage) {
            0 -> renderMachinesPage()
            1 -> renderFilesPage()
            2 -> renderMonitorPage()
            else -> renderSettingsPage()
        }
        val badge = appRoot.findViewWithTag<TextView>("connection_badge")
        badge?.text = if (ssh?.isConnected() == true) "● ONLINE" else "● OFFLINE"
        badge?.setTextColor(if (ssh?.isConnected() == true) green else muted)
    }

    private fun renderMachinesPage() {
        pageContent.addView(label("Không gian máy Linux", 24f, white, true).apply {
            setPadding(0, dp(6), 0, dp(4))
        })
        pageContent.addView(label("Tạo và mở các máy QEMU/KVM chạy trên Linux host của bạn.", 12f, muted))
        if (ssh?.isConnected() != true) {
            pageContent.addView(hostConnectionCard())
            return
        }
        pageContent.addView(card().apply {
            addView(label("LINUX HOST ĐÃ KẾT NỐI", 10f, cyan, true))
            addView(label(connectedUser + "@" + connectedHost, 16f, white, true).apply {
                setPadding(0, dp(5), 0, dp(2))
            })
            addView(label("Mật khẩu SSH không được lưu vào thiết bị.", 11f, muted))
            val row = LinearLayout(this@MainActivity)
            row.addView(action("Làm mới", false) { renderPage() }, LinearLayout.LayoutParams(0, dp(44), 1f))
            row.addView(action("Chuẩn bị host", false) { prepareHost() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(8) })
            addView(row)
        })
        pageContent.addView(action("＋  Tạo máy ảo mới", true) { showCreateVmDialog() }.apply {
            setPadding(dp(12), dp(15), dp(12), dp(15))
        })
        pageContent.addView(label("MÁY ẢO TRÊN HOST", 11f, muted, true).apply {
            setPadding(dp(2), dp(16), 0, dp(8))
        })
        val rows = try { loadVmRows() } catch (e: Exception) {
            pageContent.addView(card().apply {
                addView(label("Không đọc được danh sách VM", 14f, white, true))
                addView(label(e.message ?: "Kiểm tra libvirt trên host.", 11f, muted))
            })
            return
        }
        if (rows.isEmpty()) {
            pageContent.addView(card().apply {
                addView(label("Chưa có máy ảo nào", 16f, white, true))
                addView(label("Chuẩn bị host rồi tạo VM. Ổ QCOW2 sẽ được lưu trên Linux host, không chiếm bộ nhớ điện thoại.", 12f, muted))
            })
        } else rows.forEach { pageContent.addView(vmCard(it)) }
    }

    private fun hostConnectionCard(): View {
        val c = card()
        c.addView(label("KẾT NỐI LINUX HOST QUA SSH", 10f, cyan, true))
        c.addView(label("Cần máy Ubuntu/Debian có KVM/libvirt. PenguOS không tự thuê máy chủ hoặc dựng VM giả.", 12f, muted).apply {
            setPadding(0, dp(6), 0, dp(10))
        })
        hostField = edit("Địa chỉ IP hoặc hostname", prefs.getString("host", "") ?: "")
        portField = edit("SSH Port", prefs.getString("port", "22") ?: "22", InputType.TYPE_CLASS_NUMBER)
        userField = edit("Tên người dùng SSH", prefs.getString("user", "") ?: "")
        passwordField = edit("Mật khẩu SSH (chỉ dùng trong phiên này)", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        c.addView(hostField, fieldParams())
        val row = LinearLayout(this)
        row.addView(portField, LinearLayout.LayoutParams(0, dp(49), 0.34f))
        row.addView(userField, LinearLayout.LayoutParams(0, dp(49), 0.66f).apply { leftMargin = dp(8) })
        c.addView(row)
        c.addView(passwordField, fieldParams())
        c.addView(action("Kết nối SSH an toàn", true) { connectHost() })
        c.addView(label("Lần đầu kết nối, app hiện SHA-256 fingerprint để bạn xác minh. Chỉ chấp nhận host key từ máy chủ bạn quản lý.", 10f, muted).apply {
            setPadding(0, dp(9), 0, 0)
        })
        return c
    }

    private fun connectHost() {
        val host = hostField.text.toString().trim()
        val port = portField.text.toString().trim().toIntOrNull() ?: 22
        val user = userField.text.toString().trim()
        val pass = passwordField.text.toString()
        if (host.isBlank() || user.isBlank() || pass.isBlank() || port !in 1..65535) {
            toast("Nhập host, port, username và mật khẩu SSH.")
            return
        }
        prefs.edit().putString("host", host).putString("port", port.toString()).putString("user", user).apply()
        val progress = busyDialog("Đang kiểm tra SSH host key…")
        thread {
            try {
                val info = PenguSsh.probeHostKey(host, port)
                runOnUiThread {
                    progress.dismiss()
                    val trustKey = "fingerprint_" + host + "_" + port
                    val old = prefs.getString(trustKey, null)
                    val accept = {
                        PenguSsh.trustHost(host, port, info.knownHostsLine, filesDir)
                        prefs.edit().putString(trustKey, info.fingerprint).apply()
                        openSshSession(host, port, user, pass)
                    }
                    if (old == info.fingerprint) accept()
                    else AlertDialog.Builder(this)
                        .setTitle("Xác minh SSH host key")
                        .setMessage("Máy chủ: " + host + ":" + port + "\nSHA-256:\n" + info.fingerprint + "\n\nChỉ chấp nhận khi fingerprint này trùng với thông tin do quản trị host cung cấp.")
                        .setNegativeButton("Không tin cậy", null)
                        .setPositiveButton("Tôi đã xác minh") { _, _ -> accept() }
                        .show()
                }
            } catch (e: Exception) {
                runOnUiThread { progress.dismiss(); toast("Không kiểm tra được host: " + (e.message ?: "Lỗi SSH")) }
            }
        }
    }

    private fun openSshSession(host: String, port: Int, user: String, pass: String) {
        val progress = busyDialog("Đang đăng nhập SSH…")
        thread {
            try {
                val newSsh = PenguSsh.connect(host, port, user, pass, filesDir)
                val home = newSsh.exec("printf '%s' \"\$HOME\"")
                newSsh.exec("mkdir -p " + shQuote(home + "/PenguOS-Share"))
                val old = ssh
                ssh = newSsh
                old?.close()
                sessionPassword = pass
                connectedHost = host
                connectedUser = user
                sharePath = home + "/PenguOS-Share"
                runOnUiThread {
                    progress.dismiss()
                    toast("Đã kết nối SSH tới " + host)
                    renderPage()
                }
            } catch (e: Exception) {
                runOnUiThread { progress.dismiss(); toast("Đăng nhập thất bại: " + (e.message ?: "Lỗi SSH")) }
            }
        }
    }

    private fun prepareHost() {
        val script = """
            set -e
            if [ "$(id -u)" -ne 0 ]; then echo "Cần root hoặc sudo."; exit 20; fi
            . /etc/os-release
            OS_ID=$(grep '^ID=' /etc/os-release | cut -d= -f2 | tr -d '"')
            case "$OS_ID" in ubuntu|debian) ;; *) echo "Chỉ hỗ trợ Ubuntu/Debian trong bản này."; exit 21 ;; esac
            apt-get update
            DEBIAN_FRONTEND=noninteractive apt-get install -y qemu-kvm qemu-utils libvirt-daemon-system libvirt-clients virtinst bridge-utils novnc websockify curl ca-certificates
            systemctl enable --now libvirtd
            virsh net-start default >/dev/null 2>&1 || true
            virsh net-autostart default >/dev/null 2>&1 || true
            mkdir -p /var/lib/libvirt/images
            chmod 755 /var/lib/libvirt/images
            echo "PENGUOS_HOST_READY"
            uname -m
            test -e /dev/kvm && echo "KVM_DEVICE_OK" || echo "KVM_DEVICE_MISSING"
            virsh version
        """.trimIndent()
        runTask("Đang cài QEMU/KVM và libvirt trên host…", 15 * 60_000) {
            requireSsh().runRootScript(sessionPassword, script, 15 * 60_000)
        }
    }

    private fun loadVmRows(): List<VmRow> {
        val output = requireSsh().exec("virsh list --all --name 2>/dev/null || true")
        return output.lines().map { it.trim() }
            .filter { it.matches(Regex("[A-Za-z0-9_.-]{1,64}")) }
            .map { name ->
                val info = requireSsh().exec("virsh dominfo " + shQuote(name))
                fun field(key: String): String = info.lines()
                    .firstOrNull { it.trim().startsWith(key, true) }
                    ?.substringAfter(":")?.trim().orEmpty()
                VmRow(name, field("State").ifBlank { "Unknown" },
                    field("CPU(s)").ifBlank { "—" }, field("Max memory").ifBlank { "—" })
            }
    }

    private fun vmCard(vm: VmRow): View {
        val c = card()
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(label("🐧", 22f, cyan, true), LinearLayout.LayoutParams(dp(48), dp(48)))
        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0)
            addView(label(vm.name, 16f, white, true))
            addView(label("● " + vm.state + "  ·  CPU " + vm.cpus + "  ·  RAM " + vm.memory, 10f,
                if (vm.state.contains("running", true)) green else muted))
        }
        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        c.addView(row)
        val actions = LinearLayout(this)
        if (vm.state.contains("running", true)) {
            actions.addView(action("Vào máy", true) { openVm(vm.name) }, LinearLayout.LayoutParams(0, dp(42), 1.1f))
            actions.addView(action("Tắt", false) { powerVm(vm.name, false) }, LinearLayout.LayoutParams(0, dp(42), 0.8f).apply { leftMargin = dp(6) })
        } else actions.addView(action("Khởi động", true) { powerVm(vm.name, true) }, LinearLayout.LayoutParams(0, dp(42), 1f))
        actions.addView(action("Snapshot", false) { snapshotDialog(vm.name) }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { leftMargin = dp(6) })
        c.addView(actions.apply { setPadding(0, dp(12), 0, 0) })
        val tools = LinearLayout(this)
        tools.addView(action("Terminal host", false) { terminalDialog() }, LinearLayout.LayoutParams(0, dp(38), 1f))
        tools.addView(action("Xuất ổ đĩa", false) { exportVmDisk(vm.name) }, LinearLayout.LayoutParams(0, dp(38), 1f).apply { leftMargin = dp(6) })
        c.addView(tools.apply { setPadding(0, dp(7), 0, 0) })
        return c
    }

    private fun powerVm(name: String, start: Boolean) {
        runTask(if (start) "Đang khởi động " + name else "Đang tắt " + name) {
            if (start) requireSsh().exec("virsh start " + shQuote(name))
            else requireSsh().exec("virsh shutdown " + shQuote(name))
        }
    }

    private fun showCreateVmDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val distro = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("openSUSE KDE", "Ubuntu 24.04 Plasma", "Kali Linux", "Arch Linux", "ISO khác"))
        }
        val name = edit("Tên máy ảo", "Pengu-VM-" + (System.currentTimeMillis() % 10000))
        val iso = edit("URL ISO HTTPS (đúng kiến trúc host)", "")
        val cpuLabel = label("CPU: 4 Cores", 12f, white, true)
        val cpu = SeekBar(this).apply { max = 15; progress = 3 }
        cpu.setOnSeekBarChangeListener(simpleSeek { cpuLabel.text = "CPU: " + (it + 1) + " Cores" })
        val ramLabel = label("RAM: 6 GB", 12f, white, true)
        val ram = SeekBar(this).apply { max = 14; progress = 4 }
        ram.setOnSeekBarChangeListener(simpleSeek { ramLabel.text = "RAM: " + (it + 2) + " GB" })
        val diskLabel = label("Storage: 32 GB", 12f, white, true)
        val disk = SeekBar(this).apply { max = 15; progress = 1 }
        disk.setOnSeekBarChangeListener(simpleSeek { diskLabel.text = "Storage: " + (16 + it * 16) + " GB" })
        box.addView(label("Chọn hệ điều hành (Distro)", 13f, white, true))
        box.addView(distro, LinearLayout.LayoutParams(-1, dp(48)))
        box.addView(label("CẤU HÌNH PHẦN CỨNG", 10f, cyan, true).apply { setPadding(0, dp(12), 0, dp(5)) })
        box.addView(name, fieldParams())
        box.addView(label("URL ISO", 10f, muted, true))
        box.addView(iso, fieldParams())
        box.addView(cpuLabel); box.addView(cpu)
        box.addView(ramLabel); box.addView(ram)
        box.addView(diskLabel); box.addView(disk)
        val dialog = AlertDialog.Builder(this).setTitle("Tạo máy ảo mới")
            .setView(box).setNegativeButton("Hủy", null).setPositiveButton("Tạo & khởi chạy", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val vmName = name.text.toString().trim()
                val isoUrl = iso.text.toString().trim()
                if (!vmName.matches(Regex("[A-Za-z][A-Za-z0-9_-]{2,31}"))) {
                    toast("Tên VM cần 3–32 ký tự, bắt đầu bằng chữ."); return@setOnClickListener
                }
                if (!isoUrl.startsWith("https://", true)) {
                    toast("Nhập URL ISO HTTPS từ nguồn chính thức."); return@setOnClickListener
                }
                val distroName = distro.selectedItem.toString()
                dialog.dismiss()
                createVm(vmName, distroName, isoUrl, cpu.progress + 1, ram.progress + 2, 16 + disk.progress * 16)
            }
        }
        dialog.show()
    }

    private fun createVm(name: String, distro: String, isoUrl: String, cpus: Int, ramGb: Int, diskGb: Int) {
        val isoPath = "/var/lib/libvirt/images/" + name + "-installer.iso"
        val diskPath = "/var/lib/libvirt/images/" + name + ".qcow2"
        val used = try {
            requireSsh().exec("ss -H -ltn 2>/dev/null | awk '{print \$4}'")
                .lines().mapNotNull { it.substringAfterLast(":").toIntOrNull() }.toSet()
        } catch (_: Exception) { emptySet<Int>() }
        val vncPort = (5901..5999).firstOrNull { it !in used }
            ?: throw IllegalStateException("Host đã hết cổng VNC trống.")
        val command = "set -e; " +
            "command -v virt-install >/dev/null 2>&1 || { echo 'Thiếu virt-install. Hãy chuẩn bị host.'; exit 31; }; " +
            "test -e /dev/kvm || { echo 'Host không có /dev/kvm hoặc KVM chưa được cấp.'; exit 32; }; " +
            "virsh net-start default >/dev/null 2>&1 || true; virsh net-autostart default >/dev/null 2>&1 || true; " +
            "virsh dominfo " + shQuote(name) + " >/dev/null 2>&1 && { echo 'Tên VM đã tồn tại.'; exit 33; }; " +
            "mkdir -p /var/lib/libvirt/images; " +
            "curl -fL --retry 3 --connect-timeout 20 " + shQuote(isoUrl) + " -o " + shQuote(isoPath) + "; " +
            "qemu-img create -f qcow2 " + shQuote(diskPath) + " " + diskGb + "G; " +
            "virt-install --name " + shQuote(name) + " --memory " + (ramGb * 1024) +
            " --vcpus " + cpus + " --disk path=" + shQuote(diskPath) +
            ",format=qcow2,bus=virtio --cdrom " + shQuote(isoPath) +
            " --network network=default,model=virtio --graphics vnc,listen=127.0.0.1,port=" +
            vncPort + " --os-variant generic --noautoconsole; " +
            "echo " + shQuote("PENGUOS_VM_CREATED:" + name + ":" + distro + ":VNC=" + vncPort)
        runTask("Đang tải ISO và tạo VM " + name + " trên host…", 60 * 60_000) {
            requireSsh().runRootScript(sessionPassword, command, 60 * 60_000)
        }
    }

    private fun openVm(name: String) {
        runTask("Đang mở desktop của " + name + "…") {
            val display = requireSsh().exec("virsh vncdisplay " + shQuote(name))
            val number = Regex(":(\\d+)").find(display)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: throw IllegalStateException("Không lấy được VNC display. Máy có thể chưa chạy.")
            val vncPort = 5900 + number
            val wsPort = 6080 + number
            val script = "set -e; command -v websockify >/dev/null 2>&1 || { echo 'Thiếu websockify. Hãy chuẩn bị host.'; exit 41; }; " +
                "test -d /usr/share/novnc || { echo 'Thiếu noVNC trên host.'; exit 42; }; " +
                "if ! ss -H -ltn | grep -q ':" + wsPort + " '; then " +
                "nohup websockify --web=/usr/share/novnc 127.0.0.1:" + wsPort + " 127.0.0.1:" + vncPort +
                " >/tmp/penguos-" + name + "-websockify.log 2>&1 </dev/null & sleep 1; fi; " +
                "ss -H -ltn | grep -q ':" + wsPort + " ' || { echo 'Không mở được websockify.'; exit 43; }"
            requireSsh().runRootScript(sessionPassword, script)
            val local = ServerSocket(0).use { it.localPort }
            requireSsh().forward(local, wsPort)
            runOnUiThread { showRemoteDesktop(name, local) }
            "Đường hầm SSH/VNC đã được mở."
        }
    }

    private fun showRemoteDesktop(name: String, localPort: Int) {
        activeVmName = name
        remoteMode = true
        localForwardPort = localPort
        if (autoRotate) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK) }
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(5), dp(8), dp(5)); background = panel
        }
        top.addView(action("‹", false) { exitRemoteDesktop() }, LinearLayout.LayoutParams(dp(44), dp(40)))
        top.addView(label(name + "  ·  QEMU / VNC", 13f, white, true),
            LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) })
        top.addView(action("⌨ Phím", false) { toggleExtraKeys() }, LinearLayout.LayoutParams(dp(74), dp(40)))
        top.addView(action("Gõ", false) { textEntryDialog() }, LinearLayout.LayoutParams(dp(58), dp(40)).apply { leftMargin = dp(5) })
        root.addView(top)
        val web = WebView(this)
        remoteWeb = web
        web.setBackgroundColor(Color.BLACK)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.allowContentAccess = false
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        web.webChromeClient = WebChromeClient()
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        val extras = buildExtraKeysBar().apply {
            tag = "extra_keys_bar"
            visibility = if (showExtraKeys) View.VISIBLE else View.GONE
        }
        root.addView(extras)
        setContentView(root)
        web.loadUrl("file:///android_asset/desktop.html?port=" + localPort)
        web.requestFocus()
    }

    private fun buildExtraKeysBar(): HorizontalScrollView {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; setBackgroundColor(Color.rgb(13, 24, 38))
        }
        val row = LinearLayout(this).apply { setPadding(dp(6), dp(5), dp(6), dp(5)) }
        val keys = listOf(
            "ESC" to 0xff1b, "TAB" to 0xff09, "CTRL" to 0xffe3, "ALT" to 0xffe9,
            "SUPER" to 0xffeb, "SHIFT" to 0xffe1, "F1" to 0xffbe, "F2" to 0xffbf,
            "F3" to 0xffc0, "F4" to 0xffc1, "F5" to 0xffc2, "F6" to 0xffc3,
            "F7" to 0xffc4, "F8" to 0xffc5, "F9" to 0xffc6, "F10" to 0xffc7,
            "F11" to 0xffc8, "F12" to 0xffc9, "←" to 0xff51, "↑" to 0xff52,
            "↓" to 0xff54, "→" to 0xff53, "ENTER" to 0xff0d, "BACK" to 0xff08
        )
        keys.forEach { item ->
            row.addView(action(item.first, false) { tapRemoteKey(item.second) },
                LinearLayout.LayoutParams(dp(if (item.first.length > 3) 60 else 48), dp(38)).apply { rightMargin = dp(5) })
        }
        scroll.addView(row)
        return scroll
    }

    private fun toggleExtraKeys() {
        showExtraKeys = !showExtraKeys
        prefs.edit().putBoolean("extra_keys", showExtraKeys).apply()
        window.decorView.findViewWithTag<View>("extra_keys_bar")?.visibility =
            if (showExtraKeys) View.VISIBLE else View.GONE
    }

    private fun tapRemoteKey(keysym: Int) {
        sendRemoteKey(keysym, true)
        remoteWeb?.postDelayed({ sendRemoteKey(keysym, false) }, 120)
    }

    private fun sendRemoteKey(keysym: Int, down: Boolean) {
        remoteWeb?.evaluateJavascript("window.PenguDesk && window.PenguDesk.sendKey(" + keysym + "," + down + ")", null)
    }

    private fun textEntryDialog() {
        val input = edit("Nhập nội dung gửi tới Linux", "")
        val dialog = AlertDialog.Builder(this).setTitle("Bàn phím ảo")
            .setView(input).setNegativeButton("Hủy", null).setPositiveButton("Gửi", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val js = "window.PenguDesk && window.PenguDesk.sendText(" +
                    org.json.JSONObject.quote(input.text.toString()) + ")"
                remoteWeb?.evaluateJavascript(js, null)
                dialog.dismiss()
            }
        }
        dialog.show()
        input.requestFocus()
    }

    private fun exitRemoteDesktop() {
        localForwardPort?.let { ssh?.removeForward(it) }
        localForwardPort = null
        remoteWeb?.evaluateJavascript("window.PenguDesk && window.PenguDesk.disconnect()", null)
        remoteWeb?.destroy()
        remoteWeb = null
        remoteMode = false
        activeVmName = ""
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        setContentView(appRoot)
        renderPage()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (remoteMode) {
            val sym = keySym(event.keyCode)
            if (sym != 0) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    if (event.repeatCount == 0) {
                        pressedKeys[event.keyCode] = sym
                        sendRemoteKey(sym, true)
                    }
                    return true
                }
                if (event.action == KeyEvent.ACTION_UP) {
                    sendRemoteKey(pressedKeys.remove(event.keyCode) ?: sym, false)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun keySym(code: Int): Int = when {
        code in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 97 + code - KeyEvent.KEYCODE_A
        code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> 48 + code - KeyEvent.KEYCODE_0
        code in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 -> 0xffbe + code - KeyEvent.KEYCODE_F1
        code == KeyEvent.KEYCODE_ENTER -> 0xff0d
        code == KeyEvent.KEYCODE_DEL -> 0xff08
        code == KeyEvent.KEYCODE_FORWARD_DEL -> 0xffff
        code == KeyEvent.KEYCODE_TAB -> 0xff09
        code == KeyEvent.KEYCODE_ESCAPE -> 0xff1b
        code == KeyEvent.KEYCODE_SPACE -> 0x20
        code == KeyEvent.KEYCODE_DPAD_LEFT -> 0xff51
        code == KeyEvent.KEYCODE_DPAD_UP -> 0xff52
        code == KeyEvent.KEYCODE_DPAD_RIGHT -> 0xff53
        code == KeyEvent.KEYCODE_DPAD_DOWN -> 0xff54
        code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_MOVE_HOME -> 0xff50
        code == KeyEvent.KEYCODE_MOVE_END -> 0xff57
        code == KeyEvent.KEYCODE_PAGE_UP -> 0xff55
        code == KeyEvent.KEYCODE_PAGE_DOWN -> 0xff56
        code == KeyEvent.KEYCODE_SHIFT_LEFT || code == KeyEvent.KEYCODE_SHIFT_RIGHT -> 0xffe1
        code == KeyEvent.KEYCODE_CTRL_LEFT || code == KeyEvent.KEYCODE_CTRL_RIGHT -> 0xffe3
        code == KeyEvent.KEYCODE_ALT_LEFT || code == KeyEvent.KEYCODE_ALT_RIGHT -> 0xffe9
        code == KeyEvent.KEYCODE_META_LEFT || code == KeyEvent.KEYCODE_META_RIGHT -> 0xffeb
        code == KeyEvent.KEYCODE_INSERT -> 0xff63
        code == KeyEvent.KEYCODE_BACK -> 0xff1b
        else -> 0
    }

    private fun snapshotDialog(name: String) {
        thread {
            try {
                val snapshots = requireSsh().exec("virsh snapshot-list --name " + shQuote(name) + " 2>/dev/null || true")
                    .lines().map { it.trim() }.filter { it.matches(Regex("[A-Za-z0-9_.-]{1,80}")) }
                runOnUiThread {
                    val options = arrayOf("＋ Tạo snapshot mới") + snapshots.toTypedArray()
                    AlertDialog.Builder(this).setTitle("Snapshot · " + name).setItems(options) { _, which ->
                        if (which == 0) createSnapshot(name) else restoreSnapshot(name, snapshots[which - 1])
                    }.setNegativeButton("Đóng", null).show()
                }
            } catch (e: Exception) { runOnUiThread { toast(e.message ?: "Không đọc được snapshot") } }
        }
    }

    private fun createSnapshot(name: String) {
        val snap = "penguos-" + System.currentTimeMillis()
        runTask("Đang tạo snapshot…") {
            requireSsh().exec("virsh snapshot-create-as " + shQuote(name) + " " +
                shQuote(snap) + " --description " + shQuote("Created by PenguOS"))
        }
    }

    private fun restoreSnapshot(name: String, snapshot: String) {
        AlertDialog.Builder(this).setTitle("Khôi phục snapshot?")
            .setMessage("Máy ảo sẽ quay về trạng thái đã lưu. Dữ liệu mới hơn snapshot có thể bị mất.")
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Khôi phục") { _, _ ->
                runTask("Đang khôi phục snapshot…") {
                    requireSsh().exec("virsh snapshot-revert " + shQuote(name) + " " + shQuote(snapshot))
                }
            }.show()
    }

    private fun exportVmDisk(name: String) {
        AlertDialog.Builder(this).setTitle("Xuất ổ đĩa VM")
            .setMessage("Tạo bản sao QCOW2 trong thư mục chia sẻ của host. Cần đủ dung lượng Linux host.")
            .setNegativeButton("Hủy", null).setPositiveButton("Xuất") { _, _ ->
                runTask("Đang xuất ổ đĩa…", 60 * 60_000) {
                    val home = requireSsh().exec("printf '%s' \"\$HOME\"")
                    val dest = home + "/PenguOS-Share/" + name + "-export.qcow2"
                    val script = "set -e; mkdir -p " + shQuote(home + "/PenguOS-Share") +
                        "; qemu-img convert -p -O qcow2 " +
                        shQuote("/var/lib/libvirt/images/" + name + ".qcow2") + " " + shQuote(dest) +
                        "; chmod 644 " + shQuote(dest) + "; echo " + shQuote("Đã xuất " + dest)
                    requireSsh().runRootScript(sessionPassword, script, 60 * 60_000)
                }
            }.show()
    }

    private fun terminalDialog() {
        val input = edit("Lệnh shell trên Linux host", "uname -a")
        val output = TextView(this).apply {
            setTextColor(white); textSize = 11f; typeface = Typeface.MONOSPACE
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(input, fieldParams())
        wrap.addView(output)
        val dialog = AlertDialog.Builder(this).setTitle("Terminal · Linux host")
            .setView(wrap).setNegativeButton("Đóng", null).setPositiveButton("Chạy lệnh", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val command = input.text.toString()
                if (command.isBlank()) return@setOnClickListener
                output.text = "Đang chạy…"
                thread {
                    try {
                        val result = requireSsh().exec(command, 120_000)
                        runOnUiThread { output.text = result.ifBlank { "(Lệnh hoàn tất, không có output)" } }
                    } catch (e: Exception) { runOnUiThread { output.text = e.message ?: "Lệnh thất bại" } }
                }
            }
        }
        dialog.show()
    }

    private fun renderFilesPage() {
        pageContent.addView(label("Chia sẻ tệp", 24f, white, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        pageContent.addView(label("SFTP tới thư mục PenguOS-Share trên Linux host.", 12f, muted))
        if (ssh?.isConnected() != true) {
            pageContent.addView(card().apply { addView(label("Hãy kết nối SSH ở tab Máy ảo trước.", 13f, white)) })
            return
        }
        pageContent.addView(card().apply {
            addView(label("THƯ MỤC CHIA SẺ TRÊN HOST", 10f, cyan, true))
            addView(label(sharePath, 11f, white))
            val row = LinearLayout(this@MainActivity)
            row.addView(action("＋ Tải lên", true) {
                startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*" }, REQ_UPLOAD)
            }, LinearLayout.LayoutParams(0, dp(44), 1f))
            row.addView(action("Làm mới", false) { renderPage() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(7) })
            addView(row)
        })
        val files = try { requireSsh().listFiles(sharePath) } catch (_: Exception) { emptyList() }
        if (files.isEmpty()) pageContent.addView(card().apply {
            addView(label("Chưa có tệp trong thư mục chia sẻ.", 12f, muted))
        }) else files.forEach { file ->
            val row = card()
            val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            line.addView(label("▰  " + file, 13f, white, true), LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(action("Tải về", false) { downloadFile(file) }, LinearLayout.LayoutParams(dp(90), dp(40)))
            row.addView(line)
            pageContent.addView(row)
        }
    }

    private fun downloadFile(file: String) {
        val safe = file.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        pendingDownload = file
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "application/octet-stream"
            putExtra(Intent.EXTRA_TITLE, safe)
        }, REQ_DOWNLOAD)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data?.data == null) return
        val uri = data.data!!
        if (requestCode == REQ_UPLOAD) {
            val input = contentResolver.openInputStream(uri) ?: return
            val name = displayName(uri).replace(Regex("[^A-Za-z0-9._ -]"), "_")
            runTask("Đang tải tệp lên Linux host…") {
                try { requireSsh().upload(input, sharePath + "/" + name) } finally { input.close() }
                "Đã tải lên " + name
            }
        } else if (requestCode == REQ_DOWNLOAD) {
            val remote = pendingDownload ?: return
            pendingDownload = null
            val output = contentResolver.openOutputStream(uri) ?: return
            runTask("Đang tải tệp từ Linux host…", 10 * 60_000) {
                try { requireSsh().download(sharePath + "/" + remote, output) } finally { output.close() }
                "Đã tải về " + remote
            }
        }
    }

    private fun displayName(uri: Uri): String {
        var name = "upload-" + System.currentTimeMillis()
        var cursor: Cursor? = null
        try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index) ?: name
            }
        } catch (_: Exception) {
        } finally { cursor?.close() }
        return name
    }

    private fun renderMonitorPage() {
        pageContent.addView(label("Giám sát", 24f, white, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        pageContent.addView(label("Số liệu đọc trực tiếp từ Linux host và libvirt.", 12f, muted))
        if (ssh?.isConnected() != true) {
            pageContent.addView(card().apply { addView(label("Kết nối SSH để đọc tài nguyên thật.", 13f, white)) })
            return
        }
        pageContent.addView(action("↻  Cập nhật số liệu", true) { renderMonitorPage() })
        val output = TextView(this).apply {
            text = "Đang truy vấn host…"; setTextColor(white); textSize = 12f
            typeface = Typeface.MONOSPACE; setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(panel, 16, Color.rgb(44, 62, 86))
        }
        pageContent.addView(output, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        thread {
            try {
                val command = "echo '=== HOST ==='; uname -a; echo; echo '=== UPTIME ==='; uptime; echo; " +
                    "echo '=== MEMORY ==='; free -h; echo; echo '=== DISK ==='; df -h /; echo; " +
                    "echo '=== KVM ==='; (test -e /dev/kvm && echo '/dev/kvm available') || echo '/dev/kvm missing'; " +
                    "echo; echo '=== LIBVIRT VMS ==='; virsh list --all"
                val result = requireSsh().exec(command)
                runOnUiThread { output.text = result }
            } catch (e: Exception) { runOnUiThread { output.text = e.message ?: "Không đọc được số liệu." } }
        }
    }

    private fun renderSettingsPage() {
        pageContent.addView(label("Cài đặt", 24f, white, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        pageContent.addView(label("Điều khiển màn hình và kết nối PenguOS.", 12f, muted))
        pageContent.addView(card().apply {
            addView(label("HIỂN THỊ & XOAY MÀN HÌNH", 10f, cyan, true))
            addView(switchRow("Tự xoay ngang khi vào máy ảo", autoRotate) {
                autoRotate = it; prefs.edit().putBoolean("auto_rotate", it).apply()
            })
            addView(switchRow("Hiện thanh phím phụ", showExtraKeys) {
                showExtraKeys = it; prefs.edit().putBoolean("extra_keys", it).apply()
            })
            addView(label("Độ phân giải và tần số quét phụ thuộc desktop/VM guest; app không báo thông số chưa đọc được.", 10f, muted))
        })
        pageContent.addView(card().apply {
            addView(label("KẾT NỐI & BẢO MẬT", 10f, cyan, true))
            addView(label("SSH host: " + if (ssh?.isConnected() == true) connectedHost else "Chưa kết nối", 12f, white))
            addView(label("Host key được ghim SHA-256. Mật khẩu không lưu. VNC chỉ đi qua SSH local port-forward.", 11f, muted))
            addView(action("Ngắt kết nối SSH", false) {
                if (remoteMode) exitRemoteDesktop()
                ssh?.close(); ssh = null; sessionPassword = ""
                connectedHost = ""; connectedUser = ""; sharePath = ""
                renderPage()
            })
        })
        pageContent.addView(card().apply {
            addView(label("PENGUOS 1.0.0", 11f, white, true))
            addView(label("Android 8.1 trở lên · Ubuntu/Debian host · QEMU/KVM · libvirt · noVNC", 10f, muted))
        })
    }

    private fun switchRow(title: String, initial: Boolean, changed: (Boolean) -> Unit): View {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8))
        }
        row.addView(label(title, 12f, white), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, value -> changed(value) }
        })
        return row
    }

    private fun runTask(title: String, timeout: Long = 60_000, task: () -> String) {
        val progress = busyDialog(title)
        thread {
            try {
                val result = task()
                runOnUiThread {
                    progress.dismiss()
                    if (!result.isNullOrBlank()) toast(result.take(180)) else toast("Đã hoàn tất.")
                    if (!remoteMode) renderPage()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    progress.dismiss()
                    AlertDialog.Builder(this).setTitle("Tác vụ thất bại")
                        .setMessage(e.message ?: "Lỗi không xác định.")
                        .setPositiveButton("Đóng", null).show()
                }
            }
        }
    }

    private fun busyDialog(message: String): AlertDialog {
        val wrap = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(22), dp(16), dp(22), dp(16))
            addView(ProgressBar(this@MainActivity), LinearLayout.LayoutParams(dp(30), dp(30)))
            addView(label(message, 12f, white).apply { setPadding(dp(14), 0, 0, 0) })
        }
        return AlertDialog.Builder(this).setView(wrap).setCancelable(false).create().also { it.show() }
    }

    private fun requireSsh(): PenguSsh = ssh?.takeIf { it.isConnected() }
        ?: throw IllegalStateException("Chưa kết nối Linux host qua SSH.")

    private fun renderFilesPagePlaceholder() {}

    private fun edit(hintText: String, value: String, type: Int = InputType.TYPE_CLASS_TEXT): EditText {
        return EditText(this).apply {
            hint = hintText; setText(value); inputType = type; setSingleLine(true)
            textSize = 13f; setTextColor(white); setHintTextColor(Color.rgb(112, 128, 151))
            setPadding(dp(13), 0, dp(13), 0)
            background = rounded(Color.rgb(11, 19, 31), 12, Color.rgb(55, 72, 98))
        }
    }

    private fun fieldParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, dp(49)).apply { topMargin = dp(7); bottomMargin = dp(4) }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false): TextView {
        return TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14))
        background = rounded(panel, 18, Color.rgb(42, 59, 82))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); bottomMargin = dp(3) }
    }

    private fun action(title: String, primary: Boolean, click: () -> Unit): TextView {
        return TextView(this).apply {
            text = title; textSize = 12f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(if (primary) Color.WHITE else Color.rgb(204, 219, 239))
            background = if (primary) rounded(blue, 13, Color.rgb(85, 210, 255))
                else rounded(panel2, 13, Color.rgb(55, 73, 98))
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { click() }
        }
    }

    private fun rounded(color: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke) }

    private fun simpleSeek(callback: (Int) -> Unit): SeekBar.OnSeekBarChangeListener =
        object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = callback(progress)
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        }

    private fun shQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
    }

    override fun onBackPressed() {
        if (remoteMode) { exitRemoteDesktop(); return }
        super.onBackPressed()
    }

    override fun onDestroy() {
        if (remoteMode) localForwardPort?.let { ssh?.removeForward(it) }
        remoteWeb?.destroy()
        ssh?.close()
        super.onDestroy()
    }
}

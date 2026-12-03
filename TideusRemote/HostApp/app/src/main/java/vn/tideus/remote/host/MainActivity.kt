package vn.tideus.remote.host

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.security.SecureRandom

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var statusDot: TextView
    private lateinit var controlSwitch: Switch
    private lateinit var startHostButton: TextView
    private val prefs by lazy { getSharedPreferences("host", MODE_PRIVATE) }
    private val projectionRequest = 7001
    private val canvas = Color.rgb(8, 13, 24)
    private val panel = Color.rgb(19, 28, 44)
    private val ink = Color.rgb(242, 246, 255)
    private val muted = Color.rgb(151, 164, 188)
    private val violet = Color.rgb(132, 112, 255)

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            updateStatus(intent?.getStringExtra(HostStreamService.EXTRA_STATUS) ?: "Host đang hoạt động")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas

        val deviceId = prefs.getString("device_id", null) ?: createKey(18).also {
            prefs.edit().putString("device_id", it).apply()
        }
        val token = prefs.getString("device_token", null) ?: createKey(32).also {
            prefs.edit().putString("device_token", it).apply()
        }

        val scroll = ScrollView(this).apply { isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 13, 24), Color.rgb(19, 19, 43), Color.rgb(8, 13, 24))
            )
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "T"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = rounded(violet, 17, 0)
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            addView(text("TIDEUS REMOTE", 13f, ink, true))
            addView(text("HOST DEVICE NODE", 9f, muted, true))
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pill("HOST APP", violet))
        root.addView(header)
        root.addView(text("HOST CONTROL CENTER", 10f, violet, true).apply {
            setPadding(0, dp(24), 0, dp(3))
        })
        root.addView(text("Điện thoại luôn\nsẵn sàng từ xa", 27f, ink, true).apply {
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(4), 0, 0)
        })
        root.addView(text("Kết nối Controller qua Internet — không cần cùng Wi-Fi.", 13f, muted))

        val statusCard = card()
        statusCard.addView(text("TRẠNG THÁI THIẾT BỊ", 10f, violet, true))
        val statusRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        statusDot = TextView(this).apply {
            text = "●"; textSize = 17f; setTextColor(Color.rgb(247, 177, 84))
        }
        statusRow.addView(statusDot)
        statusText = text("Chưa bật Host", 16f, ink, true).apply {
            setPadding(dp(8), 0, 0, 0)
        }
        statusRow.addView(statusText, LinearLayout.LayoutParams(0, -2, 1f))
        statusRow.addView(pill("ANDROID HOST", Color.rgb(43, 103, 101)))
        statusCard.addView(statusRow)
        statusCard.addView(text("Máy chủ báo hiệu: ${BuildConfig.SIGNALING_URL}", 10f, muted))
        statusCard.addView(switchControl())
        startHostButton = actionButton("BẬT HOST VÀ CHIA SẺ MÀN HÌNH", true) { requestCapture() }
        statusCard.addView(startHostButton)
        statusCard.addView(actionButton("DỪNG HOST", false) {
            stopService(Intent(this, HostStreamService::class.java))
            updateStatus("Đã dừng Host")
        })
        root.addView(statusCard)

        val identity = card()
        identity.addView(text("GHÉP THIẾT BỊ", 10f, violet, true))
        identity.addView(text("Dùng ID hoặc Token để liên kết Controller. Chỉ nhập một trong hai, không cần email.", 12f, muted))
        identity.addView(credentialCard("DEVICE ID", deviceId, "ID") { copy(deviceId, "ID") })
        identity.addView(credentialCard("SECRET TOKEN", token, "TOKEN") { copy(token, "Token") })
        identity.addView(text("Giữ kín cả ID và Token. Người có một trong hai đều có thể yêu cầu kết nối tới Host.", 10f, Color.rgb(235, 184, 112)))
        root.addView(identity)

        val permissions = card()
        permissions.addView(text("CÀI ĐẶT QUYỀN", 10f, violet, true))
        permissions.addView(text("Cần bật Trợ năng để nhận chạm/vuốt và quyền quản trị để khóa màn hình từ xa.", 12f, muted))
        permissions.addView(actionButton("MỞ CÀI ĐẶT TRỢ NĂNG", false) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        permissions.addView(actionButton("CHO PHÉP CHẠY NỀN LIÊN TỤC", false) {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 23) {
                    val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = android.net.Uri.parse("package:$packageName")
                    }
                    startActivity(request)
                } else {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(this, "Mở Cài đặt pin và cho phép Tideus Remote chạy nền.", Toast.LENGTH_LONG).show()
                }
            }
        })
        permissions.addView(actionButton("CHO PHÉP KHÓA MÀN HÌNH", false) {
            val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val component = ComponentName(this, TideusDeviceAdminReceiver::class.java)
            if (!dpm.isAdminActive(component)) {
                startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(
                    DevicePolicyManager.EXTRA_DEVICE_ADMIN, component
                ).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Cho phép Controller khóa màn hình thiết bị Host khi bạn yêu cầu."))
            } else Toast.makeText(this, "Quyền khóa màn hình đã bật", Toast.LENGTH_SHORT).show()
        })
        root.addView(permissions)
        root.addView(text("Host dùng dịch vụ nền có thông báo thường trực. Vuốt ứng dụng khỏi đa nhiệm không chủ động dừng Host.", 11f, muted).apply {
            setPadding(dp(2), dp(16), dp(2), 0)
        })
        root.addView(text("TIDEUS REMOTE  ·  ANDROID 8.1+", 9f, Color.rgb(88, 104, 128), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        })
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun switchControl() = Switch(this).apply {
        text = "Cho phép điều khiển màn hình và âm lượng"
        setTextColor(ink)
        textSize = 12f
        isChecked = prefs.getBoolean("allow_control", true)
        setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("allow_control", checked).apply() }
    }.also { controlSwitch = it }

    override fun onResume() {
        super.onResume()
        registerReceiver(statusReceiver, IntentFilter(HostStreamService.ACTION_STATUS))
        if (HostStreamService.isServiceRunning(this)) {
            updateStatus("Host đang chạy nền · Không cần bật lại")
        } else {
            refreshHostRunningState()
        }
    }

    override fun onPause() {
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) {}
        super.onPause()
    }

    private fun refreshHostRunningState() {
        if (!::startHostButton.isInitialized) return
        val running = HostStreamService.isServiceRunning(this)
        startHostButton.isEnabled = !running
        startHostButton.alpha = if (running) 0.55f else 1f
        startHostButton.text = if (running) "HOST ĐANG CHẠY · KHÔNG CẦN BẬT LẠI"
            else "BẬT HOST VÀ CHIA SẺ MÀN HÌNH"
    }

    private fun updateStatus(message: String) {
        if (::statusText.isInitialized) statusText.text = message
        if (::startHostButton.isInitialized) refreshHostRunningState()
        if (::statusDot.isInitialized) {
            val color = when {
                message.contains("lỗi", true) || message.contains("đã dừng", true) -> Color.rgb(244, 104, 120)
                message.contains("trực tuyến", true) ||
                    message.contains("đã kết nối", true) ||
                    message.contains("chạy nền", true) -> Color.rgb(59, 202, 153)
                else -> Color.rgb(247, 177, 84)
            }
            statusDot.setTextColor(color)
        }
    }

    private fun requestCapture() {
        if (HostStreamService.isServiceRunning(this)) {
            updateStatus("Host đang chạy nền · Không cần bật lại")
            refreshHostRunningState()
            Toast.makeText(this, "Host đã bật rồi. Không cần chia sẻ màn hình lần nữa.", Toast.LENGTH_SHORT).show()
            return
        }
        prefs.edit().putBoolean("allow_control", controlSwitch.isChecked).apply()
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), projectionRequest)
    }

    @Deprecated("Activity result API kept for Android 8.1 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == projectionRequest) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                val service = Intent(this, HostStreamService::class.java).apply {
                    putExtra(HostStreamService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(HostStreamService.EXTRA_RESULT_DATA, data)
                    putExtra(HostStreamService.EXTRA_SERVER, BuildConfig.SIGNALING_URL)
                    putExtra(HostStreamService.EXTRA_DEVICE_ID, prefs.getString("device_id", ""))
                    putExtra(HostStreamService.EXTRA_TOKEN, prefs.getString("device_token", ""))
                }
                startForegroundService(service)
                updateStatus("Đang khởi động Host…")
            } else Toast.makeText(this, "Bạn chưa cấp quyền chia sẻ màn hình", Toast.LENGTH_SHORT).show()
        }
    }

    private fun createKey(size: Int): String {
        val bytes = ByteArray(size)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun copy(value: String, label: String) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(this, "Đã sao chép $label", Toast.LENGTH_SHORT).show()
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = rounded(panel, 20, Color.rgb(39, 52, 74))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
    }

    private fun credentialCard(title: String, value: String, short: String, copyAction: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(12), dp(11), dp(12), dp(9))
        background = rounded(Color.rgb(10, 17, 30), 14, Color.rgb(39, 52, 74))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }
        addView(text(title, 9f, muted, true))
        addView(text(value, 13f, ink, true))
        addView(actionButton("SAO CHÉP $short", false) { copyAction() })
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(5))
    }

    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun pill(value: String, color: Int) = TextView(this).apply {
        text = value; textSize = 9f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = rounded(color, 40, 0)
    }

    private fun actionButton(value: String, primary: Boolean, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        background = if (primary) GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.rgb(117, 95, 255), Color.rgb(91, 112, 247))
        ).apply { cornerRadius = dp(14).toFloat() } else rounded(Color.rgb(35, 48, 68), 14, 0)
        layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(9) }
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
package vn.tideus.remote.host

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.*
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import java.security.SecureRandom

class MainActivity : AppCompatActivity() {
    private lateinit var statusText: TextView
    private lateinit var controlSwitch: Switch
    private val prefs by lazy { getSharedPreferences("host", MODE_PRIVATE) }
    private val projectionRequest = 7001

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            statusText.text = intent?.getStringExtra(HostStreamService.EXTRA_STATUS) ?: "Đang hoạt động"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF090D17.toInt()
        window.navigationBarColor = 0xFF090D17.toInt()
        val deviceId = prefs.getString("device_id", null) ?: createKey(18).also {
            prefs.edit().putString("device_id", it).apply()
        }
        val token = prefs.getString("device_token", null) ?: createKey(32).also {
            prefs.edit().putString("device_token", it).apply()
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(22))
            setBackgroundColor(0xFF090D17.toInt())
        }
        root.addView(text("TIDEUS  /  HOST", 12f, 0xFF9A8CFF.toInt(), true))
        root.addView(text("Biến điện thoại thành thiết bị từ xa", 23f, 0xFFFFFFFF.toInt(), true))
        root.addView(text("Thiết bị này sẽ phát màn hình và nhận lệnh từ Controller.", 13f, 0xFF9BA7BC.toInt()))

        val identity = card()
        identity.addView(text("THÔNG TIN GHÉP THIẾT BỊ", 11f, 0xFF9A8CFF.toInt(), true))
        identity.addView(text("ID thiết bị", 12f, 0xFF9BA7BC.toInt()))
        identity.addView(text(deviceId, 15f, 0xFFFFFFFF.toInt(), true))
        identity.addView(actionButton("Sao chép ID") { copy(deviceId, "ID") })
        identity.addView(text("Token thiết bị", 12f, 0xFF9BA7BC.toInt()))
        identity.addView(text(token, 14f, 0xFFFFFFFF.toInt(), true))
        identity.addView(actionButton("Sao chép Token") { copy(token, "Token") })
        identity.addView(text("Chỉ cần nhập ID hoặc Token ở Controller. Hãy giữ bí mật cả hai thông tin này.", 12f, 0xFF9BA7BC.toInt()))
        root.addView(identity)

        val serviceCard = card()
        serviceCard.addView(text("TRẠNG THÁI HOST", 11f, 0xFF9A8CFF.toInt(), true))
        statusText = text("Chưa bật dịch vụ", 16f, 0xFFFFFFFF.toInt(), true)
        serviceCard.addView(statusText)
        serviceCard.addView(text("Máy chủ: ${BuildConfig.SIGNALING_URL}", 11f, 0xFF9BA7BC.toInt()))
        controlSwitch = Switch(this).apply {
            text = "Cho phép điều khiển màn hình và âm lượng"
            setTextColor(0xFFFFFFFF.toInt())
            isChecked = prefs.getBoolean("allow_control", true)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean("allow_control", checked).apply() }
        }
        serviceCard.addView(controlSwitch)
        serviceCard.addView(actionButton("BẬT HOST VÀ CHIA SẺ MÀN HÌNH", true) { requestCapture() })
        serviceCard.addView(actionButton("DỪNG HOST") {
            stopService(Intent(this, HostStreamService::class.java))
            statusText.text = "Đã dừng Host"
        })
        root.addView(serviceCard)

        val permissions = card()
        permissions.addView(text("QUYỀN ĐIỀU KHIỂN", 11f, 0xFF9A8CFF.toInt(), true))
        permissions.addView(actionButton("Bật quyền Trợ năng") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        permissions.addView(actionButton("Cho phép khóa màn hình từ xa") {
            val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
            val component = ComponentName(this, TideusDeviceAdminReceiver::class.java)
            if (!dpm.isAdminActive(component)) {
                startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(
                    DevicePolicyManager.EXTRA_DEVICE_ADMIN, component
                ).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Cho phép Controller khóa màn hình thiết bị Host khi bạn yêu cầu."))
            } else Toast.makeText(this, "Quyền khóa màn hình đã bật", Toast.LENGTH_SHORT).show()
        })
        permissions.addView(text("Android vẫn cần bạn xác nhận chia sẻ màn hình. Khi thoát giao diện, dịch vụ Host tiếp tục chạy với thông báo thường trực.", 12f, 0xFF9BA7BC.toInt()))
        root.addView(permissions)
        root.addView(text("Tideus Remote Host · Android 8.1 trở lên", 11f, 0xFF657187.toInt()))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(statusReceiver, IntentFilter(HostStreamService.ACTION_STATUS))
    }

    override fun onPause() {
        try { unregisterReceiver(statusReceiver) } catch (_: Exception) {}
        super.onPause()
    }

    private fun requestCapture() {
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
                statusText.text = "Đang khởi động Host..."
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
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(0xFF141C2B.toInt()); cornerRadius = dp(18).toFloat()
            setStroke(dp(1), 0xFF27334A.toInt())
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(5), 0, dp(7))
    }

    private fun actionButton(label: String, prominent: Boolean = false, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; textSize = 13f
        setTextColor(0xFFFFFFFF.toInt())
        backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (prominent) 0xFF6654E8.toInt() else 0xFF26344B.toInt()
        )
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
}
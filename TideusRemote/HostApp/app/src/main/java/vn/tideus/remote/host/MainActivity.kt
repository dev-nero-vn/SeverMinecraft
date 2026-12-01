package vn.tideus.remote.host

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var serverInput: EditText
    private lateinit var roomText: TextView
    private lateinit var controlSwitch: Switch
    private val projectionRequest = 7001

    private val roomReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            roomText.text = "Mã phòng: ${intent?.getStringExtra(HostStreamService.EXTRA_ROOM) ?: "đang tạo..."}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 32, 24, 24)
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(0xFF101018.toInt())
        }
        fun label(value: String, size: Float = 16f) = TextView(this).apply {
            text = value; textSize = size; setTextColor(0xFFFFFFFF.toInt()); setPadding(0, 10, 0, 10)
        }
        root.addView(label("TIDEUS REMOTE · HOST", 22f))
        root.addView(label("Cài trên điện thoại cần chia sẻ màn hình."))
        serverInput = EditText(this).apply {
            hint = "wss://ten-mien-may-chu"
            setSingleLine(true)
            setText("")
            setTextColor(0xFFFFFFFF.toInt()); setHintTextColor(0xFFAAAAAA.toInt())
        }
        root.addView(serverInput, LinearLayout.LayoutParams(-1, -2))
        controlSwitch = Switch(this).apply {
            text = "Cho phép điều khiển chạm từ Viewer"
            setTextColor(0xFFFFFFFF.toInt())
            isChecked = false
        }
        root.addView(controlSwitch)
        val accessibility = Button(this).apply {
            text = "Mở cài đặt Trợ năng"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        root.addView(accessibility, LinearLayout.LayoutParams(-1, -2))
        val start = Button(this).apply {
            text = "BẮT ĐẦU CHIA SẺ MÀN HÌNH"
            setOnClickListener { requestCapture() }
        }
        root.addView(start, LinearLayout.LayoutParams(-1, -2))
        roomText = label("Chưa có phiên chia sẻ", 20f)
        root.addView(roomText)
        val stop = Button(this).apply {
            text = "DỪNG CHIA SẺ"
            setOnClickListener {
                stopService(Intent(this@MainActivity, HostStreamService::class.java))
                getSharedPreferences("host", MODE_PRIVATE).edit().remove("last_room").apply()
                roomText.text = "Đã dừng chia sẻ"
            }
        }
        root.addView(stop, LinearLayout.LayoutParams(-1, -2))
        root.addView(label("Android sẽ hiện hộp thoại xác nhận chia sẻ màn hình. Chủ máy cần tự bật Trợ năng nếu muốn điều khiển.", 13f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        registerReceiver(roomReceiver, IntentFilter(HostStreamService.ACTION_ROOM))
        val savedRoom = getSharedPreferences("host", MODE_PRIVATE).getString("last_room", null)
        if (!savedRoom.isNullOrBlank()) roomText.text = "Mã phòng: $savedRoom"
    }

    override fun onPause() {
        try { unregisterReceiver(roomReceiver) } catch (_: Exception) {}
        super.onPause()
    }

    private fun requestCapture() {
        val server = serverInput.text.toString().trim()
        if (!(server.startsWith("ws://") || server.startsWith("wss://"))) {
            Toast.makeText(this, "Nhập địa chỉ ws:// hoặc wss:// của máy chủ", Toast.LENGTH_LONG).show(); return
        }
        getSharedPreferences("host", MODE_PRIVATE).edit().putBoolean("allow_control", controlSwitch.isChecked).apply()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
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
                    putExtra(HostStreamService.EXTRA_SERVER, serverInput.text.toString().trim())
                }
                startForegroundService(service)
                roomText.text = "Đang kết nối máy chủ..."
            } else Toast.makeText(this, "Bạn chưa cho phép chia sẻ màn hình", Toast.LENGTH_SHORT).show()
        }
    }
}

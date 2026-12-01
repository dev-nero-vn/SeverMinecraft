package vn.tideus.remote.viewer

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import kotlin.math.abs

/** VM-like viewer: the remote phone is displayed in a large viewport and touch is forwarded to Host. */
class MainActivity : AppCompatActivity() {
    private lateinit var serverInput: EditText
    private lateinit var roomInput: EditText
    private lateinit var status: TextView
    private lateinit var renderer: SurfaceViewRenderer
    private var rtc: ViewerRtc? = null
    private var egl: EglBase? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downAt = 0L
    private val remoteAspect = 9f / 16f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(12, 14, 22)
        window.navigationBarColor = Color.rgb(12, 14, 22)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(12, 14, 22))
        }
        val title = TextView(this).apply {
            text = "TIDEUS REMOTE  /  MÁY ĐIỀU KHIỂN"
            textSize = 17f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(8))
        }
        root.addView(title)
        val connectionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        serverInput = field("wss://địa-chỉ-máy-chủ").apply { textSize = 12f }
        roomInput = field("Mã phòng").apply { textSize = 14f; inputType = android.text.InputType.TYPE_CLASS_NUMBER; filters = arrayOf(android.text.InputFilter.LengthFilter(6)) }
        connectionRow.addView(serverInput, LinearLayout.LayoutParams(0, dp(48), 3f))
        connectionRow.addView(roomInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(connectionRow)
        val connectRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val connect = Button(this).apply { text = "KẾT NỐI"; setOnClickListener { connectToHost() } }
        val disconnect = Button(this).apply { text = "NGẮT"; setOnClickListener { disconnect() } }
        connectRow.addView(connect, LinearLayout.LayoutParams(0, dp(44), 1f))
        connectRow.addView(disconnect, LinearLayout.LayoutParams(0, dp(44), 1f))
        root.addView(connectRow)
        status = TextView(this).apply {
            text = "Chưa kết nối · Nhập địa chỉ máy chủ và mã phòng trên Host"
            textSize = 12f; setTextColor(Color.rgb(190, 198, 212)); gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(6))
        }
        root.addView(status)

        renderer = SurfaceViewRenderer(this).apply { setBackgroundColor(Color.BLACK) }
        egl = EglBase.create()
        renderer.init(egl!!.eglBaseContext, null)
        renderer.setEnableHardwareScaler(true)
        renderer.setMirror(false)
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        root.addView(renderer, LinearLayout.LayoutParams(-1, 0, 1f))
        renderer.setOnTouchListener { view, event -> handleRemoteTouch(view, event) }

        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        nav.addView(navButton("‹  QUAY LẠI") { rtc?.sendSystemAction("back") }, LinearLayout.LayoutParams(0, dp(48), 1f))
        nav.addView(navButton("⌂  HOME") { rtc?.sendSystemAction("home") }, LinearLayout.LayoutParams(0, dp(48), 1f))
        nav.addView(navButton("▢  GẦN ĐÂY") { rtc?.sendSystemAction("recents") }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(nav)
        setContentView(root)
    }

    private fun field(hintText: String) = EditText(this).apply {
        hint = hintText; setSingleLine(true)
        setTextColor(Color.WHITE); setHintTextColor(Color.LTGRAY)
        setPadding(dp(8), 0, dp(8), 0)
        setBackgroundColor(Color.rgb(34, 38, 50))
    }

    private fun navButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 10f; setOnClickListener { action() }
    }

    private fun handleRemoteTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downAt = System.currentTimeMillis()
                val point = mapToRemote(view, event.x, event.y)
                downX = point.first; downY = point.second
                lastX = downX; lastY = downY
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val point = mapToRemote(view, event.x, event.y)
                lastX = point.first; lastY = point.second
                return true
            }
            MotionEvent.ACTION_UP -> {
                val point = mapToRemote(view, event.x, event.y)
                lastX = point.first; lastY = point.second
                val duration = (System.currentTimeMillis() - downAt).coerceAtLeast(1L)
                val travel = abs(lastX - downX) + abs(lastY - downY)
                when {
                    travel > 0.012f -> rtc?.sendSwipe(downX, downY, lastX, lastY, duration)
                    duration >= 550L -> rtc?.sendTap(downX, downY, true)
                    else -> rtc?.sendTap(downX, downY, false)
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    /** Convert view coordinates to the actual 9:16 image, excluding black fit bars. */
    private fun mapToRemote(view: View, x: Float, y: Float): Pair<Float, Float> {
        if (view.width <= 0 || view.height <= 0) return Pair(0.5f, 0.5f)
        val viewAspect = view.width.toFloat() / view.height.toFloat()
        val contentWidth: Float
        val contentHeight: Float
        val left: Float
        val top: Float
        if (viewAspect > remoteAspect) {
            contentHeight = view.height.toFloat()
            contentWidth = contentHeight * remoteAspect
            left = (view.width - contentWidth) / 2f
            top = 0f
        } else {
            contentWidth = view.width.toFloat()
            contentHeight = contentWidth / remoteAspect
            left = 0f
            top = (view.height - contentHeight) / 2f
        }
        val nx = ((x - left) / contentWidth).coerceIn(0f, 1f)
        val ny = ((y - top) / contentHeight).coerceIn(0f, 1f)
        return Pair(nx, ny)
    }

    private fun connectToHost() {
        if (rtc != null) { status.text = "Đang có phiên kết nối"; return }
        val server = serverInput.text.toString().trim()
        val room = roomInput.text.toString().trim()
        if (!(server.startsWith("ws://") || server.startsWith("wss://")) || !room.matches(Regex("[0-9]{6}"))) {
            status.text = "Kiểm tra máy chủ ws(s):// và mã phòng 6 số"; return
        }
        try {
            rtc = ViewerRtc(this, server, room, renderer, egl!!) { message -> runOnUiThread { status.text = message } }
            rtc!!.connect()
        } catch (e: Exception) {
            status.text = "Không thể kết nối: ${e.message ?: "lỗi khởi tạo"}"
            disconnect()
        }
    }

    private fun disconnect() {
        rtc?.stop(); rtc = null
        status.text = "Đã ngắt kết nối"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onDestroy() {
        disconnect()
        try { renderer.release() } catch (_: Exception) {}
        try { egl?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}

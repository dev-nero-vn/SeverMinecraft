package vn.tideus.remote.viewer

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    private lateinit var credentialInput: EditText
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
    private val prefs by lazy { getSharedPreferences("controller", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF090D17.toInt()
        window.navigationBarColor = 0xFF090D17.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(0xFF090D17.toInt())
        }
        root.addView(label("TIDEUS  /  CONTROLLER", 12f, 0xFF9A8CFF.toInt(), true))
        root.addView(label("Thiết bị của bạn", 23f, 0xFFFFFFFF.toInt(), true))
        status = label("Chưa kết nối", 13f, 0xFF9BA7BC.toInt())
        root.addView(status)

        val pairing = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF141C2B.toInt()); cornerRadius = dp(16).toFloat()
                setStroke(dp(1), 0xFF27334A.toInt())
            }
        }
        pairing.addView(label("LIÊN KẾT HOST", 11f, 0xFF9A8CFF.toInt(), true))
        credentialInput = EditText(this).apply {
            hint = "Nhập ID hoặc Token của Host"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF75839A.toInt())
            setPadding(dp(10), 0, dp(10), 0)
            setBackgroundColor(0xFF202B3D.toInt())
            setText(prefs.getString("credential", ""))
        }
        pairing.addView(credentialInput, LinearLayout.LayoutParams(-1, dp(48)))
        pairing.addView(button("LƯU THIẾT BỊ VÀ KẾT NỐI", true) { saveAndConnect() })
        pairing.addView(button("XÓA THIẾT BỊ ĐÃ LƯU", false) {
            disconnect()
            prefs.edit().remove("credential").remove("device_name").apply()
            credentialInput.setText("")
            status.text = "Đã xóa thông tin ghép thiết bị"
        })
        root.addView(pairing)

        renderer = SurfaceViewRenderer(this).apply { setBackgroundColor(0xFF02050B.toInt()) }
        egl = EglBase.create()
        renderer.init(egl!!.eglBaseContext, null)
        renderer.setEnableHardwareScaler(true)
        renderer.setMirror(false)
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        root.addView(renderer, LinearLayout.LayoutParams(-1, 0, 1f))
        renderer.setOnTouchListener { view, event -> handleRemoteTouch(view, event) }

        val controls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        row1.addView(controlButton("‹", "back"), LinearLayout.LayoutParams(0, dp(44), 1f))
        row1.addView(controlButton("⌂", "home"), LinearLayout.LayoutParams(0, dp(44), 1f))
        row1.addView(controlButton("▢", "recents"), LinearLayout.LayoutParams(0, dp(44), 1f))
        row1.addView(button("⌨", false) { showKeyboardDialog() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(row1)
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        row2.addView(controlButton("VOL+", "volume_up"), LinearLayout.LayoutParams(0, dp(44), 1f))
        row2.addView(controlButton("VOL−", "volume_down"), LinearLayout.LayoutParams(0, dp(44), 1f))
        row2.addView(controlButton("MUTE", "mute"), LinearLayout.LayoutParams(0, dp(44), 1f))
        row2.addView(controlButton("NGUỒN", "power_menu"), LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(row2)
        val row3 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        row3.addView(controlButton("TẮT MÀN HÌNH", "screen_off"), LinearLayout.LayoutParams(0, dp(42), 1f))
        row3.addView(controlButton("ĐÁNH THỨC", "screen_on"), LinearLayout.LayoutParams(0, dp(42), 1f))
        controls.addView(row3)
        root.addView(controls)
        root.addView(label("Vuốt/chạm trực tiếp · Host cần bật Trợ năng", 10f, 0xFF657187.toInt()))
        setContentView(root)

        val saved = prefs.getString("credential", null)
        if (!saved.isNullOrBlank()) connectToHost(saved)
    }

    private fun saveAndConnect() {
        val credential = credentialInput.text.toString().trim()
        if (credential.length < 12) {
            status.text = "ID hoặc Token chưa hợp lệ"
            return
        }
        prefs.edit().putString("credential", credential).apply()
        connectToHost(credential)
    }

    private fun connectToHost(credential: String) {
        disconnect(false)
        try {
            rtc = ViewerRtc(this, BuildConfig.SIGNALING_URL, credential, renderer, egl!!) { message ->
                runOnUiThread { status.text = message }
            }
            rtc!!.connect()
        } catch (e: Exception) {
            status.text = "Không thể kết nối: ${e.message ?: "lỗi khởi tạo"}"
            disconnect(false)
        }
    }

    private fun handleRemoteTouch(view: View, event: MotionEvent): Boolean {
        if (rtc == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downAt = System.currentTimeMillis()
                val p = mapToRemote(view, event.x, event.y)
                downX = p.first; downY = p.second; lastX = downX; lastY = downY
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val p = mapToRemote(view, event.x, event.y)
                lastX = p.first; lastY = p.second
                return true
            }
            MotionEvent.ACTION_UP -> {
                val p = mapToRemote(view, event.x, event.y)
                lastX = p.first; lastY = p.second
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

    private fun mapToRemote(view: View, x: Float, y: Float): Pair<Float, Float> {
        if (view.width <= 0 || view.height <= 0) return Pair(0.5f, 0.5f)
        val aspect = view.width.toFloat() / view.height.toFloat()
        val contentWidth: Float
        val contentHeight: Float
        val left: Float
        val top: Float
        if (aspect > remoteAspect) {
            contentHeight = view.height.toFloat(); contentWidth = contentHeight * remoteAspect
            left = (view.width - contentWidth) / 2f; top = 0f
        } else {
            contentWidth = view.width.toFloat(); contentHeight = contentWidth / remoteAspect
            left = 0f; top = (view.height - contentHeight) / 2f
        }
        return Pair(((x-left)/contentWidth).coerceIn(0f,1f), ((y-top)/contentHeight).coerceIn(0f,1f))
    }

    private fun controlButton(label: String, action: String) = button(label, false) {
        rtc?.sendSystemAction(action)
    }

    private fun showKeyboardDialog() {
        val edit = EditText(this).apply {
            hint = "Nhập nội dung cho ô đang chọn trên Host"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        AlertDialog.Builder(this).setTitle("Bàn phím từ xa").setView(edit)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Gửi") { _, _ -> rtc?.sendText(edit.text.toString()) }
            .show()
    }

    private fun disconnect(updateStatus: Boolean = true) {
        rtc?.stop(); rtc = null
        if (updateStatus && ::status.isInitialized) status.text = "Đã ngắt Controller · Host vẫn tiếp tục chạy"
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(5))
    }

    private fun button(value: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; textSize = 11f
        setTextColor(0xFFFFFFFF.toInt())
        setPadding(dp(3), 0, dp(3), 0)
        backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (primary) 0xFF6654E8.toInt() else 0xFF26344B.toInt()
        )
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    override fun onDestroy() {
        disconnect(false)
        try { renderer.release() } catch (_: Exception) {}
        try { egl?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
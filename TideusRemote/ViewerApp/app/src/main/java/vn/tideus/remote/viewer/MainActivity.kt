package vn.tideus.remote.viewer

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
    private lateinit var dashboardStatus: TextView
    private lateinit var remoteStatus: TextView
    private lateinit var renderer: SurfaceViewRenderer
    private lateinit var placeholder: TextView
    private lateinit var dashboard: View
    private lateinit var remoteScreen: View
    private lateinit var remoteContent: LinearLayout
    private lateinit var remoteDisplay: FrameLayout
    private lateinit var fullscreenLayer: FrameLayout
    private lateinit var fullscreenVideo: FrameLayout
    private lateinit var fullscreenRail: LinearLayout
    private var isFullscreen = false
    private var rtc: ViewerRtc? = null
    private var egl: EglBase? = null
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var downAt = 0L
    private val remoteAspect = 0.5f
    private val prefs by lazy { getSharedPreferences("controller", MODE_PRIVATE) }
    private val ink = Color.rgb(242, 246, 255)
    private val muted = Color.rgb(151, 164, 188)
    private val violet = Color.rgb(132, 112, 255)
    private val panel = Color.rgb(19, 28, 44)
    private val canvas = Color.rgb(8, 13, 24)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility = 0
        egl = EglBase.create()
        renderer = SurfaceViewRenderer(this).apply { setBackgroundColor(Color.BLACK) }
        renderer.init(egl!!.eglBaseContext, null)
        renderer.setEnableHardwareScaler(true)
        renderer.setMirror(false)
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        renderer.setOnTouchListener { view, event -> handleRemoteTouch(view, event) }

        dashboard = buildDashboard()
        remoteScreen = buildRemoteScreen()
        val root = FrameLayout(this).apply {
            setBackgroundColor(canvas)
            addView(dashboard, FrameLayout.LayoutParams(-1, -1))
            addView(remoteScreen, FrameLayout.LayoutParams(-1, -1))
        }
        setContentView(root)
        showDashboard()

        val saved = prefs.getString("credential", null)
        if (!saved.isNullOrBlank()) {
            credentialInput.setText(saved)
            dashboardStatus.text = "Đã lưu thiết bị · Nhấn MỞ THIẾT BỊ để kết nối"
        }
    }

    private fun buildDashboard(): View {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(28))
            setBackgroundColor(canvas)
        }
        val brand = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val logo = TextView(this).apply {
            text = "T"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = rounded(violet, 18, 0)
        }
        brand.addView(logo, LinearLayout.LayoutParams(dp(48), dp(48)))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            addView(label("TIDEUS REMOTE", 13f, ink, true))
            addView(label("CLOUD DEVICE CONTROL", 9f, muted, true))
        }
        brand.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        brand.addView(pill("CONTROLLER", violet))
        content.addView(brand)
        content.addView(label("Điều khiển thiết bị", 27f, ink, true).apply {
            setPadding(0, dp(25), 0, dp(3))
        })
        content.addView(label("Quản lý và truy cập điện thoại Host từ xa.", 13f, muted))

        val deviceCard = card()
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val deviceIcon = TextView(this).apply {
            text = "▣"; textSize = 25f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(176, 166, 255)); background = rounded(Color.rgb(46, 43, 82), 14, 0)
        }
        top.addView(deviceIcon, LinearLayout.LayoutParams(dp(52), dp(52)))
        val deviceInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
            addView(label(prefs.getString("device_name", "Vivo 1718") ?: "Vivo 1718", 16f, ink, true))
            addView(label("Android Host · Thiết bị đã ghép", 11f, muted))
        }
        top.addView(deviceInfo, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("SAVED", Color.rgb(53, 173, 135)))
        deviceCard.addView(top)
        deviceCard.addView(divider())
        dashboardStatus = label("Chưa kết nối", 13f, muted, false)
        deviceCard.addView(dashboardStatus)
        deviceCard.addView(actionButton("MỞ THIẾT BỊ", true) {
            val credential = prefs.getString("credential", null)
            if (!credential.isNullOrBlank()) connectToHost(credential)
            else credentialInput.requestFocus()
        })
        content.addView(deviceCard)

        val pairCard = card()
        pairCard.addView(label("LIÊN KẾT THIẾT BỊ MỚI", 11f, violet, true))
        pairCard.addView(label("Nhập ID hoặc Token hiển thị trong ứng dụng Host. Chỉ cần ghép một lần.", 12f, muted))
        credentialInput = EditText(this).apply {
            hint = "ID hoặc Token của Host"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
            textSize = 14f
            setTextColor(ink)
            setHintTextColor(Color.rgb(104, 119, 143))
            setPadding(dp(14), 0, dp(14), 0)
            background = rounded(Color.rgb(11, 18, 31), 13, Color.rgb(42, 55, 77))
            setSelectAllOnFocus(false)
        }
        pairCard.addView(credentialInput, LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(12)
        })
        pairCard.addView(actionButton("LƯU VÀ KẾT NỐI", true) { saveAndConnect() })
        pairCard.addView(actionButton("XÓA THIẾT BỊ ĐÃ LƯU", false) {
            disconnect()
            prefs.edit().remove("credential").remove("device_name").apply()
            credentialInput.setText("")
            dashboardStatus.text = "Đã xóa thông tin ghép thiết bị"
        })
        content.addView(pairCard)

        val tips = card()
        tips.addView(label("TRUY CẬP MỌI LÚC", 11f, violet, true))
        tips.addView(label("Host cần đang bật, có mạng và đã cho phép chia sẻ màn hình. Khi Controller thoát, Host vẫn tiếp tục chạy nền.", 12f, muted))
        content.addView(tips)
        content.addView(label("TIDEUS REMOTE  ·  SECURE DEVICE LINK", 9f, Color.rgb(91, 107, 132), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(22), 0, 0)
        })
        scroll.addView(content)
        return scroll
    }

    private fun buildRemoteScreen(): View {
        val screen = FrameLayout(this).apply { setBackgroundColor(canvas) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(canvas)
        }
        remoteContent = root

        val toolbar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        toolbar.addView(actionButton("‹", false, 44) { showDashboard() }, LinearLayout.LayoutParams(dp(44), dp(42)))
        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), 0, 0, 0)
            addView(label("Vivo 1718", 16f, ink, true))
            remoteStatus = label("Đang kết nối Host…", 10f, muted)
            addView(remoteStatus)
        }
        toolbar.addView(titleBlock, LinearLayout.LayoutParams(0, -2, 1f))
        toolbar.addView(actionButton("↻", false, 42) {
            val saved = prefs.getString("credential", null)
            if (!saved.isNullOrBlank()) connectToHost(saved)
            else showDashboard()
        }, LinearLayout.LayoutParams(dp(42), dp(42)))
        toolbar.addView(pill("REMOTE", violet))
        root.addView(toolbar)

        val displayLabel = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(8), dp(2), dp(8))
            addView(label("MÀN HÌNH THIẾT BỊ", 10f, muted, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(pill("WEBRTC", Color.rgb(54, 163, 135)))
            addView(actionButton("⛶", false, 36) { enterFullscreen() },
                LinearLayout.LayoutParams(dp(48), dp(36)).apply { marginStart = dp(7) })
        }
        root.addView(displayLabel)

        remoteDisplay = FrameLayout(this).apply {
            background = rounded(Color.BLACK, 18, Color.rgb(40, 53, 76))
            clipToOutline = true
        }
        remoteDisplay.addView(renderer, FrameLayout.LayoutParams(-1, -1))
        placeholder = TextView(this).apply {
            text = "ĐANG CHỜ HÌNH ẢNH HOST\n\nMở Host và bật chia sẻ màn hình để bắt đầu."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(147, 161, 186))
            setLineSpacing(dp(4).toFloat(), 1f)
        }
        remoteDisplay.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        root.addView(remoteDisplay, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            bottomMargin = dp(8)
        })

        val navigation = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = rounded(panel, 18, Color.rgb(38, 51, 72))
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        navigation.addView(controlTile("‹", "BACK", "back"), LinearLayout.LayoutParams(0, dp(58), 1f))
        navigation.addView(controlTile("⌂", "HOME", "home"), LinearLayout.LayoutParams(0, dp(58), 1f))
        navigation.addView(controlTile("▢", "RECENT", "recents"), LinearLayout.LayoutParams(0, dp(58), 1f))
        navigation.addView(simpleTile("⌨", "KEYBOARD") { showKeyboardDialog() }, LinearLayout.LayoutParams(0, dp(58), 1f))
        root.addView(navigation)

        val audio = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        }
        audio.addView(slimControl("−", "Giảm âm") { rtc?.sendSystemAction("volume_down") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        audio.addView(slimControl("＋", "Tăng âm") { rtc?.sendSystemAction("volume_up") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        audio.addView(slimControl("◖", "Tắt tiếng") { rtc?.sendSystemAction("mute") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(audio)

        val power = LinearLayout(this).apply { gravity = Gravity.CENTER }
        power.addView(slimControl("⏻", "Nguồn") { rtc?.sendSystemAction("power_menu") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        power.addView(slimControl("☾", "Tắt màn hình") { rtc?.sendSystemAction("screen_off") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        power.addView(slimControl("◉", "Đánh thức") { rtc?.sendSystemAction("screen_on") }, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(power)
        root.addView(label("Các lệnh được gửi trực tiếp đến điện thoại Host", 9f, Color.rgb(105, 120, 144)).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, 0)
        })

        fullscreenLayer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }
        val fullscreenLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.BLACK)
        }
        fullscreenRail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(3), dp(10), dp(3), dp(10))
            background = rounded(Color.rgb(17, 25, 40), 14, Color.rgb(50, 64, 88))
        }
        fullscreenRail.addView(simpleTile("‹", "BACK") {
            rtc?.sendSystemAction("back")
        }, LinearLayout.LayoutParams(-1, dp(64)))
        fullscreenRail.addView(simpleTile("⌂", "HOME") {
            rtc?.sendSystemAction("home")
        }, LinearLayout.LayoutParams(-1, dp(64)))
        fullscreenRail.addView(simpleTile("▢", "RECENT") {
            rtc?.sendSystemAction("recents")
        }, LinearLayout.LayoutParams(-1, dp(64)))
        fullscreenRail.addView(View(this).apply {
            setBackgroundColor(Color.rgb(55, 68, 91))
        }, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        })
        fullscreenRail.addView(simpleTile("↙", "KHÔI PHỤC") {
            restoreRemoteLayout()
        }, LinearLayout.LayoutParams(-1, dp(68)))

        fullscreenVideo = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        fullscreenLayout.addView(fullscreenRail, LinearLayout.LayoutParams(dp(68), -1).apply {
            marginStart = dp(5)
            marginEnd = dp(7)
            topMargin = dp(12)
            bottomMargin = dp(12)
        })
        fullscreenLayout.addView(fullscreenVideo, LinearLayout.LayoutParams(0, -1, 1f))
        fullscreenLayer.addView(fullscreenLayout, FrameLayout.LayoutParams(-1, -1))
        screen.addView(root, FrameLayout.LayoutParams(-1, -1))
        screen.addView(fullscreenLayer, FrameLayout.LayoutParams(-1, -1))
        return screen
    }

    private fun saveAndConnect() {
        val credential = credentialInput.text.toString().trim()
        if (credential.length < 12) {
            dashboardStatus.text = "ID hoặc Token chưa hợp lệ"
            return
        }
        prefs.edit().putString("credential", credential).apply()
        connectToHost(credential)
    }

    private fun connectToHost(credential: String, showRemoteScreen: Boolean = true) {
        // Recreate the WebRTC session when the user explicitly retries.
        disconnect(false)
        if (showRemoteScreen) showRemote() else showDashboard()
        dashboardStatus.text = "Đang tìm Host đã ghép…"
        remoteStatus.text = "Đang kết nối tới Host…"
        try {
            rtc = ViewerRtc(this, BuildConfig.SIGNALING_URL, credential, renderer, egl!!) { message ->
                runOnUiThread {
                    dashboardStatus.text = message
                    remoteStatus.text = message
                    val connected = message.contains("CONNECTED", true) || message.contains("connected", true)
                    if (connected) placeholder.visibility = View.GONE
                    if (message.contains("offline", true) || message.contains("ngoại tuyến", true)) {
                        placeholder.visibility = View.VISIBLE
                        placeholder.text = "HOST ĐANG NGOẠI TUYẾN\n\nController sẽ tự thử lại khi Host online."
                    } else if (message.contains("error", true) || message.contains("lỗi", true)) {
                        placeholder.visibility = View.VISIBLE
                        placeholder.text = "KẾT NỐI BỊ GIÁN ĐOẠN\n\nNhấn nút ↻ để thử lại."
                    }
                }
            }
            rtc!!.connect()
        } catch (e: Throwable) {
            dashboardStatus.text = "Không thể kết nối: ${e.message ?: e.javaClass.simpleName}"
            remoteStatus.text = dashboardStatus.text
            placeholder.visibility = View.VISIBLE
            placeholder.text = "KHÔNG KHỞI TẠO ĐƯỢC PHIÊN\n\nKiểm tra mạng rồi thử lại."
            disconnect(false)
        }
    }

    private fun handleRemoteTouch(view: View, event: MotionEvent): Boolean {
        if (rtc == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downAt = System.currentTimeMillis()
                val point = mapToRemote(view, event.x, event.y)
                downX = point.first; downY = point.second; lastX = downX; lastY = downY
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
        return Pair(((x - left) / contentWidth).coerceIn(0f, 1f), ((y - top) / contentHeight).coerceIn(0f, 1f))
    }

    private fun showKeyboardDialog() {
        val input = EditText(this).apply {
            hint = "Nhập nội dung cho ô đang chọn trên Host"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
        }
        AlertDialog.Builder(this).setTitle("Bàn phím từ xa").setView(input)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Gửi") { _, _ -> rtc?.sendText(input.text.toString()) }
            .show()
    }

    private fun showDashboard() {
        if (isFullscreen) restoreRemoteLayout()
        dashboard.visibility = View.VISIBLE
        remoteScreen.visibility = View.GONE
    }

    private fun enterFullscreen() {
        if (isFullscreen) return
        remoteDisplay.removeView(renderer)
        remoteDisplay.removeView(placeholder)
        fullscreenVideo.addView(renderer, FrameLayout.LayoutParams(-1, -1))
        fullscreenVideo.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        remoteContent.visibility = View.GONE
        fullscreenLayer.visibility = View.VISIBLE
        isFullscreen = true

        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun restoreRemoteLayout() {
        if (!isFullscreen) return
        fullscreenVideo.removeView(renderer)
        fullscreenVideo.removeView(placeholder)
        remoteDisplay.addView(renderer, FrameLayout.LayoutParams(-1, -1))
        remoteDisplay.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        fullscreenLayer.visibility = View.GONE
        remoteContent.visibility = View.VISIBLE
        isFullscreen = false

        window.statusBarColor = canvas
        window.navigationBarColor = canvas
        window.decorView.systemUiVisibility = 0
    }

    private fun showRemote() {
        dashboard.visibility = View.GONE
        remoteScreen.visibility = View.VISIBLE
        if (rtc == null) {
            placeholder.visibility = View.VISIBLE
            placeholder.text = "ĐANG CHỜ HÌNH ẢNH HOST\n\nMở Host và bật chia sẻ màn hình để bắt đầu."
        }
    }

    private fun disconnect(updateStatus: Boolean = true) {
        rtc?.stop(); rtc = null
        if (updateStatus && ::dashboardStatus.isInitialized) dashboardStatus.text = "Đã ngắt Controller · Host vẫn chạy nền"
        if (::remoteStatus.isInitialized && updateStatus) remoteStatus.text = "Đã ngắt kết nối"
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = rounded(panel, 20, Color.rgb(39, 52, 74))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(0, dp(3), 0, dp(4))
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

    private fun divider() = View(this).apply {
        setBackgroundColor(Color.rgb(42, 55, 76))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(14); bottomMargin = dp(10)
        }
    }

    private fun actionButton(value: String, primary: Boolean, height: Int = 48, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER; setTextColor(Color.WHITE)
        background = if (primary)
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(117, 95, 255), Color.rgb(91, 112, 247))).apply { cornerRadius = dp(14).toFloat() }
        else rounded(Color.rgb(35, 48, 68), 14, 0)
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(height)).apply { topMargin = dp(9) }
    }

    private fun controlTile(symbol: String, name: String, action: String) = simpleTile(symbol, name) {
        rtc?.sendSystemAction(action)
    }

    private fun simpleTile(symbol: String, name: String, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        addView(TextView(this@MainActivity).apply {
            text = symbol; textSize = 21f; setTextColor(ink); gravity = Gravity.CENTER
        })
        addView(TextView(this@MainActivity).apply {
            text = name; textSize = 8f; setTextColor(muted); gravity = Gravity.CENTER
        })
        setOnClickListener { action() }
    }

    private fun slimControl(symbol: String, name: String, action: () -> Unit) = TextView(this).apply {
        text = "$symbol   $name"; textSize = 10f; gravity = Gravity.CENTER
        setTextColor(ink); background = rounded(panel, 12, Color.rgb(39, 52, 74))
        layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
            marginStart = dp(3); marginEnd = dp(3)
        }
        setOnClickListener { action() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (isFullscreen) restoreRemoteLayout() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (isFullscreen) restoreRemoteLayout()
        disconnect(false)
        try { renderer.release() } catch (_: Exception) {}
        try { egl?.release() } catch (_: Exception) {}
        super.onDestroy()
    }
}
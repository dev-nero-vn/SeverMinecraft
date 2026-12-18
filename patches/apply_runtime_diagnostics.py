from pathlib import Path
import sys

ROOT = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else Path(__file__).resolve().parents[1]


def replace_once(path: Path, old: str, new: str) -> None:
    source = path.read_text(encoding="utf-8")
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{path}: expected one match, found {count}: {old[:80]!r}")
    path.write_text(source.replace(old, new, 1), encoding="utf-8")


host_service = ROOT / "host/src/main/java/com/tideus/linkhost/HostService.kt"
replace_once(
    host_service,
    '''        startRelayLoop()
        startCaptureLoop()
        startHeartbeatLoop()
        saveStatus("Đang khởi động máy chủ relay")
''',
    '''        saveStatus("Đang kết nối tới Relay…")
        startRelayLoop()
        startCaptureLoop()
        startHeartbeatLoop()
'''
)
replace_once(
    host_service,
    '''                        relayConnected.set(true)
                        delayMs = 1_000L
                        saveStatus("Online · sẵn sàng nhận điều khiển")
''',
    '''                        relayConnected.set(true)
                        delayMs = 1_000L
                        saveStatus("RELAY_ONLINE · Đã kết nối máy chủ · sẵn sàng nhận điều khiển")
'''
)
replace_once(
    host_service,
    '''                        relayConnected.set(false); controllerConnected.set(false); relaySocket = null; latch.countDown()
''',
    '''                        relayConnected.set(false); controllerConnected.set(false); relaySocket = null
                        if (running.get()) saveStatus("RELAY_OFFLINE · Kết nối Relay đã đóng · đang thử kết nối lại")
                        latch.countDown()
'''
)
replace_once(
    host_service,
    '''                        relayConnected.set(false); controllerConnected.set(false); relaySocket = null
                        saveStatus("Relay chưa kết nối · sẽ tự thử lại")
                        latch.countDown()
''',
    '''                        relayConnected.set(false); controllerConnected.set(false); relaySocket = null
                        val detail = t.message?.take(100) ?: response?.message ?: "Không rõ nguyên nhân"
                        if (running.get()) saveStatus("RELAY_OFFLINE · Không kết nối được Relay: $detail · đang thử lại")
                        latch.countDown()
'''
)
replace_once(
    host_service,
    '''    private fun saveStatus(value: String) {
        getSharedPreferences("tideus_runtime", MODE_PRIVATE).edit().putString("status", value).apply()
    }
''',
    '''    private fun saveStatus(value: String) {
        getSharedPreferences("tideus_runtime", MODE_PRIVATE).edit()
            .putString("status", value)
            .putBoolean("relay_connected", relayConnected.get())
            .putLong("status_updated_at", System.currentTimeMillis())
            .apply()
    }
'''
)

host_activity = ROOT / "host/src/main/java/com/tideus/linkhost/MainActivity.kt"
replace_once(
    host_activity,
    '''    private lateinit var stateText: TextView
    private lateinit var startButton: Button
''',
    '''    private lateinit var stateText: TextView
    private lateinit var relayText: TextView
    private lateinit var startButton: Button
    private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val refreshStatus = object : Runnable {
        override fun run() {
            refreshRuntimeStatus()
            refreshHandler.postDelayed(this, 1000L)
        }
    }
'''
)
replace_once(
    host_activity,
    '''        statusCard.addView(stateText)
        startButton = button("Bật chia sẻ màn hình", accent)
''',
    '''        statusCard.addView(stateText)
        relayText = TextView(this).apply {
            textSize = 13f; setTextColor(muted); setPadding(0, 0, 0, dp(12))
            text = "Relay: chưa kết nối"
        }
        statusCard.addView(relayText)
        startButton = button("Bật chia sẻ màn hình", accent)
'''
)
replace_once(
    host_activity,
    '''    override fun onResume() { super.onResume(); updateState(HostService.isRunning) }

    private fun updateState(active: Boolean) {
''',
    '''    override fun onResume() {
        super.onResume()
        updateState(HostService.isRunning)
        refreshHandler.removeCallbacks(refreshStatus)
        refreshHandler.post(refreshStatus)
    }
    override fun onPause() { refreshHandler.removeCallbacks(refreshStatus); super.onPause() }

    private fun refreshRuntimeStatus() {
        if (!::relayText.isInitialized) return
        val prefs = getSharedPreferences("tideus_runtime", MODE_PRIVATE)
        val status = prefs.getString("status", "Chưa bật chia sẻ màn hình") ?: "Chưa bật chia sẻ màn hình"
        val online = prefs.getBoolean("relay_connected", false)
        relayText.text = if (online) "Relay: ONLINE · đã kết nối máy chủ" else "Relay: OFFLINE · $status"
        relayText.setTextColor(if (online) Color.rgb(107, 226, 174) else Color.rgb(255, 174, 117))
    }

    private fun updateState(active: Boolean) {
'''
)
replace_once(
    host_activity,
    '''        stateText.text = if (active) "Đang hoạt động · Sẵn sàng nhận kết nối" else "Đang ngoại tuyến · Chưa chia sẻ màn hình"
''',
    '''        stateText.text = if (active) "Chia sẻ màn hình đang bật" else "Chia sẻ màn hình đang tắt"
        refreshRuntimeStatus()
'''
)
replace_once(
    host_activity,
    '''    private fun requestScreenShare() {
''',
    '''    override fun onDestroy() { refreshHandler.removeCallbacks(refreshStatus); super.onDestroy() }

    private fun requestScreenShare() {
'''
)

controller_activity = ROOT / "controller/src/main/java/com/tideus/linkremote/MainActivity.kt"
replace_once(
    controller_activity,
    '''                        text == "HOST_OFFLINE" -> { hostOnline = false; status("Thiết bị ngoại tuyến · hãy bật Host trên máy nhận", true) }
''',
    '''                        text == "HOST_OFFLINE" -> {
                            hostOnline = false
                            status("Relay đã kết nối, nhưng chưa thấy Host đăng ký Online. Trên máy nhận, kiểm tra dòng Relay phải là ONLINE; giữ Remote mở để tự nhận khi Host kết nối lại.", true)
                        }
'''
)
replace_once(
    controller_activity,
    '''                        text == "HOST_ONLINE" -> { hostOnline = true; status("Thiết bị đang trực tuyến · đang nhận hình ảnh", false) }
''',
    '''                        text == "HOST_ONLINE" -> { hostOnline = true; status("Đã tìm thấy Host · đang chờ khung hình xem trước", false) }
'''
)

print("Applied Tideus Link runtime/relay status diagnostics successfully.")

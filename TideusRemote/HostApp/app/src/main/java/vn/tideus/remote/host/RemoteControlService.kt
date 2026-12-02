package vn.tideus.remote.host

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.graphics.Path
import android.media.AudioManager
import android.os.Bundle
import android.os.PowerManager
import android.util.DisplayMetrics
import android.view.WindowManager

class RemoteControlService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    private fun controlAllowed() = getSharedPreferences("host", MODE_PRIVATE).getBoolean("allow_control", true)

    private fun displayPoint(xn: Float, yn: Float): Pair<Float, Float> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(metrics)
        return Pair(xn.coerceIn(0f, 1f) * (metrics.widthPixels - 1).coerceAtLeast(1),
            yn.coerceIn(0f, 1f) * (metrics.heightPixels - 1).coerceAtLeast(1))
    }

    fun sendTap(xn: Float, yn: Float, longPress: Boolean = false) {
        if (!controlAllowed()) return
        val (x, y) = displayPoint(xn, yn)
        val path = Path().apply { moveTo(x, y); lineTo(x + 0.5f, y + 0.5f) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, if (longPress) 650L else 90L)).build(), null, null)
    }

    fun sendSwipe(x1n: Float, y1n: Float, x2n: Float, y2n: Float, durationMs: Long) {
        if (!controlAllowed()) return
        val (x1, y1) = displayPoint(x1n, y1n)
        val (x2, y2) = displayPoint(x2n, y2n)
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(80L, 1800L))).build(), null, null)
    }

    fun sendText(value: String) {
        if (!controlAllowed() || value.length > 4000) return
        val focused = rootInActiveWindow?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT) ?: return
        val args = Bundle().apply {
            putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        focused.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun sendSystemAction(action: String) {
        if (!controlAllowed()) return
        when (action) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            "volume_up" -> volume(AudioManager.ADJUST_RAISE)
            "volume_down" -> volume(AudioManager.ADJUST_LOWER)
            "mute" -> volume(AudioManager.ADJUST_TOGGLE_MUTE)
            "power_menu" -> performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            "screen_off" -> lockScreen()
            "screen_on" -> wakeScreen()
        }
    }

    private fun volume(direction: Int) {
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun lockScreen() {
        val dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, TideusDeviceAdminReceiver::class.java)
        if (dpm.isAdminActive(admin)) dpm.lockNow()
        else performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
    }

    private fun wakeScreen() {
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        @Suppress("DEPRECATION")
        val lock = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "TideusRemote:RemoteWake")
        lock.acquire(3500L)
    }

    companion object { @Volatile var instance: RemoteControlService? = null }
}
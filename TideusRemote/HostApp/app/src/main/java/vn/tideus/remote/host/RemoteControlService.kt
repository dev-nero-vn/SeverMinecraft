package vn.tideus.remote.host

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.DisplayMetrics
import android.view.WindowManager

class RemoteControlService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDestroy() { if (instance === this) instance = null; super.onDestroy() }

    private fun controlAllowed(): Boolean =
        getSharedPreferences("host", MODE_PRIVATE).getBoolean("allow_control", false)

    private fun displayPoint(xn: Float, yn: Float): Pair<Float, Float> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        val x = xn.coerceIn(0f, 1f) * (metrics.widthPixels - 1).coerceAtLeast(1)
        val y = yn.coerceIn(0f, 1f) * (metrics.heightPixels - 1).coerceAtLeast(1)
        return Pair(x, y)
    }

    fun sendTap(xn: Float, yn: Float, longPress: Boolean = false) {
        if (!controlAllowed()) return
        val (x, y) = displayPoint(xn, yn)
        val path = Path().apply { moveTo(x, y); lineTo(x + 0.5f, y + 0.5f) }
        val duration = if (longPress) 650L else 90L
        dispatchGesture(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration)).build(), null, null)
    }

    fun sendSwipe(x1n: Float, y1n: Float, x2n: Float, y2n: Float, durationMs: Long) {
        if (!controlAllowed()) return
        val (x1, y1) = displayPoint(x1n, y1n)
        val (x2, y2) = displayPoint(x2n, y2n)
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val stroke = GestureDescription.StrokeDescription(path, 0, durationMs.coerceIn(80L, 1800L))
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun sendSystemAction(action: String) {
        if (!controlAllowed()) return
        when (action) {
            "back" -> performGlobalAction(GLOBAL_ACTION_BACK)
            "home" -> performGlobalAction(GLOBAL_ACTION_HOME)
            "recents" -> performGlobalAction(GLOBAL_ACTION_RECENTS)
        }
    }

    companion object {
        @Volatile var instance: RemoteControlService? = null
    }
}

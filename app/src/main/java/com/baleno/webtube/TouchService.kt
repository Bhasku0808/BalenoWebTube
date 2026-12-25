package com.baleno.webtube

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import kotlin.math.hypot

class TouchService : AccessibilityService() {
    companion object { var instance: TouchService? = null }

    private val handler = Handler(Looper.getMainLooper())
    private var dx = 0f
    private var dy = 0f
    private var pending = false
    private var isDispatching = false
    private var cached: DisplayMetrics? = null

    private val callback = object : AccessibilityService.GestureResultCallback() {
        override fun onCompleted(gestureDescription: GestureDescription?) { finished() }
        override fun onCancelled(gestureDescription: GestureDescription?) { finished() }
    }

    private val flush = Runnable {
        pending = false
        val slop = ViewConfiguration.get(this).scaledTouchSlop * 2
        // small moves keep adding up, so a slow drag is not read as a tap
        if (!isDispatching && hypot(dx, dy) / scale(screen()) > slop) {
            val x = dx
            val y = dy
            dx = 0f
            dy = 0f
            swipe(-x, -y, 60)
        }
    }

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        cached = null
    }

    private fun screen(): DisplayMetrics = cached ?: DisplayMetrics().also {
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(it)
        cached = it
    }

    private fun scale(m: DisplayMetrics) = minOf(
        MirrorService.width / m.widthPixels.toFloat(), MirrorService.height / m.heightPixels.toFloat())

    private fun schedule() {
        if (pending) return
        pending = true
        handler.postDelayed(flush, 40)
    }

    private fun finished() {
        isDispatching = false
        if (dx != 0f || dy != 0f) schedule()
    }

    private fun stroke(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long) {
        if (MirrorService.instance == null || MirrorService.moving) return
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build()
        isDispatching = dispatchGesture(gesture, callback, handler)
    }

    fun tap(x: Float, y: Float) {
        dx = 0f
        dy = 0f
        val m = screen()
        val s = scale(m)
        val px = (x - (MirrorService.width - m.widthPixels * s) / 2) / s
        val py = (y - (MirrorService.height - m.heightPixels * s) / 2) / s
        if (px >= 0 && py >= 0 && px < m.widthPixels - 1 && py < m.heightPixels) stroke(px, py, px + 1, py, 20)
    }

    fun swipe(carX: Float, carY: Float, ms: Long) {
        val m = screen()
        val s = scale(m)
        val cx = m.widthPixels / 2f
        val cy = m.heightPixels / 2f
        stroke(cx, cy, (cx + carX / s).coerceIn(1f, m.widthPixels - 2f),
            (cy + carY / s).coerceIn(1f, m.heightPixels - 2f), ms)
    }

    fun scroll(x: Float, y: Float) {
        dx += x
        dy += y
        schedule()
    }
}

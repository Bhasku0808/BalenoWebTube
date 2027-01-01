package com.baleno.webtube

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import kotlin.math.hypot

class TouchService : AccessibilityService(), DisplayManager.DisplayListener {
    companion object { var instance: TouchService? = null }

    private val handler = Handler(Looper.getMainLooper())
    private val pump = Runnable { step() }
    private var cached: DisplayMetrics? = null
    private var held: GestureDescription.StrokeDescription? = null
    private var busy = false
    private var lift = false
    private var generation = 0
    private var fx = 0f
    private var fy = 0f
    private var dx = 0f
    private var dy = 0f
    private var lastMove = 0L
    private var flingMs = 20L

    override fun onServiceConnected() {
        instance = this
        getSystemService(DisplayManager::class.java).registerDisplayListener(this, handler)
    }
    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(this)
        reset()
        return super.onUnbind(intent)
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    override fun onDisplayAdded(displayId: Int) {}
    override fun onDisplayRemoved(displayId: Int) {}
    override fun onDisplayChanged(displayId: Int) {
        if (displayId != Display.DEFAULT_DISPLAY) return
        val old = cached ?: return
        cached = null
        val now = screen()
        if (now.widthPixels != old.widthPixels || now.heightPixels != old.heightPixels) reset()
    }

    private fun screen(): DisplayMetrics = cached ?: DisplayMetrics().also {
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(it)
        cached = it
    }

    private fun scale(m: DisplayMetrics) = minOf(
        MirrorService.width / m.widthPixels.toFloat(), MirrorService.height / m.heightPixels.toFloat())

    private fun blocked() = MirrorService.instance == null || MirrorService.moving

    private fun reset() {
        handler.removeCallbacks(pump)
        generation++
        held = null
        busy = false
        lift = false
        dx = 0f
        dy = 0f
        flingMs = 20L
    }

    private fun send(stroke: GestureDescription.StrokeDescription) {
        val id = ++generation
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (id == generation) { busy = false; step() }
            }
            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (id == generation) reset()
            }
        }
        busy = dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, handler)
        if (!busy) held = null
    }

    // One continuous drag: the finger stays down until the car stops scrolling
    private fun step() {
        handler.removeCallbacks(pump)
        if (busy) return
        val m = screen()
        val s = scale(m)
        val current = held
        if (blocked()) {
            dx = 0f
            dy = 0f
            if (current == null) { lift = false; return }
            lift = true
        }
        if (current == null) {
            if (hypot(dx, dy) / s <= ViewConfiguration.get(this).scaledTouchSlop) {
                if (lift) { lift = false; dx = 0f; dy = 0f }
                return
            }
            fx = m.widthPixels / 2f
            fy = m.heightPixels / 2f
        }
        val moved = dx != 0f || dy != 0f
        if (!moved && !lift && SystemClock.uptimeMillis() - lastMove < 120) {
            handler.postDelayed(pump, 20)
            return
        }
        val up = lift || !moved
        val tx = fx - dx / s
        val ty = fy - dy / s
        var x = tx.coerceIn(1f, m.widthPixels - 3f)
        val y = ty.coerceIn(1f, m.heightPixels - 2f)
        val edge = x != tx || y != ty
        dx = 0f
        dy = 0f
        if (x == fx && y == fy) x += 1f
        val path = Path().apply { moveTo(fx, fy); lineTo(x, y) }
        val ms = if (up) flingMs else 20L
        val next = current?.continueStroke(path, 0, ms, !up)
            ?: GestureDescription.StrokeDescription(path, 0, ms, !up)
        fx = x
        fy = y
        held = if (up) null else next
        lift = edge && !up
        if (up) flingMs = 20L
        send(next)
    }

    fun tap(x: Float, y: Float) {
        reset()
        if (blocked()) return
        val m = screen()
        val s = scale(m)
        val px = (x - (MirrorService.width - m.widthPixels * s) / 2) / s
        val py = (y - (MirrorService.height - m.heightPixels * s) / 2) / s
        if (px < 0 || py < 0 || px >= m.widthPixels - 1 || py >= m.heightPixels) return
        val path = Path().apply { moveTo(px, py); lineTo(px + 1, py) }
        send(GestureDescription.StrokeDescription(path, 0, 35))
    }

    fun scroll(x: Float, y: Float) {
        dx += x
        dy += y
        lastMove = SystemClock.uptimeMillis()
        step()
    }

    fun goBack() { performGlobalAction(GLOBAL_ACTION_BACK) }

    fun goHome() { performGlobalAction(GLOBAL_ACTION_HOME) }

    fun swipe(carX: Float, carY: Float, ms: Long) {
        dx -= carX
        dy -= carY
        lift = true
        flingMs = ms
        step()
    }
}


package com.baleno.webtube

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.Surface
import android.widget.TextView

// Idle screen on the car surface, only while mirroring is off
class Placeholder(private val context: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private val show = Runnable { draw() }
    private var surface: Surface? = null
    private var width = 0
    private var height = 0
    private var dpi = 0
    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null

    fun attach(newSurface: Surface?, w: Int, h: Int, d: Int) {
        hide()
        surface = newSurface
        width = w
        height = h
        dpi = d
        refresh()
    }

    fun refresh() {
        handler.removeCallbacks(show)
        if (MirrorService.instance != null || surface == null) hide()
        else if (virtualDisplay == null) handler.postDelayed(show, 500)
    }

    private fun draw() {
        val target = surface ?: return
        if (MirrorService.instance != null || !target.isValid) return
        try {
            val vd = context.getSystemService(DisplayManager::class.java)
                .createVirtualDisplay("baleno-idle", width, height, dpi, target, 0) ?: return
            virtualDisplay = vd
            presentation = Presentation(context, vd.display).also {
                it.setContentView(TextView(it.context).apply {
                    text = "BalenoWebTube\nTap Start Mirroring on Phone"
                    textSize = 22f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setBackgroundColor(Color.rgb(15, 18, 22))
                })
                it.show()
            }
        } catch (e: Exception) {
            Log.e("Baleno", "idle screen failed", e)
            hide()
        }
    }

    private fun hide() {
        presentation?.dismiss()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }
}

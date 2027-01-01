package com.baleno.webtube

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

object AutoStop {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    fun cancel() {
        pending?.let { handler.removeCallbacks(it) }
        pending = null
    }

    fun schedule(context: Context) {
        cancel()
        val app = context.applicationContext
        if (!app.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("autostop", true)) return
        val task = Runnable {
            if (MirrorService.instance != null) {
                app.stopService(Intent(app, MirrorService::class.java))
            }
        }
        pending = task
        handler.postDelayed(task, 3000)
    }
}


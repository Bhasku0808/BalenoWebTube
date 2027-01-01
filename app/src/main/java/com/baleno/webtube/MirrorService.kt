package com.baleno.webtube

import android.content.pm.ActivityInfo

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.location.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.provider.Settings
import android.util.Log
import android.view.*

class MirrorService : Service(), LocationListener {
    companion object {
        var instance: MirrorService? = null
        var surface: Surface? = null
        var width = 1280
        var height = 720
        var dpi = 160
        var moving = false
        var onState: (() -> Unit)? = null
        fun attach(s: Surface?, w: Int, h: Int, d: Int) {
            surface = s; width = w; height = h; dpi = d
            instance?.update()
        }
    }

    private var projection: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private var overlay: View? = null
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private val stale = Runnable { mark(true) }

    private val reattach = Runnable {
        val target = if (moving) null else surface?.takeIf { it.isValid }
        vd?.surface = target
        Log.d("Baleno", "attach surface=$target moving=$moving vd=${vd != null} ${width}x$height")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (instance != null) return START_NOT_STICKY
        @Suppress("DEPRECATION") val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("m", "Mirroring", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "m").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("BalenoWebTube mirroring").build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, note,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK or
            ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, note)

        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, data)!!
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, handler)
        projection = p
        vd = p.createVirtualDisplay("baleno", width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, null)
        instance = this
        moving = false

        try {
            getSystemService(LocationManager::class.java).requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
        } catch (e: SecurityException) { Log.e("Baleno", "no location", e) }

        if (Settings.canDrawOverlays(this)) {
            val lp = WindowManager.LayoutParams(1, 1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, PixelFormat.TRANSLUCENT)
            params = lp
            overlay = View(this).also { getSystemService(WindowManager::class.java).addView(it, lp) }
        }
        applyScreenPrefs()
        Log.d("Baleno", "mirroring started")
        onState?.invoke()
        return START_NOT_STICKY
    }

    fun update() {
        val s = if (moving) null else surface
        if (s != null) {
            val f = minOf(1f, 1280f / width, 720f / height)
            vd?.resize((width * f).toInt(), (height * f).toInt(), (dpi * f).toInt())
            if (Build.VERSION.SDK_INT >= 30) runCatching { s.setFrameRate(30f, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT) }
        }
        handler.removeCallbacks(reattach)
        vd?.surface = null
        if (s != null) handler.postDelayed(reattach, 400)
    }

    private fun mark(value: Boolean) { return;
        if (value == moving) return
        moving = value
        Log.d("Baleno", "moving=$value")
        update()
        onState?.invoke()
    }

    override fun onLocationChanged(location: Location) {
        if (!location.hasSpeed()) return
        handler.removeCallbacks(stale)
        handler.postDelayed(stale, 10000)
        if (location.speed > 2.5f) mark(true) else if (location.speed < 1.5f) mark(false)
    }

    fun applyScreenPrefs() {
        val v = overlay ?: return
        val lp = params ?: return
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        lp.screenBrightness = if (prefs.getBoolean("dim", false)) 0.01f else -1f
        val on = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        lp.flags = if (prefs.getBoolean("awake", true)) lp.flags or on else lp.flags and on.inv()
        lp.screenOrientation = if (prefs.getBoolean("landscape", true))
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        getSystemService(WindowManager::class.java).updateViewLayout(v, lp)
    }

    fun toggleLandscape() {
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        prefs.edit().putBoolean("landscape", !prefs.getBoolean("landscape", true)).apply()
        applyScreenPrefs()
    }

    fun toggleDim() {
        val v = overlay ?: return
        val lp = params ?: return
        getSharedPreferences("ui", MODE_PRIVATE).edit().putBoolean("dim", lp.screenBrightness != 0.01f).apply()
        lp.screenBrightness = if (lp.screenBrightness == 0.01f) -1f else 0.01f
        getSystemService(WindowManager::class.java).updateViewLayout(v, lp)
    }

    override fun onDestroy() {
        handler.removeCallbacks(stale)
        getSystemService(LocationManager::class.java).removeUpdates(this)
        overlay?.let { getSystemService(WindowManager::class.java).removeView(it) }
        handler.removeCallbacks(reattach)
        vd?.release()
        projection?.stop()
        instance = null
        moving = false
        onState?.invoke()
        super.onDestroy()
    }
}

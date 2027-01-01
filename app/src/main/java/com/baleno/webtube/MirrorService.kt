package com.baleno.webtube

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.util.Log
import android.view.Surface

class MirrorService : Service(), LocationListener {
    companion object {
        private var instance: MirrorService? = null
        val running get() = instance != null
        private var surface: Surface? = null
        private var width = 1280
        private var height = 720
        private var dpi = 160

        fun attach(s: Surface?, w: Int, h: Int, d: Int) {
            surface = s
            if (s != null) { width = w; height = h; dpi = d }
            instance?.update()
        }
    }

    private var projection: MediaProjection? = null
    private var vd: VirtualDisplay? = null
    private val changed: () -> Unit = { update() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (instance != null) return START_NOT_STICKY
        @Suppress("DEPRECATION") val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("m", "Mirroring", NotificationManager.IMPORTANCE_LOW))
        val note = Notification.Builder(this, "m").setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("CarCast parked-mode mirroring").build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, note,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        else startForeground(1, note)

        val p = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, data)!!
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopSelf() }
        }, Handler(Looper.getMainLooper()))
        projection = p
        vd = p.createVirtualDisplay("carcast", width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, null, null, null)
        instance = this
        ParkingGuard.observe(changed)
        try {
            getSystemService(LocationManager::class.java).requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
        } catch (e: SecurityException) { Log.e("CarCast", "no location", e) }
        update()
        return START_NOT_STICKY
    }

    private fun update() {
        val target = surface?.takeIf { ParkingGuard.parked && it.isValid }
        if (target != null) vd?.resize(width, height, dpi)
        vd?.surface = target
    }

    override fun onLocationChanged(location: Location) {
        if (location.hasSpeed()) ParkingGuard.onGpsSpeed(location.speed)
    }
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Needed below API 30")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onDestroy() {
        ParkingGuard.remove(changed)
        getSystemService(LocationManager::class.java).removeUpdates(this)
        vd?.release()
        projection?.stop()
        instance = null
        super.onDestroy()
    }
}

package com.baleno.webtube

import androidx.car.app.model.CarIcon
import androidx.core.graphics.drawable.IconCompat

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.car.app.*
import androidx.car.app.model.*
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class BalenoCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen {
            if (MirrorService.instance == null && Settings.canDrawOverlays(carContext)) {
                carContext.applicationContext.startActivity(Intent(carContext, SetupActivity::class.java)
                    .putExtra("auto", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
            return CarScreen(carContext)
        }
    }
}

private class CarScreen(c: CarContext) : Screen(c), SurfaceCallback {
    private val placeholder = Placeholder(c)

    init {
        c.getCarService(AppManager::class.java).setSurfaceCallback(this)
        AutoStop.cancel(); MirrorService.onState = { invalidate(); placeholder.refresh() }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                MirrorService.onState = null
                placeholder.attach(null, 0, 0, 0)
                AutoStop.schedule(carContext)
                MirrorService.surface = null
                stopMirror()
            }
        })
    }

    private fun stopMirror() { carContext.stopService(Intent(carContext, MirrorService::class.java)) }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        Log.d("Baleno", "surface ${surfaceContainer.width}x${surfaceContainer.height}")
        MirrorService.attach(surfaceContainer.surface, surfaceContainer.width, surfaceContainer.height, surfaceContainer.dpi)
        placeholder.attach(surfaceContainer.surface, surfaceContainer.width, surfaceContainer.height, surfaceContainer.dpi)
    }
    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        MirrorService.surface = null
        MirrorService.instance?.update()
        placeholder.attach(null, 0, 0, 0)
    }
    override fun onClick(x: Float, y: Float) { TouchService.instance?.tap(x, y) }
    override fun onScroll(distanceX: Float, distanceY: Float) { TouchService.instance?.scroll(distanceX, distanceY) }
    override fun onFling(velocityX: Float, velocityY: Float) {
        TouchService.instance?.swipe(velocityX * 0.1f, velocityY * 0.1f, 80)
    }

    private fun action(icon: Int, run: () -> Unit) = Action.Builder()
        .setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, icon)).build())
        .setOnClickListener { run() }
        .build()

    private fun global(id: Int) { TouchService.instance?.performGlobalAction(id) }

    override fun onGetTemplate(): Template {
        if (MirrorService.instance != null && MirrorService.moving) {
            return MessageTemplate.Builder("Video is hidden until the car is parked (waiting for GPS).")
                .setTitle("BalenoWebTube").build()
        }
        val bar = ActionStrip.Builder()
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_back)).build()).setOnClickListener { TouchService.instance?.goBack() }.build())
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_home)).build()).setOnClickListener { TouchService.instance?.goHome() }.build())
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_rotate)).build()).setOnClickListener { MirrorService.instance?.toggleLandscape() }.build())
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_dim)).build()).setOnClickListener { MirrorService.instance?.toggleDim() }.build())
            .build())
            .addAction(Action.Builder().setTitle("Home").setOnClickListener { TouchService.instance?.goHome() }.build())
            .addAction(Action.Builder().setTitle("Rotate").setOnClickListener { MirrorService.instance?.toggleLandscape() }.build())
            .addAction(Action.Builder().setTitle("Dim").setOnClickListener { MirrorService.instance?.toggleDim() }.build())
            .build()
        val map = ActionStrip.Builder()
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_back)).build()).setOnClickListener { TouchService.instance?.goBack() }.build())
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_home)).build()).setOnClickListener { TouchService.instance?.goHome() }.build())
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_rotate)).build()).setOnClickListener { MirrorService.instance?.toggleLandscape() }.build())
            .addAction(Action.Builder().setIcon(CarIcon.Builder(IconCompat.createWithResource(carContext, R.drawable.ic_car_dim)).build()).setOnClickListener { MirrorService.instance?.toggleDim() }.build())
            .build())
            .addAction(Action.Builder().setTitle("Home").setOnClickListener { TouchService.instance?.goHome() }.build())
            .addAction(Action.Builder().setTitle("Rotate").setOnClickListener { MirrorService.instance?.toggleLandscape() }.build())
            .addAction(Action.Builder().setTitle("Dim").setOnClickListener { MirrorService.instance?.toggleDim() }.build())
            .build()
        return NavigationTemplate.Builder().setActionStrip(bar).setMapActionStrip(map).build()
    }
}

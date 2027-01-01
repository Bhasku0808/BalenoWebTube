package com.baleno.webtube

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.*
import androidx.car.app.model.*
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

class CarCastService : CarAppService() {
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        else HostValidator.Builder(applicationContext)
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen {
            ParkingGuard.connect(carContext)
            lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onDestroy(owner: LifecycleOwner) {
                    ParkingGuard.disconnect()
                    applicationContext.stopService(Intent(applicationContext, MirrorService::class.java))
                }
            })
            return CastScreen(carContext)
        }
    }
}

private class CastScreen(car: CarContext) : Screen(car), SurfaceCallback {
    private val redraw: () -> Unit = { invalidate() }

    init {
        car.getCarService(AppManager::class.java).setSurfaceCallback(this)
        ParkingGuard.observe(redraw)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                ParkingGuard.remove(redraw)
                MirrorService.attach(null, 0, 0, 0)
            }
        })
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        MirrorService.attach(surfaceContainer.surface, surfaceContainer.width, surfaceContainer.height, surfaceContainer.dpi)
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        MirrorService.attach(null, 0, 0, 0)
    }

    override fun onGetTemplate(): Template {
        if (ParkingGuard.parked) {
            val icon = IconCompat.createWithResource(carContext, android.R.drawable.ic_menu_close_clear_cancel)
            val stop = Action.Builder().setIcon(CarIcon.Builder(icon).build())
                .setOnClickListener { carContext.stopService(Intent(carContext, MirrorService::class.java)) }
                .build()
            return NavigationTemplate.Builder()
                .setActionStrip(ActionStrip.Builder().addAction(stop).build()).build()
        }
        // same title and message in every locked state, so the host treats it as a refresh
        val locked = MessageTemplate.Builder("Parked Mode Only — Video paused while driving").setTitle("CarCast")
        if (ParkingGuard.state == ParkingGuard.State.STOPPED) {
            locked.addAction(Action.Builder().setTitle("I'm parked")
                .setOnClickListener { ParkingGuard.confirmParked() }.build())
        }
        return locked.build()
    }
}

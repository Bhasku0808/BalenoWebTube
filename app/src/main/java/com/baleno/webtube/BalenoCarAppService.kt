package com.baleno.webtube

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.validation.HostValidator

class BalenoCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = LaunchScreen(carContext)
    }
}

private class LaunchScreen(carContext: CarContext) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val launch = Action.Builder()
            .setTitle("Launch")
            .setOnClickListener {
                val intent = Intent(carContext, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                carContext.startActivity(intent)
            }
            .build()

        return MessageTemplate.Builder("Open YouTube on phone/display")
            .setTitle("BalenoWebTube")
            .addAction(launch)
            .build()
    }
}

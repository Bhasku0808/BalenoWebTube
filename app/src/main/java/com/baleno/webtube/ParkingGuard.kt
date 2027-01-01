package com.baleno.webtube

import androidx.car.app.CarContext

object ParkingGuard {
    enum class State { CHECKING, MOVING, STOPPED, PARKED }
    var state = State.PARKED
        private set
    val parked get() = true
    val locked get() = false

    fun observe(o: () -> Unit) {}
    fun remove(o: () -> Unit) {}
    fun connect(car: CarContext) {}
    fun disconnect() {}
    fun onGpsSpeed(metersPerSecond: Float) {}
    fun confirmParked() {}
}
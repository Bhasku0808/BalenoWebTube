package com.baleno.webtube

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

private const val GEARHEAD = "com.google.android.projection.gearhead"
private const val CAR_SPEED = "com.google.android.gms.permission.CAR_SPEED"

class AutoSetupActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout
    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, MirrorService::class.java).putExtra("data", data))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        setContentView(ScrollView(this).apply { addView(box) })
    }

    override fun onResume() {
        super.onResume()
        LicenseManager.check(this) { render(it) }
    }

    private fun line(value: String) {
        box.addView(TextView(this).apply { text = value; textSize = 16f; setPadding(0, 8, 0, 8) })
    }

    private fun button(value: String, action: () -> Unit) {
        box.addView(Button(this).apply { text = value; setOnClickListener { action() } })
    }

    private fun status(name: String, ok: Boolean) = line("${if (ok) "[PASS]" else "[FAIL]"} $name")

    private fun granted(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun ask() = requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION, "android.permission.POST_NOTIFICATIONS", CAR_SPEED), 1)

    private fun open(intent: Intent) { runCatching { startActivity(intent) } }

    private fun render(active: Boolean) {
        box.removeAllViews()
        line("CarCast: Parked-Mode Car Dashboard")
        if (!active) {
            line("Choose a plan")
            LicenseManager.PLANS.forEach { (id, name) ->
                button(name) { open(Intent(Intent.ACTION_VIEW, Uri.parse(LicenseManager.payUrl(this, id)))) }
            }
            return
        }
        status("Android Auto installed", runCatching { packageManager.getPackageInfo(GEARHEAD, 0) }.isSuccess)
        status("CarAppService registered", packageManager.queryIntentServices(
            Intent("androidx.car.app.CarAppService").setPackage(packageName), 0).isNotEmpty())
        status("Notifications", getSystemService(NotificationManager::class.java).areNotificationsEnabled())
        status("Precise location", granted(Manifest.permission.ACCESS_FINE_LOCATION))
        status("Car speed", granted(CAR_SPEED))
        button("Grant permissions") { ask() }
        button("Start parked-mode mirroring") {
            if (granted(Manifest.permission.ACCESS_FINE_LOCATION)) capture.launch(
                getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
            else ask()
        }
        button("Stop mirroring") { stopService(Intent(this, MirrorService::class.java)) }
        button("Open player") { startActivity(Intent(this, MainActivity::class.java)) }
        button("Android Auto app info") {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$GEARHEAD")))
        }
    }
}

package com.baleno.webtube

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class SetupActivity : AppCompatActivity() {
    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, MirrorService::class.java).putExtra("data", data))
        }
        if (intent.getBooleanExtra("auto", false)) finish()
    }

    private fun hasLocation() =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun start() {
        if (!hasLocation()) { Toast.makeText(this, "Grant location first", Toast.LENGTH_LONG).show(); return }
        if (MirrorService.instance != null) return
        val m = getSystemService(MediaProjectionManager::class.java)
        capture.launch(
            if (Build.VERSION.SDK_INT >= 34) m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else m.createScreenCaptureIntent())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra("auto", false) && hasLocation()) {
            if (savedInstanceState == null) start()
            return
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        fun button(label: String, run: () -> Unit) {
            box.addView(Button(this).apply { text = label; setOnClickListener { run() } })
        }
        button("1. Location and notifications") {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION, "android.permission.POST_NOTIFICATIONS"), 1)
        }
        button("2. Display over other apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        button("3. Accessibility (car touch)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("Start mirroring") { start() }
        button("Stop mirroring") { stopService(Intent(this, MirrorService::class.java)) }
        button("YouTube") { startActivity(Intent(this, MainActivity::class.java)) }
        button("Check for Update") { UpdateManager.check(this, true) }
        setContentView(box)
        if (savedInstanceState == null) UpdateManager.check(this, false)
    }
}

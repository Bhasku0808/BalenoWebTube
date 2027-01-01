package com.baleno.webtube

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

private const val GEARHEAD = "com.google.android.projection.gearhead"
private const val CAR_SPEED = "com.google.android.gms.permission.CAR_SPEED"
private val BG = Color.parseColor("#090D16")
private val CARD = Color.parseColor("#131B2E")
private val BORDER = Color.parseColor("#1F2B47")
private val BLUE = Color.parseColor("#2563EB")
private val SKY = Color.parseColor("#38BDF8")
private val GREEN = Color.parseColor("#10B981")
private val AMBER = Color.parseColor("#F59E0B")
private val RED = Color.parseColor("#EF4444")
private val WHITE = Color.parseColor("#F8FAFC")
private val SLATE = Color.parseColor("#94A3B8")

class AutoSetupActivity : AppCompatActivity() {
    private var active: Boolean? = null
    private var shown = ""
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() { render(); handler.postDelayed(this, 1000) }
    }
    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, MirrorService::class.java).putExtra("data", data))
        }
    }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.isNotEmpty() && result.values.none { it } &&
            result.keys.none { shouldShowRequestPermissionRationale(it) }) open(appInfo(packageName))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
    }

    override fun onResume() {
        super.onResume()
        LicenseManager.check(this) {
            active = it
            handler.removeCallbacks(refresh)
            handler.post(refresh)
        }
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(fill: Int, stroke: Int = BORDER) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(20).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun label(value: String, size: Float, tint: Int = WHITE, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(tint)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun card(fill: Drawable, action: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), fill, null)
        setOnClickListener { action() }
    }

    private fun tile(icon: Int, title: String, subtitle: String, action: () -> Unit) =
        card(shape(CARD), action).apply {
            addView(ImageView(context).apply { setImageResource(icon) }, LinearLayout.LayoutParams(dp(40), dp(40)))
            addView(label(title, 17f, bold = true).apply { setPadding(0, dp(10), 0, 0) })
            addView(label(subtitle, 13f, SLATE))
        }

    private fun chip(name: String, ok: Boolean) =
        label("${if (ok) "\u2713" else "\u25CF"}  $name", 13f, if (ok) GREEN else RED).apply {
            background = shape(CARD)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        views.forEach {
            addView(it, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
                .apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
        }
    }

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun ask() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION, CAR_SPEED)
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = wanted.filter { !granted(it) }
        if (missing.isEmpty()) Toast.makeText(this, "All permissions granted", Toast.LENGTH_SHORT).show()
        else permissions.launch(missing.toTypedArray())
    }

    private fun appInfo(name: String) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$name"))

    private fun open(intent: Intent) { runCatching { startActivity(intent) } }

    private fun carSettings() {
        runCatching { startActivity(Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(GEARHEAD)) }
            .onFailure { open(appInfo(GEARHEAD)) }
    }

    private fun player(browse: Boolean) {
        startActivity(Intent(this, MainActivity::class.java).putExtra("browse", browse))
    }

    private fun toggleMirroring() {
        if (MirrorService.running) stopService(Intent(this, MirrorService::class.java))
        else if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) ask()
        else capture.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
    }

    private fun render() {
        val running = MirrorService.running
        val auto = runCatching { packageManager.getPackageInfo(GEARHEAD, 0) }.isSuccess
        val service = packageManager.queryIntentServices(
            Intent("androidx.car.app.CarAppService").setPackage(packageName), 0).isNotEmpty()
        val notices = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        val location = granted(Manifest.permission.ACCESS_FINE_LOCATION)
        val speed = granted(CAR_SPEED)
        val state = listOf(active, running, auto, service, notices, location, speed).joinToString()
        if (state == shown) return
        shown = state

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(24), dp(14), dp(24))
        }
        fun add(view: View) {
            column.addView(view, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
        }
        val ready = auto && service && notices && location
        val tint = if (ready) GREEN else AMBER
        add(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_carcast_logo)
                background = shape(BLUE)
            }, LinearLayout.LayoutParams(dp(56), dp(56)))
            addView(label("CarCast", 28f, bold = true).apply { setPadding(dp(12), 0, 0, 0) },
                LinearLayout.LayoutParams(0, -2, 1f))
            addView(label(if (ready) "READY" else "SETUP NEEDED", 12f, tint, true).apply {
                background = shape((tint and 0x00FFFFFF) or 0x28000000, tint)
                setShadowLayer(dp(8).toFloat(), 0f, 0f, tint)
                setPadding(dp(14), dp(8), dp(14), dp(8))
            })
        })

        if (active == false) {
            add(label("Choose a plan", 18f, bold = true))
            LicenseManager.PLANS.forEach { (id, name) ->
                add(card(shape(CARD), { open(Intent(Intent.ACTION_VIEW, Uri.parse(LicenseManager.payUrl(this, id)))) })
                    .apply { addView(label(name, 17f)) })
            }
        } else {
            val colors = if (running) intArrayOf(GREEN, Color.parseColor("#047857")) else intArrayOf(BLUE, SKY)
            val gradient = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
            gradient.cornerRadius = dp(24).toFloat()
            add(card(gradient, ::toggleMirroring).apply {
                minimumHeight = dp(140)
                gravity = Gravity.CENTER_VERTICAL
                addView(label(if (running) "Stop Mirroring" else "Start Car Mirroring", 24f, bold = true))
                addView(label(if (running) "On. The car shows it only when parked."
                    else "Your phone on the car display while parked", 14f))
            })
            column.addView(row(tile(R.drawable.ic_play, "YouTube", "Parked viewing") { player(false) },
                tile(R.drawable.ic_web, "Web Browser", "Bookmarks and URL") { player(true) }))
            column.addView(row(tile(R.drawable.ic_car, "Car Settings", "Android Auto") { carSettings() },
                tile(R.drawable.ic_shield, "Permissions", "1-tap grant") { ask() }))
            column.addView(row(chip("Android Auto", auto), chip("Car Service", service)))
            column.addView(row(chip("Notifications", notices), chip("Location", location)))
            column.addView(row(chip("Car speed", speed)))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(column) })
    }
}

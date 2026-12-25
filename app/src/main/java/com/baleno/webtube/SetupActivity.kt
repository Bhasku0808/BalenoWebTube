package com.baleno.webtube

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.location.LocationManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

private val BG = Color.rgb(15, 18, 22)
private val CARD = Color.rgb(26, 31, 38)
private val TILE = Color.rgb(34, 41, 51)
private val BLUE = Color.rgb(45, 108, 223)
private val GREEN = Color.rgb(46, 125, 50)
private val RED = Color.rgb(198, 40, 40)
private val AMBER = Color.rgb(178, 106, 0)
private val GREY = Color.rgb(154, 164, 178)
private const val RESTRICTED = "Turn on BalenoWebTube in Accessibility. After an update, switch it off and on if this stays red. Greyed out? App Info > \u22EE (3 dots) > Allow restricted settings."

class SetupActivity : AppCompatActivity() {
    private class Step(val key: String, val title: String, val why: String, val done: () -> Boolean, val fix: () -> Unit)

    private var headless = false
    private var dialog: AlertDialog? = null
    private val prompted = mutableSetOf<String>()
    private val badges = mutableMapOf<String, TextView>()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var mirrorButton: Button
    private lateinit var help: LinearLayout
    private lateinit var dimSwitch: SwitchCompat
    private lateinit var landscapeSwitch: SwitchCompat

    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 1000) }
    }

    private val capture = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, MirrorService::class.java).putExtra("data", data))
        }
        if (headless) finish()
    }

    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.isNotEmpty() && result.values.none { it } &&
            result.keys.none { shouldShowRequestPermissionRationale(it) }) openAppInfo()
    }

    private val steps by lazy {
        listOf(
            Step("n", "Notifications", "Shows a notice while mirroring runs.",
                { getSystemService(NotificationManager::class.java).areNotificationsEnabled() }) { fixNotifications() },
            Step("o", "Display over apps", "Needed for auto-start, landscape, keep-awake and dimming.",
                { Settings.canDrawOverlays(this) }) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            },
            Step("a", "Accessibility (Car Touch)", RESTRICTED,
                { TouchService.instance != null }) { openAccessibility() },
            Step("l", "Location and GPS", "Location permission for car services.",
                { hasLocation() && gpsOn() }) { fixLocation() }
        )
    }

    private fun hasLocation(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun gpsOn(): Boolean =
        getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)

    private fun openAccessibility() { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

    private fun openAppInfo() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
    }

    private fun fixNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ask.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    private fun fixLocation() {
        if (hasLocation()) startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun launchPkg(pkg: String, label: String, fallback: (() -> Unit)? = null) {
        val intent = packageManager.getLaunchIntentForPackage(pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else if (fallback != null) {
            fallback()
        } else {
            Toast.makeText(this, "$label not installed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun start() {
        if (MirrorService.instance != null) { if (headless) finish(); return }
        if (!hasLocation()) { fixLocation(); return }
        val manager = getSystemService(MediaProjectionManager::class.java)
        capture.launch(
            if (Build.VERSION.SDK_INT >= 34)
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else manager.createScreenCaptureIntent())
    }

    private fun toggleMirroring() {
        if (MirrorService.instance != null) stopService(Intent(this, MirrorService::class.java)) else start()
    }

    private fun guide() {
        if (isFinishing || dialog?.isShowing == true) return
        val step = steps.firstOrNull { it.key !in prompted && !it.done() } ?: return
        prompted.add(step.key)
        dialog = AlertDialog.Builder(this)
            .setTitle("Setup ${steps.indexOf(step) + 1} of ${steps.size}: ${step.title}")
            .setMessage(step.why)
            .setPositiveButton("Continue") { _, _ -> step.fix() }
            .setNegativeButton("Later") { _, _ -> handler.post { guide() } }
            .show()
    }

    private fun refresh() {
        for (step in steps) {
            val ok = step.done()
            badge(step.key, if (ok) "Ready" else "Action needed", if (ok) GREEN else RED)
        }
        val running = MirrorService.instance != null
        when {
            !running -> badge("m", "Off", RED)
            MirrorService.moving -> badge("m", "Hidden until parked", AMBER)
            else -> badge("m", "Mirroring", GREEN)
        }
        mirrorButton.text = if (running) "\u25A0 Stop Mirror" else "\u25B6 Start Mirror"
        help.visibility = if (TouchService.instance == null) View.VISIBLE else View.GONE
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        dimSwitch.isChecked = prefs.getBoolean("dim", false)
        landscapeSwitch.isChecked = prefs.getBoolean("landscape", true)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun shape(fill: Int) = GradientDrawable().apply { setColor(fill); cornerRadius = dp(14).toFloat() }

    private fun label(value: String, size: Float, tint: Int = Color.WHITE) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(tint)
    }

    private fun card(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(CARD)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        views.forEach { addView(it) }
    }

    private fun button(value: String, fill: Int = BLUE, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        textSize = 15f
        setTextColor(Color.WHITE)
        stateListAnimator = null
        background = RippleDrawable(ColorStateList.valueOf(Color.argb(80, 255, 255, 255)), shape(fill), null)
        layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
        setOnClickListener { action() }
    }

    private fun row(key: String, title: String, tap: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(48)
        addView(label(title, 16f), LinearLayout.LayoutParams(0, -2, 1f))
        val chip = label("", 12f).apply { setPadding(dp(10), dp(4), dp(10), dp(4)) }
        badges[key] = chip
        addView(chip)
        setOnClickListener { tap() }
    }

    private fun toggle(title: String, key: String, fallback: Boolean) = SwitchCompat(this).apply {
        text = title
        textSize = 15f
        setTextColor(Color.WHITE)
        minimumHeight = dp(48)
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        isChecked = prefs.getBoolean(key, fallback)
        setOnCheckedChangeListener { _, on ->
            prefs.edit().putBoolean(key, on).apply()
            MirrorService.instance?.applyScreenPrefs()
        }
    }

    private fun badge(key: String, value: String, fill: Int) {
        badges[key]?.apply { text = value; background = shape(fill) }
    }

    private fun gridRow(a: Pair<String, () -> Unit>, b: Pair<String, () -> Unit>) = LinearLayout(this).apply {
        addView(button(a.first, TILE, a.second))
        addView(button(b.first, TILE, b.second))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        headless = intent.getBooleanExtra("auto", false) && hasLocation()
        if (headless) {
            if (savedInstanceState == null) start()
            return
        }
        window.statusBarColor = BG
        mirrorButton = button("", BLUE, ::toggleMirroring)
        dimSwitch = toggle("Auto-dim while mirroring", "dim", false)
        landscapeSwitch = toggle("Force Landscape while mirroring", "landscape", true)
        help = card(label(RESTRICTED, 13f, GREY), LinearLayout(this).apply {
            addView(button("Accessibility") { openAccessibility() })
            addView(button("App Info") { openAppInfo() })
        })
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            addView(label("BalenoWebTube", 28f))
            addView(label("Baleno UK07HD8890 \u2022 Car Dashboard", 13f, GREY).apply { setPadding(0, 0, 0, dp(16)) })
            addView(card(row("m", "Mirroring Status", ::toggleMirroring), LinearLayout(this@SetupActivity).apply {
                addView(mirrorButton)
                addView(button("\u21BB Update", TILE) { UpdateManager.check(this@SetupActivity, true) })
            }))
            addView(help)
            addView(card(
                label("Quick Launch", 13f, GREY).apply { setPadding(0, 0, 0, dp(6)) },
                gridRow(
                    "\u25B6 YouTube" to { launchPkg("com.google.android.youtube", "YouTube") { startActivity(Intent(this@SetupActivity, MainActivity::class.java)) } },
                    "\u25B6 JioHotstar" to { launchPkg("in.startv.hotstar", "JioHotstar") }
                ),
                gridRow(
                    "\u266B Spotify" to { launchPkg("com.spotify.music", "Spotify") },
                    "\uD83C\uDF10 Chrome" to { launchPkg("com.android.chrome", "Chrome") }
                ),
                gridRow(
                    "\uD83D\uDDFA Maps" to { launchPkg("com.google.android.apps.maps", "Google Maps") },
                    "\u2302 Phone Home" to { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                )
            ))
            addView(card(label("Setup", 13f, GREY), *steps.map { row(it.key, it.title, it.fix) }.toTypedArray()))
            addView(card(
                label("Car Preferences", 13f, GREY),
                landscapeSwitch,
                toggle("Keep Phone Screen Awake", "awake", true),
                dimSwitch,
                toggle("Auto-stop on car disconnect", "autostop", true)
            ))
            addView(label("Version ${BuildConfig.VERSION_NAME}", 12f, GREY).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, 0)
            })
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(BG); addView(column) })
        if (savedInstanceState == null) UpdateManager.check(this, false)
    }

    override fun onResume() {
        super.onResume()
        if (headless) return
        handler.post(tick)
        handler.postDelayed({ guide() }, 500)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        dialog?.dismiss()
        super.onDestroy()
    }
}

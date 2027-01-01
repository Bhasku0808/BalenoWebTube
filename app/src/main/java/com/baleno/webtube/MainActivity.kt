package com.baleno.webtube

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.webkit.*
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat

private const val CLEAN = """(()=>{if(window.cc)return;window.cc=1;let ad=false;
const s=document.createElement('style');
s.textContent='ytm-promoted-sparkles-web-renderer,ytm-companion-ad-renderer,ytm-mealbar-promo-renderer,ytm-app-promo,ad-slot-renderer{display:none!important}';
document.head.appendChild(s);
setInterval(()=>{const v=document.querySelector('video');const now=!!document.querySelector('.ad-showing');
document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button')?.click();
if(v&&ad&&!now){v.muted=false;v.playbackRate=1}ad=now},500)})()"""

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var cover: TextView
    private lateinit var session: MediaSession
    private var full: View? = null
    private var fullDone: WebChromeClient.CustomViewCallback? = null
    private val handler = Handler(Looper.getMainLooper())
    private val guard = object : Runnable {
        override fun run() { applyLock(); handler.postDelayed(this, 500) }
    }

    private lateinit var panel: LinearLayout
    private lateinit var pill: LinearLayout
    private var browse = false
    private var wide = false
    private val hidePill = Runnable { pill.visibility = View.GONE }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun chip(value: String, action: () -> Unit) = TextView(this).apply {
        text = value
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#F8FAFC"))
        setPadding(dp(16), dp(12), dp(16), dp(12))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#CC131B2E"))
            cornerRadius = dp(24).toFloat()
            setStroke(dp(1), Color.parseColor("#1F2B47"))
        }
        setOnClickListener { action() }
    }

    private fun showPill() {
        pill.visibility = View.VISIBLE
        handler.removeCallbacks(hidePill)
        handler.postDelayed(hidePill, 4000)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) showPill()
        return super.dispatchTouchEvent(ev)
    }

    private fun immersive() {
        WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    private fun go(input: String) {
        val value = input.trim()
        if (value.isEmpty()) return
        val url = when {
            value.startsWith("https://") || value.startsWith("http://") -> value
            '.' in value && ' ' !in value -> "https://$value"
            else -> "https://www.google.com/search?q=" + Uri.encode(value)
        }
        panel.visibility = View.GONE
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(root.windowToken, 0)
        web.loadUrl(url)
    }

    private fun goBack() {
        when {
            full != null -> exitFull()
            panel.visibility == View.VISIBLE -> if (web.url == null) finish() else panel.visibility = View.GONE
            web.canGoBack() -> web.goBack()
            browse -> panel.visibility = View.VISIBLE
            else -> finish()
        }
    }

    private fun toggleWide() {
        wide = !wide
        requestedOrientation = if (wide) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    private fun buildPanel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(24), dp(32), dp(24), dp(24))
        setBackgroundColor(Color.parseColor("#090D16"))
        isClickable = true
        addView(EditText(context).apply {
            hint = "Enter a web address"
            setSingleLine()
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setOnEditorActionListener { view, id, _ ->
                if (id == EditorInfo.IME_ACTION_GO) go(view.text.toString())
                id == EditorInfo.IME_ACTION_GO
            }
        })
        addView(chip("Netflix") { go("https://www.netflix.com") })
        addView(chip("JioHotstar") { go("https://www.hotstar.com") })
        addView(chip("Prime Video") { go("https://www.primevideo.com") })
        addView(chip("YouTube") { go("https://m.youtube.com") })
    }

    private fun buildPill() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(chip("\u2190 Back") { goBack() })
        addView(chip("\u2302 Home") { finish() })
        addView(chip("\u21BB Reload") { web.reload() })
        addView(chip("Full") { toggleWide() })
        if (browse) addView(chip("URL") { panel.visibility = View.VISIBLE })
    }

    private fun js(code: String) { web.evaluateJavascript(code, null) }

    private fun applyLock() {
        val locked = ParkingGuard.locked
        cover.visibility = if (locked) View.VISIBLE else View.GONE
        if (locked) js("document.querySelectorAll('video').forEach(v=>v.pause())")
    }

    private fun media(code: String) {
        if (!ParkingGuard.locked) js("(v=>{if(v){$code}})(document.querySelector('video'))")
    }

    private fun exitFull() {
        full?.let { root.removeView(it) }
        full = null
        val done = fullDone
        fullDone = null
        done?.onCustomViewHidden()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            userAgentString = userAgentString.replace("; wv", "")
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        cover = TextView(this).apply {
            text = "Parked Mode Only — Video paused while driving"
            gravity = Gravity.CENTER
            textSize = 22f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(10, 27, 61))
            isClickable = true
        }
        browse = intent.getBooleanExtra("browse", false)
        panel = buildPanel()
        panel.visibility = if (browse) View.VISIBLE else View.GONE
        pill = buildPill()
        cover.elevation = dp(100).toFloat() // nothing may draw above the parking lock
        root = FrameLayout(this).apply {
            addView(web)
            addView(panel)
            addView(pill, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL))
            addView(cover)
        }
        setContentView(root)
        immersive()
        showPill()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme !in listOf("http", "https")
            override fun onPageFinished(view: WebView, url: String) {
                if (Uri.parse(url).host?.endsWith("youtube.com") == true) js(CLEAN)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                full = view
                fullDone = callback
                view.setBackgroundColor(Color.BLACK)
                root.addView(view, root.indexOfChild(panel)) // stays under controls and lock cover
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            override fun onHideCustomView() { exitFull() }
            override fun onPermissionRequest(request: PermissionRequest) {
                val drm = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID
                if (drm in request.resources) request.grant(arrayOf(drm)) else request.deny()
            }
        }

        session = MediaSession(this, "carcast")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { media("v.paused?v.play():v.pause()") }
            override fun onPause() { media("v.paused?v.play():v.pause()") }
            override fun onSkipToNext() { media("v.currentTime+=10") }
            override fun onSkipToPrevious() { media("v.currentTime-=10") }
        })
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
        session.isActive = true

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goBack()
            }
        })
        if (!browse) web.loadUrl("https://m.youtube.com")
        handler.post(guard)
    }

    override fun onDestroy() {
        handler.removeCallbacks(guard)
        session.release()
        web.destroy()
        super.onDestroy()
    }
}

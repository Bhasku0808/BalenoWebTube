package com.baleno.webtube

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.*
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import java.io.ByteArrayInputStream

private val AD_HOSTS = listOf("doubleclick.net", "googlesyndication.com", "adservice.google.com",
    "pagead2.googlesyndication.com", "imasdk.googleapis.com")

private const val CLEAN = """(()=>{if(window.bw)return;window.bw=1;
const s=document.createElement('style');
s.textContent='ytd-ad-slot-renderer,ad-slot-renderer,ytm-promoted-sparkles-web-renderer,ytm-companion-ad-renderer,ytm-mealbar-promo-renderer,ytm-app-promo{display:none!important}';
document.head.appendChild(s);
setInterval(()=>document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button')?.click(),500)})()"""

private const val TOGGLE = "(v=>v&&(v.paused?v.play():v.pause()))(document.querySelector('video'))"

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var session: MediaSession
    private var full: View? = null
    private var fullCallback: WebChromeClient.CustomViewCallback? = null

    private fun js(code: String) { web.evaluateJavascript(code, null) }

    private fun exitFull() {
        full?.let { (window.decorView as ViewGroup).removeView(it) }
        full = null
        val cb = fullCallback
        fullCallback = null
        cb?.onCustomViewHidden()
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val host = request.url.host ?: return null
                if (AD_HOSTS.none { host == it || host.endsWith(".$it") }) return null
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme !in listOf("http", "https") || request.url.host == "play.google.com"
            override fun onPageFinished(view: WebView, url: String) { js(CLEAN) }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                full = view
                fullCallback = callback
                view.setBackgroundColor(Color.BLACK)
                (window.decorView as ViewGroup).addView(view, ViewGroup.LayoutParams(-1, -1))
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            override fun onHideCustomView() { exitFull() }
        }
        setContentView(web)

        session = MediaSession(this, "baleno")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { js(TOGGLE) }
            override fun onPause() { js(TOGGLE) }
            override fun onSkipToNext() { js("document.querySelector('video').currentTime+=10") }
            override fun onSkipToPrevious() { js("document.querySelector('video').currentTime-=10") }
        })
        session.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS)
            .setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
        session.isActive = true

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (full != null) exitFull() else if (web.canGoBack()) web.goBack() else finish()
            }
        })
        web.loadUrl("https://m.youtube.com")
    }

    override fun onDestroy() {
        session.release()
        web.destroy()
        super.onDestroy()
    }
}

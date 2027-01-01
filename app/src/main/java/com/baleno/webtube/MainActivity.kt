package com.baleno.webtube

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.*
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.io.ByteArrayInputStream

private val AD_HOSTS = listOf(
    "doubleclick.net", "googlesyndication.com", "adservice.google.com",
    "googleadservices.com", "pagead2.googlesyndication.com",
    "imasdk.googleapis.com", "s0.2mdn.net", "ad.doubleclick.net"
)
private val AD_PATHS = listOf("/pagead/", "/api/stats/ads", "/ptracking", "youtube.com/get_midroll_")

private const val CLEAN = """(()=>{if(window.cc)return;window.cc=1;let inAd=false;
try{Object.defineProperty(document,'hidden',{get:()=>false});
Object.defineProperty(document,'visibilityState',{get:()=>'visible'});}catch(e){}
const s=document.createElement('style');
s.textContent='ytd-ad-slot-renderer,ytm-ad-slot-renderer,ad-slot-renderer,ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytm-companion-ad-renderer,ytm-mealbar-promo-renderer,ytm-app-promo,.ytp-ad-overlay-container,.ytp-ad-message-container{display:none!important}';
document.head.appendChild(s);
setInterval(()=>{
  const skip=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-skip-button-slot,button.ytp-skip-ad-button');
  if(skip)skip.click();
  const ad=document.querySelector('.ad-showing,.ad-interrupting');
  const v=document.querySelector('video');
  if(ad&&v){
    inAd=true;
    v.muted=true;
    if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;
    else v.playbackRate=16;
  } else if(v&&inAd){
    inAd=false;
    v.muted=false;
    v.playbackRate=1;
  }
},300);})()"""

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var root: FrameLayout
    private lateinit var session: MediaSession
    private var full: View? = null
    private var fullDone: WebChromeClient.CustomViewCallback? = null

    private fun js(code: String) { web.evaluateJavascript(code, null) }
    private fun media(code: String) { js("(v=>{if(v){$code}})(document.querySelector('video'))") }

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
        web.setBackgroundColor(Color.BLACK)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            userAgentString = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        }
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

        root = FrameLayout(this).apply { addView(web) }
        setContentView(root)
        WindowCompat.getInsetsController(window, root).hide(WindowInsetsCompat.Type.systemBars())
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url.toString()
                val host = request.url.host ?: return null
                val blocked = AD_HOSTS.any { host == it || host.endsWith(".$it") } || AD_PATHS.any { url.contains(it) }
                if (!blocked) return null
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme !in listOf("http", "https") || request.url.host == "play.google.com"
            override fun onPageFinished(view: WebView, url: String) { js(CLEAN) }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
                full = view
                fullDone = callback
                view.setBackgroundColor(Color.BLACK)
                root.addView(view)
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            override fun onHideCustomView() { exitFull() }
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
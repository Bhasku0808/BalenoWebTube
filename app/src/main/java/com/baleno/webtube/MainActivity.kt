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

private val AD_HOSTS = listOf(
    "doubleclick.net", "googlesyndication.com", "adservice.google.com",
    "googleadservices.com", "pagead2.googlesyndication.com",
    "imasdk.googleapis.com", "s0.2mdn.net"
)
private val AD_PATHS = listOf("/pagead/", "/api/stats/ads", "/ptracking", "youtube.com/get_midroll_")

private const val CLEAN = """(()=>{if(window.bw)return;window.bw=1;
try{Object.defineProperty(document,'hidden',{get:()=>false});
Object.defineProperty(document,'visibilityState',{get:()=>'visible'});}catch(e){}
const s=document.createElement('style');
s.textContent='ytd-ad-slot-renderer,ytm-ad-slot-renderer,ad-slot-renderer,ytm-promoted-sparkles-web-renderer,ytm-promoted-video-renderer,ytm-companion-ad-renderer,ytm-mealbar-promo-renderer,ytm-app-promo,.ytp-ad-overlay-container,.ytp-ad-message-container{display:none!important}';
document.head.appendChild(s);
setInterval(()=>{
  const skip=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-skip-button-slot');
  if(skip)skip.click();
  const ad=document.querySelector('.ad-showing,.ad-interrupting');
  const v=document.querySelector('video');
  if(ad&&v){v.muted=true;if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;else v.playbackRate=16;}
  else if(v&&v.playbackRate>2){v.playbackRate=1;}
},400);})()"""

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
        web.settings.textZoom = 140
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
            override fun onSkipToNext() { js("(v=>v&&(v.currentTime+=10))(document.querySelector('video'))") }
            override fun onSkipToPrevious() { js("(v=>v&&(v.currentTime-=10))(document.querySelector('video'))") }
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
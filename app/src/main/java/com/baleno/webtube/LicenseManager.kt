package com.baleno.webtube

import android.app.Activity
import android.content.Context
import android.provider.Settings
import org.json.JSONObject
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

object LicenseManager {
    const val ENABLE_PAYWALL = false
    const val BASE_URL = "https://carcast-license.example.workers.dev" // your Worker URL
    val PLANS = listOf("day" to "1 Day", "week" to "7 Days", "month" to "1 Month", "lifetime" to "Lifetime")

    fun deviceId(context: Context): String {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        return MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun payUrl(context: Context, plan: String) = "$BASE_URL/pay?device_id=${deviceId(context)}&plan=$plan"

    fun check(activity: Activity, done: (Boolean) -> Unit) {
        if (!ENABLE_PAYWALL) { done(true); return }
        thread {
            val active = runCatching {
                JSONObject(URL("$BASE_URL/verify?device_id=${deviceId(activity)}").readText()).getBoolean("active")
            }.getOrDefault(false)
            activity.runOnUiThread { done(active) }
        }
    }
}

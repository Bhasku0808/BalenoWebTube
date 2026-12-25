package com.baleno.webtube

import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object UpdateManager {
    private const val LATEST = "https://api.github.com/repos/Bhasku0808/BalenoWebTube/releases/latest"

    fun check(activity: AppCompatActivity, manual: Boolean) {
        thread {
            try {
                val release = JSONObject(open(LATEST).inputStream.bufferedReader().use { it.readText() })
                val latest = release.getString("tag_name").substringAfterLast('.').toInt()
                if (latest <= BuildConfig.VERSION_CODE) {
                    if (manual) say(activity, "Up to date")
                    return@thread
                }
                val assets = release.getJSONArray("assets")
                val url = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .first { it.getString("name") == "app-debug.apk" }
                    .getString("browser_download_url")
                activity.runOnUiThread {
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        AlertDialog.Builder(activity)
                            .setTitle("Update available")
                            .setMessage("Version 1.0.$latest")
                            .setPositiveButton("Update") { _, _ -> download(activity, url) }
                            .setNegativeButton("Later", null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                if (manual) say(activity, "Update check failed: ${e.message}")
            }
        }
    }

    private fun download(activity: AppCompatActivity, url: String) {
        say(activity, "Downloading...")
        thread {
            try {
                val apk = File(activity.cacheDir, "app-debug.apk")
                open(url).inputStream.use { input -> apk.outputStream().use { input.copyTo(it) } }
                val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", apk)
                activity.runOnUiThread {
                    activity.startActivity(Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            } catch (e: Exception) {
                say(activity, "Download failed: ${e.message}")
            }
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10000
        readTimeout = 30000
    }

    private fun say(activity: AppCompatActivity, text: String) {
        activity.runOnUiThread { Toast.makeText(activity, text, Toast.LENGTH_SHORT).show() }
    }
}

package com.hkn.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView

    inner class Bridge {
        @JavascriptInterface
        fun getState(): String = Store.getState(this@MainActivity).toString()

        @JavascriptInterface
        fun saveState(json: String) {
            try {
                Store.setState(this@MainActivity, JSONObject(json))
                Scheduler.rescheduleAll(this@MainActivity)
            } catch (_: Exception) {}
        }

        @JavascriptInterface
        fun startTimer(ms: Long) {
            Store.setTimerAt(this@MainActivity, System.currentTimeMillis() + ms)
            Scheduler.rescheduleAll(this@MainActivity)
        }

        @JavascriptInterface
        fun cancelTimer() {
            Store.setTimerAt(this@MainActivity, 0)
            Scheduler.rescheduleAll(this@MainActivity)
        }

        @JavascriptInterface
        fun getTimerAt(): Long = Store.getTimerAt(this@MainActivity)

        @JavascriptInterface
        fun toast(s: String) {
            runOnUiThread { Toast.makeText(this@MainActivity, s, Toast.LENGTH_SHORT).show() }
        }

        @JavascriptInterface
        fun testSound(kind: String) {
            val i = Intent(this@MainActivity, RingService::class.java)
            i.action = RingService.ACT_START
            i.putExtra("kind", kind)
            i.putExtra("label", if (kind == Scheduler.KIND_WATER) "Deneme: su sesi" else "Deneme: buzzer")
            i.putExtra("snooze", 0)
            startForegroundService(i)
        }

        @JavascriptInterface
        fun openSettings() { runOnUiThread { askPermissions(true) } }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#2E3136")
        window.navigationBarColor = Color.parseColor("#2E3136")
        web = WebView(this)
        web.setBackgroundColor(Color.parseColor("#2E3136"))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.textZoom = 100
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("file:///android_asset/index.html")
        setContentView(web)
        Scheduler.rescheduleAll(this)
        askPermissions(false)
    }

    private fun askPermissions(force: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 5)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val nm = getSystemService(NotificationManager::class.java)
            if (!nm.canUseFullScreenIntent() && (force || !Store.getFlag(this, "asked_fsi"))) {
                Store.setFlag(this, "asked_fsi")
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName")))
                    Toast.makeText(this, "Tam ekran alarm iznini aç", Toast.LENGTH_LONG).show()
                    return
                } catch (_: Exception) {}
            }
        }
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName) && (force || !Store.getFlag(this, "asked_batt"))) {
            Store.setFlag(this, "asked_batt")
            try {
                @SuppressLint("BatteryLife")
                val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                startActivity(i)
            } catch (_: Exception) {}
        }
    }

    override fun onResume() {
        super.onResume()
        if (::web.isInitialized) web.evaluateJavascript("window.onAppResume && onAppResume()", null)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("goBack()") { r ->
            if (r != "true") finish()
        }
    }
}

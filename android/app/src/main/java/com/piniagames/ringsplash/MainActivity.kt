package com.piniagames.ringsplash

import android.annotation.SuppressLint
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

/**
 * Ring Splash is one HTML page (the same index.html GitHub Pages serves). This activity shows it
 * full screen and connects it to the phone:
 *  - gravity sensor -> window.ringSplashGravity(x, y)
 *  - back button    -> window.ringSplashBack(); the app closes when the game says it is done
 *  - going to the background -> window.ringSplashPause()
 *  - donations through Google Play Billing (see Donations.kt), via window.RingSplashNative
 */
class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var web: WebView
    private lateinit var donations: Donations
    private lateinit var sensors: SensorManager
    private var gravity: Sensor? = null
    private var lastSent = 0L

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // The page is served from https://appassets.androidplatform.net, so the WebView treats it
        // as a secure page (storage, audio and sensors behave as they do on the web).
        val assets = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#2a0f1c"))
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    assets.shouldInterceptRequest(request.url)
            }
        }
        setContentView(web)
        hideSystemBars()

        donations = Donations(this) { js -> runOnUiThread { web.evaluateJavascript(js, null) } }
        web.addJavascriptInterface(Bridge(), "RingSplashNative")
        web.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")

        sensors = getSystemService(SENSOR_SERVICE) as SensorManager
        gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("(window.ringSplashBack ? window.ringSplashBack() : false)") { handled ->
                    if (handled != "true") finish()
                }
            }
        })
    }

    /** What the page can call. These run on a WebView thread, so UI work is posted to the main thread. */
    inner class Bridge {
        @JavascriptInterface
        fun products(): String = donations.productsJson()

        @JavascriptInterface
        fun donate(productId: String) {
            runOnUiThread { donations.buy(this@MainActivity, productId) }
        }
    }

    private fun hideSystemBars() {
        val c = WindowInsetsControllerCompat(window, web)
        c.hide(WindowInsetsCompat.Type.systemBars())
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        gravity?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        web.evaluateJavascript("window.ringSplashPause && window.ringSplashPause()", null)
        sensors.unregisterListener(this)
        web.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        donations.close()
        web.destroy()
        super.onDestroy()
    }

    override fun onSensorChanged(e: SensorEvent) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSent < 16) return   // about 60 updates a second is plenty
        lastSent = now
        // Device-frame gravity in m/s², the same axes the page gets from the browser's devicemotion.
        web.evaluateJavascript("window.ringSplashGravity && window.ringSplashGravity(${e.values[0]},${e.values[1]})", null)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        fun js(s: String): String = JSONObject.quote(s)
    }
}

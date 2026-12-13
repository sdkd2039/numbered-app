package com.sutstudio.numberedapp.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.WebChromeClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * ملء الشاشة للفيديو: يدير الاتجاه الأفقي وإخفاء أشرطة النظام.
 * يُستخدم لمشغّل التلاوات المرئية ولبث يوتيوب داخل التطبيق.
 */
class FullscreenController(private val activity: Activity) {

    /** مشغّل التلاوات بملء الشاشة. */
    var videoFullscreen by mutableStateOf(false)
        private set

    /** عرض ملء الشاشة القادم من يوتيوب (WebView). */
    private var customView by mutableStateOf<View?>(null)
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    val isActive: Boolean get() = videoFullscreen || customView != null

    fun toggleVideo() {
        videoFullscreen = !videoFullscreen
        applySystemUi(videoFullscreen)
    }

    fun showCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customCallback = callback
        view.setBackgroundColor(Color.BLACK)
        (activity.window.decorView as ViewGroup).addView(
            view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        applySystemUi(true)
    }

    fun hideCustomView() {
        val view = customView ?: return
        (activity.window.decorView as ViewGroup).removeView(view)
        customView = null
        customCallback?.onCustomViewHidden()
        customCallback = null
        applySystemUi(videoFullscreen)
    }

    /** زر الرجوع: يخرج من ملء الشاشة أولًا. */
    fun exit(): Boolean {
        if (customView != null) {
            hideCustomView()
            return true
        }
        if (videoFullscreen) {
            toggleVideo()
            return true
        }
        return false
    }

    private fun applySystemUi(fullscreen: Boolean) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (fullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

val LocalFullscreen = staticCompositionLocalOf<FullscreenController> {
    error("FullscreenController not provided")
}

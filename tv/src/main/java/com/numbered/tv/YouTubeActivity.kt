package com.sutstudio.numberedtv

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.LiveChannel

/**
 * مشاهدة القنوات بالرابط المكتوب في ورقة «بث مباشر».
 * الريموت يتحكم بالفيديو مباشرة: موافق = إيقاف/تشغيل، يمين/يسار = تقديم/ترجيع،
 * أعلى/أسفل أو CH+/CH- = تبديل القناة، رجوع = خروج.
 */
class YouTubeActivity : Activity() {

    private var webView: WebView? = null
    private lateinit var root: FrameLayout
    private lateinit var info: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var channels: List<LiveChannel> = emptyList()
    private var index = 0

    /** صفحة موافقة يوتيوب تحتاج التنقل داخلها بالأسهم. */
    private var pageNeedsKeys = false
    private var retryOnOk = false

    private val hideInfo = Runnable { info.visibility = View.GONE }

    /** يوتيوب يعرض رسالته داخل الصفحة عند تعذر البث؛ نوضح للمستخدم ما يمكنه فعله. */
    private val checkPlayback = Runnable {
        runJs("(function(){var v=document.querySelector('video');return !!(v&&v.readyState>2);})()") { ok ->
            if (ok != "true" && !pageNeedsKeys) showProblem("البث غير متاح الآن · موافق لإعادة المحاولة")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val names = intent.getStringArrayExtra(EXTRA_NAMES).orEmpty()
        val videos = intent.getStringArrayExtra(EXTRA_VIDEOS).orEmpty()
        val ids = intent.getStringArrayExtra(EXTRA_CHANNELS).orEmpty()
        channels = names.indices.map { LiveChannel(names[it], ids[it], videos[it]) }
        index = (savedInstanceState ?: intent.extras)?.getInt(EXTRA_INDEX) ?: 0
        if (channels.isEmpty()) {
            finish()
            return
        }

        val match = ViewGroup.LayoutParams.MATCH_PARENT
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        info = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 20f
            val pad = (18 * resources.displayMetrics.density).toInt()
            setPadding(pad * 2, pad, pad * 2, pad)
            background = GradientDrawable().apply {
                setColor(0xD9161B22.toInt())
                cornerRadius = pad * 1.2f
            }
        }
        // بعض الأجهزة بلا WebView
        webView = try {
            WebView(this).apply {
                setBackgroundColor(Color.BLACK)
                isFocusable = false
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    // لا نغادر المشغّل إلى روابط أخرى
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val target = request.url
                        val youtube = target.host.orEmpty().let { it == "youtube.com" || it.endsWith(".youtube.com") }
                        return !(youtube && (target.path.orEmpty().startsWith("/embed/") || target.host == "consent.youtube.com"))
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        pageNeedsKeys = url.contains("consent.youtube.com")
                        view.isFocusable = pageNeedsKeys
                        if (pageNeedsKeys) view.requestFocus()
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
        webView?.let { root.addView(it, FrameLayout.LayoutParams(match, match)) }
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        root.addView(
            info,
            FrameLayout.LayoutParams(wrap, wrap, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = (40 * resources.displayMetrics.density).toInt()
            }
        )
        setContentView(root)
        load()
    }

    private fun load() {
        val web = webView
        if (web == null) {
            showProblem("هذا الجهاز لا يدعم عرض يوتيوب داخل التطبيق")
            return
        }
        val ch = channels[index]
        retryOnOk = false
        pageNeedsKeys = false
        showInfo("${ch.name}  ●  مباشر")
        val params = "playsinline=1&rel=0&controls=0&iv_load_policy=3&autoplay=1"
        val url = if (ch.videoId.isNotBlank()) {
            "https://www.youtube.com/embed/${ch.videoId}?$params"
        } else {
            "https://www.youtube.com/embed/live_stream?channel=${ch.channelId}&$params"
        }
        // يوتيوب يرفض التشغيل داخل التطبيقات بدون مصدر
        web.loadUrl(url, mapOf("Referer" to Config.SITE_URL))
        handler.removeCallbacks(checkPlayback)
        handler.postDelayed(checkPlayback, 15_000)
    }

    private fun showInfo(text: String) {
        info.text = text
        info.visibility = View.VISIBLE
        handler.removeCallbacks(hideInfo)
        handler.postDelayed(hideInfo, 4_000)
    }

    private fun showProblem(text: String) {
        retryOnOk = true
        info.text = text
        info.visibility = View.VISIBLE
        handler.removeCallbacks(hideInfo)
    }

    private fun runJs(script: String, onResult: (String?) -> Unit = {}) {
        webView?.evaluateJavascript(script) { if (!isDestroyed) onResult(it) }
    }

    private fun toggle() {
        if (retryOnOk) {
            load()
            return
        }
        runJs(
            "(function(){var v=document.querySelector('video');if(!v)return 'none';" +
                "if(v.paused){v.muted=false;v.play();return 'play';}v.pause();return 'pause';})()"
        ) { result ->
            when (result?.trim('"')) {
                "play" -> showInfo("تشغيل")
                "pause" -> showInfo("إيقاف مؤقت")
            }
        }
    }

    private fun setPlaying(play: Boolean) =
        runJs("(function(){var v=document.querySelector('video');if(v){${if (play) "v.play()" else "v.pause()"};}})()")

    private fun seek(seconds: Int) {
        runJs("(function(){var v=document.querySelector('video');if(v)v.currentTime=Math.max(0,v.currentTime+($seconds));})()")
        showInfo(if (seconds > 0) "تقديم $seconds ثوانٍ" else "ترجيع ${-seconds} ثوانٍ")
    }

    private fun zap(step: Int) {
        if (channels.size < 2) {
            showInfo(channels[index].name)
            return
        }
        index = (index + step + channels.size) % channels.size
        load()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (pageNeedsKeys || channels.isEmpty()) return super.dispatchKeyEvent(event)
        val action: () -> Unit = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> ::toggle
            KeyEvent.KEYCODE_MEDIA_PLAY -> { { setPlaying(true) } }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { { setPlaying(false) } }
            KeyEvent.KEYCODE_MEDIA_STOP -> ::finish
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { { seek(10) } }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> { { seek(-10) } }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { { zap(1) } }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { { zap(-1) } }
            KeyEvent.KEYCODE_INFO, KeyEvent.KEYCODE_MENU -> { { showInfo(channels[index].name) } }
            else -> return super.dispatchKeyEvent(event)
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) action()
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(EXTRA_INDEX, index)
    }

    override fun onPause() {
        super.onPause()
        webView?.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView?.onResume()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        webView?.run {
            stopLoading()
            (parent as? ViewGroup)?.removeView(this)
            destroy()
        }
        webView = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_NAMES = "names"
        private const val EXTRA_VIDEOS = "videos"
        private const val EXTRA_CHANNELS = "channels"
        private const val EXTRA_INDEX = "index"

        fun intent(context: Context, channels: List<LiveChannel>, index: Int): Intent =
            Intent(context, YouTubeActivity::class.java)
                .putExtra(EXTRA_NAMES, channels.map { it.name }.toTypedArray())
                .putExtra(EXTRA_VIDEOS, channels.map { it.videoId }.toTypedArray())
                .putExtra(EXTRA_CHANNELS, channels.map { it.channelId }.toTypedArray())
                .putExtra(EXTRA_INDEX, index.coerceAtLeast(0))
    }
}

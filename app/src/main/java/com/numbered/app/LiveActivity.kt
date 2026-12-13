package com.sutstudio.numberedapp

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.LiveChannel
import com.sutstudio.numberedapp.ui.ChannelLogo
import com.sutstudio.numberedapp.ui.LiveDot
import com.sutstudio.numberedapp.ui.NColors
import com.sutstudio.numberedapp.ui.NumberedTheme
import com.sutstudio.numberedapp.ui.openUrl

/**
 * شاشة مشاهدة البث المباشر.
 * المشغّل هنا WebView عادي خارج واجهة Compose، بنفس طريقة تطبيق معدودات السابق
 * (اللي كان يعرض يوتيوب بالصورة)، لأن الفيديو داخل Compose كان يطلع صوت بدون صورة.
 */
class LiveActivity : ComponentActivity() {

    private lateinit var webView: WebView
    private var customView: View? = null
    private var customCallback: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val channel = LiveChannel(
            name = intent.getStringExtra(EXTRA_NAME).orEmpty(),
            channelId = intent.getStringExtra(EXTRA_CHANNEL).orEmpty(),
            videoId = intent.getStringExtra(EXTRA_VIDEO).orEmpty(),
            image = intent.getStringExtra(EXTRA_IMAGE),
            pageUrl = intent.getStringExtra(EXTRA_PAGE)
        )

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            // ملاحظة: نترك وكيل المتصفح الافتراضي للـ WebView كما هو (تغييره قد يجعل يوتيوب يرسل فيديو لا يُعرض)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val target = request.url.toString()
                    if (target.contains("youtube.com/embed/") || target.contains("consent.youtube.com")) return false
                    openUrl(view.context, target)
                    return true
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) = showCustom(view, callback)
                override fun onHideCustomView() = hideCustom()
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(composeBar(top = true, channel = channel), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(
                FrameLayout(context).apply { addView(webView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            )
            addView(composeBar(top = false, channel = channel), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        setContentView(root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) hideCustom() else finish()
            }
        })

        if (savedInstanceState == null) {
            val params = "playsinline=1&rel=0&modestbranding=1&autoplay=1"
            val url = if (channel.videoId.isNotBlank()) {
                "https://www.youtube.com/embed/${channel.videoId}?$params"
            } else {
                "https://www.youtube.com/embed/live_stream?channel=${channel.channelId}&$params"
            }
            webView.loadUrl(url, mapOf("Referer" to Config.SITE_URL))
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    /** الشريط العلوي (إغلاق + شعار + اسم القناة) والسفلي (فتح في يوتيوب). */
    private fun composeBar(top: Boolean, channel: LiveChannel) = ComposeView(this).apply {
        setContent {
            NumberedTheme {
                if (top) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { finish() }) {
                            Icon(painterResource(R.drawable.ic_close), "إغلاق", tint = androidx.compose.ui.graphics.Color.White)
                        }
                        Spacer(Modifier.width(4.dp))
                        ChannelLogo(channel.image, 40.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                channel.name,
                                color = androidx.compose.ui.graphics.Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LiveDot(14.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("مباشر الآن", color = NColors.Red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().navigationBarsPadding(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                        Text(
                            "فتح في يوتيوب",
                            color = NColors.Muted,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .padding(vertical = 10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val url = if (channel.videoId.isNotBlank()) "https://www.youtube.com/watch?v=${channel.videoId}"
                                    else channel.pageUrl ?: "https://www.youtube.com/channel/${channel.channelId}/live"
                                    openUrl(this@LiveActivity, url)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }

    /** ملء الشاشة من زر يوتيوب نفسه. */
    private fun showCustom(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customCallback = callback
        view.setBackgroundColor(Color.BLACK)
        (window.decorView as ViewGroup).addView(
            view,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun hideCustom() {
        val view = customView ?: return
        (window.decorView as ViewGroup).removeView(view)
        customView = null
        customCallback?.onCustomViewHidden()
        customCallback = null
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        webView.onPause()
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
    }

    override fun onDestroy() {
        webView.stopLoading()
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_NAME = "name"
        private const val EXTRA_CHANNEL = "channel"
        private const val EXTRA_VIDEO = "video"
        private const val EXTRA_IMAGE = "image"
        private const val EXTRA_PAGE = "page"

        fun intent(context: Context, ch: LiveChannel): Intent =
            Intent(context, LiveActivity::class.java)
                .putExtra(EXTRA_NAME, ch.name)
                .putExtra(EXTRA_CHANNEL, ch.channelId)
                .putExtra(EXTRA_VIDEO, ch.videoId)
                .putExtra(EXTRA_IMAGE, ch.image)
                .putExtra(EXTRA_PAGE, ch.pageUrl)
    }
}

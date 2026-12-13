package com.sutstudio.numberedapp.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.LiveChannel

/**
 * شاشة فيديو التلاوة. تعرض نفس المشغّل الذي يعمل في الخلفية،
 * فلو طلعت من التطبيق يكمل الصوت، ولو رجعت يرجع الفيديو.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoSurface(
    player: Player?,
    attached: Boolean,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = true
                controllerAutoShow = true
                controllerShowTimeoutMs = 2500
                setShowNextButton(false)
                setShowPreviousButton(false)
                setShowFastForwardButton(true)
                setShowRewindButton(true)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(Color.BLACK)
                setBackgroundColor(Color.BLACK)
                keepScreenOn = true
                setFullscreenButtonClickListener { onFullscreen() }
            }
        },
        update = { view ->
            val target = if (attached) player else null
            if (view.player !== target) view.player = target
        },
        onRelease = { it.player = null }
    )
}

/**
 * بث يوتيوب المباشر داخل التطبيق (بدون الانتقال ليوتيوب).
 * نفتح صفحة مشغّل يوتيوب مباشرة مع ذكر موقع معدودات كمصدر (Referer)،
 * لأن يوتيوب يرفض التشغيل داخل التطبيقات بدونه (شاشة سوداء أو خطأ 153).
 * رقم البث يأتي تلقائيًا من LiveResolver، وإذا لم يتوفر نستخدم بث القناة المباشر.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLive(
    channel: LiveChannel,
    videoId: String?,
    fullscreen: FullscreenController,
    modifier: Modifier = Modifier,
    autoplay: Boolean = false
) {
    val params = "playsinline=1&rel=0&modestbranding=1&autoplay=${if (autoplay) 1 else 0}"
    val url = if (videoId != null) {
        "https://www.youtube.com/embed/$videoId?$params"
    } else {
        "https://www.youtube.com/embed/live_stream?channel=${channel.channelId}&$params"
    }
    val headers = mapOf("Referer" to Config.SITE_URL)

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(Color.BLACK)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                // يوتيوب يتعامل مع المتصفح العادي أفضل من علامة WebView
                settings.userAgentString = settings.userAgentString.replace("; wv", "")
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : WebViewClient() {
                    // يبقى المشغّل داخل التطبيق؛ أي رابط آخر (مثل عنوان الفيديو) يفتح في يوتيوب
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val target = request.url.toString()
                        if (target.contains("youtube.com/embed/") || target.contains("consent.youtube.com")) return false
                        openUrl(view.context, target)
                        return true
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        fullscreen.showCustomView(view, callback)
                    }

                    override fun onHideCustomView() {
                        fullscreen.hideCustomView()
                    }
                }
                loadUrl(url, headers)
            }
        },
        onRelease = { web ->
            web.stopLoading()
            web.destroy()
        }
    )
}

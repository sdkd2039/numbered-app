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
 * يبدأ برقم البث الحالي، وإذا انتهى ذاك البث ينتقل تلقائيًا لبث القناة المباشر.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeLive(channel: LiveChannel, fullscreen: FullscreenController, modifier: Modifier = Modifier) {
    val origin = Config.SITE_URL.trimEnd('/')
    val html = """
        <!doctype html><html><head>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;height:100%;background:#000;overflow:hidden}
        #p{position:absolute;top:0;left:0;width:100%;height:100%;border:0}</style>
        </head><body><div id="p"></div>
        <script>
          var fell = false;
          function fallback() {
            if (fell) return; fell = true;
            var f = document.createElement('iframe');
            f.id = 'p';
            f.src = 'https://www.youtube.com/embed/live_stream?channel=${channel.channelId}&playsinline=1&rel=0';
            f.allow = 'autoplay; encrypted-media; fullscreen; picture-in-picture';
            f.setAttribute('allowfullscreen', '');
            var old = document.getElementById('p');
            old.parentNode.replaceChild(f, old);
          }
          function onYouTubeIframeAPIReady() {
            new YT.Player('p', {
              width: '100%', height: '100%', videoId: '${channel.videoId}',
              playerVars: { playsinline: 1, rel: 0, autoplay: 0, origin: '$origin' },
              events: {
                onError: fallback,
                onStateChange: function (e) { if (e.data === 0) fallback(); }
              }
            });
          }
          var s = document.createElement('script');
          s.src = 'https://www.youtube.com/iframe_api';
          s.onerror = fallback;
          document.head.appendChild(s);
        </script></body></html>
    """.trimIndent()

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
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : WebViewClient() {
                    // الضغط على شعار يوتيوب أو العنوان يفتح يوتيوب خارج التطبيق بدل تغيير المشغّل
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        openUrl(view.context, request.url.toString())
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
                loadDataWithBaseURL(Config.SITE_URL, html, "text/html", "UTF-8", null)
            }
        },
        onRelease = { web ->
            web.stopLoading()
            web.loadUrl("about:blank")
            web.destroy()
        }
    )
}

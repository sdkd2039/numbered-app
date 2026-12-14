package com.sutstudio.numberedapp.player

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.sutstudio.numberedapp.R
import java.io.ByteArrayOutputStream
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** ما يُشغَّل: تلاوة أو إذاعة. */
data class PlayItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val isLive: Boolean,
    val artworkUrl: String? = null
)

/** حالة المشغّل كما تعرضها الواجهة. */
data class PlayerUi(
    val mediaId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLive: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** عرض الفيديو ÷ طوله (0 = غير معروف بعد). */
    val videoAspect: Float = 0f,
    val error: String? = null
) {
    val hasMedia: Boolean get() = mediaId != null
}

/** وصلة بين الواجهة وخدمة التشغيل. */
class PlayerConnection(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: (() -> Unit)? = null
    private var ticker: Job? = null
    private val liveIds = HashSet<String>()

    /**
     * شعار معدودات (أيقونة التطبيق) يظهر في إشعار التشغيل وشاشة القفل.
     * نصغّره إلى 512 بكسل حتى لا يثقل الإرسال للخدمة.
     */
    private val appArtwork: ByteArray? by lazy {
        try {
            val src = BitmapFactory.decodeResource(appContext.resources, R.mipmap.ic_launcher) ?: return@lazy null
            val size = 512
            val scaled = if (src.width > size) Bitmap.createScaledBitmap(src, size, size * src.height / src.width, true) else src
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }

    /** المشغّل نفسه، تربطه شاشة الفيديو (PlayerView) لعرض التلاوة المرئية. */
    private val _player = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _state = MutableStateFlow(PlayerUi())
    val state: StateFlow<PlayerUi> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish()
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.value = _state.value.copy(error = "تعذر التشغيل، تحقق من الاتصال وحاول مرة أخرى")
        }
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val f = MediaController.Builder(appContext, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull() ?: return@addListener
            controller = c
            _player.value = c
            c.addListener(listener)
            publish()
            pending?.invoke()
            pending = null
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun release() {
        ticker?.cancel()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        _player.value = null
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) action(c) else {
            pending = { controller?.let(action) }
            connect()
        }
    }

    /** يشغّل البث (من الويدجت): إن كان يعمل نفسه الآن يبقى كما هو. */
    fun playLive(item: PlayItem) = withController { c ->
        if (c.currentMediaItem?.mediaId == item.id && c.isPlaying) return@withController
        playOrToggle(item)
    }

    /** يشغّل عنصرًا جديدًا، أو يوقف/يكمل إذا كان هو نفسه المشغّل الحالي. */
    fun playOrToggle(item: PlayItem) {
        withController { c ->
            if (c.currentMediaItem?.mediaId == item.id) {
                if (c.isPlaying) c.pause() else {
                    if (c.playbackState == Player.STATE_IDLE) c.prepare()
                    if (c.playbackState == Player.STATE_ENDED) c.seekTo(0)
                    c.play()
                }
                return@withController
            }
            if (item.isLive) liveIds.add(item.id)
            val metadata = MediaMetadata.Builder()
                .setTitle(item.title)
                .setArtist(item.subtitle)
                .setAlbumTitle("معدودات")
                .apply {
                    // الإذاعات بشعارها، والتلاوات بشعار معدودات
                    val art = item.artworkUrl
                    if (art != null) setArtworkUri(Uri.parse(art))
                    else appArtwork?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
                }
                .build()
            val media = MediaItem.Builder()
                .setMediaId(item.id)
                .setUri(item.url)
                .setMediaMetadata(metadata)
                .apply { if (item.url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .build()
            _state.value = _state.value.copy(error = null)
            c.setMediaItem(media)
            c.prepare()
            c.play()
        }
    }

    fun toggle() = withController { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun seekBy(deltaMs: Long) = withController { c ->
        if (c.isCurrentMediaItemLive) return@withController
        val duration = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0, duration))
        publish()
    }

    fun seekTo(positionMs: Long) = withController { c ->
        c.seekTo(positionMs.coerceAtLeast(0))
        publish()
    }

    /** إيقاف مؤقت (مثلًا عند فتح بث يوتيوب حتى لا يتداخل الصوت). */
    fun pause() {
        controller?.let { if (it.isPlaying) it.pause() }
    }

    fun stop() = withController { c ->
        c.stop()
        c.clearMediaItems()
        publish()
    }

    private fun publish() {
        val c = controller ?: return
        val item = c.currentMediaItem
        val id = item?.mediaId?.takeIf { it.isNotEmpty() }
        _state.value = PlayerUi(
            mediaId = id,
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            subtitle = item?.mediaMetadata?.artist?.toString().orEmpty(),
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            isLive = id != null && (id in liveIds || c.isCurrentMediaItemLive),
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            videoAspect = c.videoSize.let { v ->
                if (v.width > 0 && v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else 0f
            },
            error = if (id == null) null else _state.value.error
        )
        if (c.isPlaying) startTicker() else ticker?.cancel()
    }

    /** تحديث شريط التقدم أثناء التشغيل. */
    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                delay(500)
                val c = controller ?: break
                _state.value = _state.value.copy(
                    positionMs = c.currentPosition.coerceAtLeast(0),
                    durationMs = c.duration.takeIf { it > 0 } ?: _state.value.durationMs
                )
                if (!c.isPlaying) break
            }
        }
    }
}

package com.sutstudio.numberedtv.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MediaKind(val prefix: String) {
    Telawa("telawa:"),
    Radio("radio:")
}

/** عنصر في قائمة التشغيل: تلاوة أو إذاعة. */
data class PlayItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val artworkUrl: String? = null
)

data class PlayerUi(
    val mediaId: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val isPlaying: Boolean = false,
    /** المستخدم يريد التشغيل (ولو كان التحميل جاريًا). */
    val wantsToPlay: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val index: Int = 0,
    val count: Int = 0,
    val speed: Float = 1f,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val error: String? = null
) {
    val hasMedia: Boolean get() = mediaId != null
    val kind: MediaKind?
        get() = mediaId?.let { id -> MediaKind.entries.firstOrNull { id.startsWith(it.prefix) } }
    /** المعرّف يحمل الرابط بعد البادئة. */
    val url: String get() = mediaId?.substringAfter(':').orEmpty()
    val isLive: Boolean get() = kind == MediaKind.Radio
}

/** وصلة الواجهة بخدمة التشغيل. كل أوامر الريموت تمر من هنا. */
class TvPlayer(context: Context) {

    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pending: ((MediaController) -> Unit)? = null
    private var ticker: Job? = null

    private val _player = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _state = MutableStateFlow(PlayerUi())
    val state: StateFlow<PlayerUi> = _state.asStateFlow()

    /** بلا موضع التشغيل: الشاشات خارج المشغّل لا يُعاد بناؤها كل نصف ثانية بسبب شريط الوقت. */
    val summary: Flow<PlayerUi> =
        _state.map { it.copy(positionMs = 0, durationMs = 0) }.distinctUntilChanged()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish()

        override fun onPlayerError(error: PlaybackException) {
            // تأخرنا عن نافذة البث المباشر (مثلًا بعد إيقاف طويل): نرجع للحظة الحالية
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                controller?.run {
                    seekToDefaultPosition()
                    prepare()
                }
            }
        }
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(app, ComponentName(app, TvPlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            val c = runCatching { f.get() }.getOrNull()
            if (c == null) {
                future = null
                return@addListener
            }
            controller = c
            _player.value = c
            c.addListener(listener)
            publish()
            pending?.invoke(c)
            pending = null
        }, ContextCompat.getMainExecutor(app))
    }

    fun release() {
        scope.cancel()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        _player.value = null
    }

    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) action(c) else {
            pending = action
            connect()
        }
    }

    /** يشغّل العنصر المطلوب ضمن قائمته، فيعمل «التالي» و«السابق». إن كان هو الحالي نكمله من مكانه. */
    fun play(items: List<PlayItem>, index: Int) = withController { c ->
        val item = items.getOrNull(index) ?: return@withController
        if (c.currentMediaItem?.mediaId == item.id && c.playerError == null) {
            resume(c)
            return@withController
        }
        if (!item.id.startsWith(MediaKind.Telawa.prefix)) {
            c.setPlaybackSpeed(1f)
            c.repeatMode = Player.REPEAT_MODE_OFF
        }
        c.setMediaItems(items.map(::toMediaItem), index, C.TIME_UNSET)
        c.prepare()
        c.play()
    }

    private fun toMediaItem(item: PlayItem): MediaItem = MediaItem.Builder()
        .setMediaId(item.id)
        .setUri(item.url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(item.title)
                .setArtist(item.subtitle)
                .setAlbumTitle("معدودات")
                .apply { item.artworkUrl?.let { setArtworkUri(Uri.parse(it)) } }
                .build()
        )
        .apply { if (item.url.contains(".m3u8")) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .build()

    private fun resume(c: MediaController) {
        when {
            // البث يكمل من اللحظة الحالية لا من لحظة الإيقاف
            _state.value.isLive && !c.isPlaying -> c.seekToDefaultPosition()
            c.playbackState == Player.STATE_ENDED -> c.seekTo(0)
        }
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun toggle() = withController { c ->
        if (c.mediaItemCount == 0) return@withController
        if (c.playWhenReady && c.playbackState != Player.STATE_ENDED && c.playerError == null) c.pause()
        else resume(c)
    }

    fun play() = withController { c -> if (c.mediaItemCount > 0) resume(c) }

    fun pause() {
        controller?.pause()
    }

    /** إعادة المحاولة بعد انقطاع الاتصال. */
    fun retry() = withController { c ->
        c.prepare()
        c.play()
    }

    /** الإذاعة بث مباشر فلا تقديم فيها ولا ترجيع. */
    fun seekBy(deltaMs: Long) = withController { c ->
        if (_state.value.kind == MediaKind.Radio || !c.isCurrentMediaItemSeekable) return@withController
        val end = c.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0, end))
        publish()
    }

    /** الأرقام 0–9 في الريموت: القفز إلى 0%–90% من التلاوة. */
    fun seekToTenth(digit: Int) = withController { c ->
        val duration = c.duration
        if (_state.value.isLive || duration <= 0) return@withController
        c.seekTo(duration * digit.coerceIn(0, 9) / 10)
        publish()
    }

    fun next() = move(1)
    fun previous() = move(-1)

    /** التنقل يلتف من آخر القائمة إلى أولها. */
    private fun move(step: Int) = withController { c ->
        val count = c.mediaItemCount
        if (count < 2) return@withController
        c.seekToDefaultPosition((c.currentMediaItemIndex + step + count) % count)
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun cycleSpeed() = withController { c ->
        val i = SPEEDS.indexOfFirst { it == c.playbackParameters.speed }
        c.setPlaybackSpeed(SPEEDS[(i + 1) % SPEEDS.size])
    }

    /** بدون تكرار ← تكرار التلاوة ← تكرار القائمة. */
    fun cycleRepeat() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun stop() {
        pending = null
        controller?.run {
            stop()
            clearMediaItems()
        }
        publish()
    }

    private fun publish() {
        val c = controller ?: return
        val item = c.currentMediaItem
        val meta = item?.mediaMetadata
        _state.value = PlayerUi(
            mediaId = item?.mediaId?.takeIf { it.isNotEmpty() },
            title = meta?.title?.toString().orEmpty(),
            subtitle = meta?.artist?.toString().orEmpty(),
            artworkUrl = meta?.artworkUri?.toString(),
            isPlaying = c.isPlaying,
            wantsToPlay = c.playWhenReady && c.playbackState != Player.STATE_ENDED,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            index = c.currentMediaItemIndex,
            count = c.mediaItemCount,
            speed = c.playbackParameters.speed,
            repeatMode = c.repeatMode,
            error = if (c.playerError != null) "تعذر التشغيل، تحقق من الاتصال وحاول مرة أخرى" else null
        )
        if (c.isPlaying) startTicker() else ticker?.cancel()
    }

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
            }
        }
    }

    companion object {
        const val SEEK_STEP_MS = 10_000L
        val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
    }
}

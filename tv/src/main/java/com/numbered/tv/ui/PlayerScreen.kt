package com.sutstudio.numberedtv.ui

import android.graphics.Color as AndroidColor
import android.view.KeyEvent as NativeKeyEvent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.player.MediaKind
import com.sutstudio.numberedtv.player.PlayerUi
import com.sutstudio.numberedtv.player.TvPlayer
import kotlinx.coroutines.delay

private const val HIDE_AFTER_MS = 5_000L

/**
 * المشغّل بملء الشاشة، للتلاوات والإذاعات.
 *
 * والأدوات مخفية:  موافق = إيقاف/تشغيل · يمين/يسار = تقديم/ترجيع · CH+/CH- = التالي/السابق
 *                  أعلى/أسفل = إظهار الأدوات
 * والأدوات ظاهرة:  الأسهم تتنقل بين الأزرار، والرجوع يخفيها.
 * الأرقام 0–9 تقفز داخل التلاوة.
 */
@Composable
fun PlayerScreen(
    vm: TvViewModel
) {
    val player = vm.player
    val state by player.state.collectAsStateWithLifecycle()
    val media by player.player.collectAsStateWithLifecycle()
    val kind = state.kind
    val isRadio = kind == MediaKind.Radio

    val rootFocus = remember { FocusRequester() }
    val playFocus = remember { FocusRequester() }
    val barFocus = remember { FocusRequester() }
    var controls by remember { mutableStateOf(true) }
    var focusBar by remember { mutableStateOf(false) }
    var activity by remember { mutableIntStateOf(0) }

    KeepScreenOn(enabled = state.isPlaying && !isRadio)

    // الإذاعة بلا صورة، فتبقى أدواتها ظاهرة. وكذلك عند الخطأ
    val pinned = isRadio || state.error != null
    LaunchedEffect(controls, activity, state.isPlaying, pinned) {
        if (controls && state.isPlaying && !pinned) {
            delay(HIDE_AFTER_MS)
            controls = false
        }
    }
    LaunchedEffect(pinned) { if (pinned) controls = true }
    LaunchedEffect(controls, focusBar, isRadio) {
        when {
            !controls -> rootFocus.tryFocus()
            focusBar -> if (!barFocus.tryFocus()) playFocus.tryFocus()
            else -> playFocus.tryFocus()
        }
    }

    fun close() {
        // التلاوة والإذاعة تكملان مع التصفح
        vm.closeOverlay()
    }
    fun back() {
        if (controls && !pinned && state.isPlaying) controls = false else close()
    }
    BackHandler { back() }

    fun onKey(e: KeyEvent): Boolean {
        if (e.isDown) activity++
        val code = e.nativeKeyEvent.keyCode
        when (e.key) {
            // Compose ينقل التركيز من الزر إلى الشاشة عند الرجوع ويستهلك الضغطة، فنعالجها هنا أولًا
            Key.Back, Key.Escape -> {
                if (!e.isDown) back()
                return true
            }
            Key.ChannelUp, Key.PageUp -> {
                if (e.isDown) player.next()
                return true
            }
            Key.ChannelDown, Key.PageDown -> {
                if (e.isDown) player.previous()
                return true
            }
            Key.Info, Key.Menu -> {
                if (e.isDown && !pinned) {
                    focusBar = false
                    controls = !controls
                }
                return true
            }
        }
        if (code in NativeKeyEvent.KEYCODE_0..NativeKeyEvent.KEYCODE_9 && kind == MediaKind.Telawa) {
            if (e.isDown) {
                player.seekToTenth(code - NativeKeyEvent.KEYCODE_0)
                focusBar = true
                controls = true
            }
            return true
        }
        if (controls) return false

        // الأدوات مخفية: الأزرار تتحكم مباشرة
        when {
            // عند رفع الزر، حتى لا تصل الضغطة نفسها إلى زر التشغيل بعد ظهوره
            e.isOk -> if (!e.isDown) {
                player.toggle()
                focusBar = false
                controls = true
            }
            e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> if (e.isDown) {
                seekWithKey(player, e)
                focusBar = true
                controls = true
            }
            e.key == Key.DirectionUp || e.key == Key.DirectionDown -> if (e.isDown) {
                focusBar = false
                controls = true
            }
            else -> return false
        }
        return true
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .onPreviewKeyEvent(::onKey)
            .focusable()
    ) {
        if (isRadio) RadioPlayer(state, player, playFocus) else VideoSurface(media, Modifier.fillMaxSize())

        if (!isRadio && (state.isBuffering || !state.hasMedia) && state.error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(56.dp), color = NColors.Gold)
        }

        if (controls && !isRadio) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.92f))))
                    .padding(start = 48.dp, end = 48.dp, top = 56.dp, bottom = 30.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.title,
                            color = NColors.Text,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(state.subtitle, color = NColors.Gold, fontSize = 16.sp, maxLines = 1)
                    }
                    if (state.count > 1) {
                        Text("${state.index + 1} من ${state.count}", color = NColors.Muted, fontSize = 14.sp)
                    }
                }
                state.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = NColors.Red, fontSize = 16.sp)
                }
                Spacer(Modifier.height(12.dp))
                // الزمن والأزرار من اليسار لليمين كما في كل المشغّلات: يمين = تقديم
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    if (kind == MediaKind.Telawa) {
                        SeekBar(state, player, Modifier.focusRequester(barFocus))
                        Spacer(Modifier.height(14.dp))
                    }
                    ControlButtons(state, player, playFocus)
                }
            }
        }

        // الإغلاق وحده في الزاوية اليمنى العليا، بعيدًا عن أزرار التشغيل
        if (controls) {
            TvIconButton(
                R.drawable.ic_close,
                "إيقاف وإغلاق",
                {
                    player.stop()
                    vm.closeOverlay()
                },
                Modifier.align(Alignment.TopStart).padding(start = 40.dp, top = 32.dp),
                size = 48.dp
            )
        }
    }
}

/** كل ضغطة 10 ثوانٍ، والضغط المطوّل يتسارع إلى 30 ثم 60 ثانية. */
private fun seekWithKey(player: TvPlayer, e: KeyEvent) {
    val repeat = e.nativeKeyEvent.repeatCount
    if (repeat % 4 != 0) return
    val step = when {
        repeat < 12 -> TvPlayer.SEEK_STEP_MS
        repeat < 40 -> 30_000L
        else -> 60_000L
    }
    player.seekBy(if (e.key == Key.DirectionRight) step else -step)
}

@Composable
private fun SeekBar(state: PlayerUi, player: TvPlayer, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val fraction =
        if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatTime(state.positionMs), color = NColors.Text, fontSize = 14.sp)
        Spacer(Modifier.width(14.dp))
        Box(
            modifier
                .weight(1f)
                .height(24.dp)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { e ->
                    when {
                        e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> {
                            if (e.isDown) seekWithKey(player, e)
                            true
                        }
                        e.isOk -> {
                            if (!e.isDown) player.toggle()
                            true
                        }
                        else -> false
                    }
                }
                .focusable(),
            contentAlignment = Alignment.CenterStart
        ) {
            val h = if (focused) 10.dp else 5.dp
            Box(
                Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(5.dp))
                    .background(Color.White.copy(alpha = 0.25f))
            )
            Box(
                Modifier.fillMaxWidth(fraction).height(h).clip(RoundedCornerShape(5.dp))
                    .background(NColors.Gold)
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            if (state.durationMs > 0) formatTime(state.durationMs) else "--:--",
            color = NColors.Muted,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun ControlButtons(state: PlayerUi, player: TvPlayer, playFocus: FocusRequester) {
    val telawa = state.kind == MediaKind.Telawa
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (telawa) {
            TvIconButton(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                "التكرار",
                player::cycleRepeat,
                active = state.repeatMode != Player.REPEAT_MODE_OFF
            )
        }
        if (state.count > 1) TvIconButton(R.drawable.ic_previous, "السابق", player::previous)
        if (telawa) {
            TvIconButton(R.drawable.ic_rewind, "ترجيع 10 ثوانٍ", { player.seekBy(-TvPlayer.SEEK_STEP_MS) })
        }
        PlayButton(state, player, playFocus)
        if (telawa) {
            TvIconButton(R.drawable.ic_forward, "تقديم 10 ثوانٍ", { player.seekBy(TvPlayer.SEEK_STEP_MS) })
        }
        if (state.count > 1) TvIconButton(R.drawable.ic_next, "التالي", player::next)
        if (telawa) {
            TvIconButton(
                0,
                "سرعة التشغيل",
                player::cycleSpeed,
                active = state.speed != 1f,
                text = "${state.speed.toString().removeSuffix(".0")}×"
            )
        }
    }
}

@Composable
private fun PlayButton(state: PlayerUi, player: TvPlayer, focus: FocusRequester) {
    val playing = state.wantsToPlay && state.error == null
    TvIconButton(
        if (playing) R.drawable.ic_pause else R.drawable.ic_play,
        if (playing) "إيقاف مؤقت" else "تشغيل",
        { if (state.error != null) player.retry() else player.toggle() },
        Modifier.focusRequester(focus),
        size = 72.dp,
        active = true
    )
}

/** الإذاعة: الشعار والاسم والحالة وزر التشغيل في عمود واحد وسط الشاشة. */
@Composable
private fun RadioPlayer(state: PlayerUi, player: TvPlayer, playFocus: FocusRequester) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NColors.SurfaceHigh, NColors.Background))),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        StationLogo(state.artworkUrl, 190.dp)
        Spacer(Modifier.height(24.dp))
        Text(state.title, color = NColors.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(8.dp))
        // ارتفاع ثابت حتى لا تتحرك العناصر عند تغيّر الحالة
        Row(Modifier.height(36.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                state.error != null -> Text(state.error, color = NColors.Red, fontSize = 16.sp)
                state.isPlaying -> {
                    AnimatedLiveIcon(34.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("بث مباشر", color = NColors.Red, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                state.wantsToPlay || !state.hasMedia -> Text("جارٍ الاتصال…", color = NColors.Muted, fontSize = 16.sp)
                else -> Text("متوقف مؤقتًا", color = NColors.Muted, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.height(26.dp))
        PlayButton(state, player, playFocus)
    }
}

/** سطح الفيديو فقط؛ أدوات التحكم كلها من تصميمنا للريموت. */
@OptIn(UnstableApi::class)
@Composable
private fun VideoSurface(player: Player?, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(AndroidColor.BLACK)
                setBackgroundColor(AndroidColor.BLACK)
                isFocusable = false
                descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
        },
        update = { if (it.player !== player) it.player = player },
        onRelease = { it.player = null }
    )
}

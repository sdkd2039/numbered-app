package com.sutstudio.numberedtv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.PulsePost
import com.sutstudio.numberedtv.R

private val urlRegex = Regex("""(https?://[^\s]+|www\.[^\s]+)""")

private fun firstLink(text: String): String? =
    urlRegex.find(text)?.value?.trimEnd('.', ',', '،', ')')
        ?.let { if (it.startsWith("www.")) "https://$it" else it }

@Composable
fun PulseScreen(vm: TvViewModel, listState: LazyListState) {
    val section by vm.pulse.collectAsStateWithLifecycle()
    val memory = vm.focusMemory.getValue(Tab.Pulse)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(CardGap)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScreenTitle("منشورات العدة", Modifier.weight(1f))
                TvButton(
                    if (section.loading) "جارٍ التحديث" else "تحديث",
                    { vm.refreshPulse() },
                    icon = R.drawable.ic_refresh
                )
            }
        }
        when {
            section.items.isEmpty() && section.loading -> item { Box(Modifier.height(260.dp)) { Loading() } }
            section.items.isEmpty() -> item {
                Box(Modifier.height(280.dp)) {
                    EmptyState(section.error ?: "لا توجد منشورات حاليًا") { vm.refreshPulse() }
                }
            }
            else -> items(section.items.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                    row.forEach { post ->
                        PostCard(post, Modifier.weight(1f).remembersFocus(memory, post.number)) {
                            vm.open(Overlay.Post(post.number))
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PostCard(post: PulsePost, modifier: Modifier, onClick: () -> Unit) {
    TvSurface(
        onClick = onClick,
        modifier = modifier.height(208.dp),
        shape = RoundedCornerShape(20.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Column(Modifier.fillMaxSize()) {
            val hasText = post.title.isNotBlank() || post.text.isNotBlank()
            post.image?.let {
                AsyncImage(
                    it,
                    "صورة المنشور",
                    if (hasText) Modifier.fillMaxWidth().height(118.dp) else Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            if (hasText) Column(Modifier.padding(14.dp)) {
                if (post.title.isNotBlank()) {
                    Text(
                        post.title,
                        color = NColors.Gold,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    post.text,
                    color = NColors.Text,
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    maxLines = if (post.image != null) 2 else 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** المنشور كاملًا. يسار/يمين للتنقل بين المنشورات، أسفل للتمرير، موافق لتكبير الصورة. */
@Composable
fun PostScreen(vm: TvViewModel, number: Int, onQr: (QrContent) -> Unit) {
    val section by vm.pulse.collectAsStateWithLifecycle()
    val posts = section.items
    var current by remember(number) { mutableIntStateOf(number) }
    var zoom by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val scroll = remember(current) { ScrollState(0) }
    LaunchedEffect(Unit) { focus.tryFocus() }

    val index = posts.indexOfFirst { it.number == current }
    val post = posts.getOrNull(index)
    if (post == null) {
        EmptyState("المنشور غير متاح")
        return
    }

    fun go(step: Int) {
        posts.getOrNull(index + step)?.let {
            current = it.number
            vm.focusMemory.getValue(Tab.Pulse).key = it.number
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp)) {
        TvSurface(
            onClick = { if (post.image != null) zoom = true },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .focusRequester(focus)
                .onPreviewKeyEvent { e ->
                    when (e.key) {
                        Key.DirectionLeft, Key.ChannelUp, Key.PageDown -> {
                            if (e.isDown) go(1)
                            true
                        }
                        Key.DirectionRight, Key.ChannelDown, Key.PageUp -> {
                            if (e.isDown) go(-1)
                            true
                        }
                        else -> scrollTextWithKey(e, scroll, scope)
                    }
                },
            shape = RoundedCornerShape(24.dp),
            focusedContainer = NColors.Surface,
            focusScale = 1f
        ) {
            Row(Modifier.fillMaxSize().padding(24.dp)) {
                if (post.title.isNotBlank() || post.text.isNotBlank()) {
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(scroll)) {
                        if (post.title.isNotBlank()) {
                            ScreenTitle(post.title)
                            Spacer(Modifier.height(12.dp))
                        }
                        Text(post.text, color = NColors.Text, fontSize = 20.sp, lineHeight = 36.sp)
                    }
                    if (post.image != null) Spacer(Modifier.width(24.dp))
                }
                post.image?.let {
                    AsyncImage(
                        it,
                        "صورة المنشور",
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)),
                        contentScale = ContentScale.Fit
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TvButton("السابق", { go(-1) }, icon = R.drawable.ic_chevron_right)
            TvButton("التالي", { go(1) }, icon = R.drawable.ic_chevron_left)
            if (post.image != null) TvButton("تكبير الصورة", { zoom = true }, icon = R.drawable.ic_search)
            TvButton(
                "المنشور على الجوال",
                {
                    onQr(
                        QrContent(
                            post.title.ifBlank { "منشور ${post.number}" },
                            "صوّر الرمز بجوالك لفتح المنشور ومشاركته",
                            Config.pulsePostUrl(post.number)
                        )
                    )
                },
                icon = R.drawable.ic_qr
            )
            firstLink(post.text)?.let { link ->
                TvButton(
                    "فتح الرابط بالجوال",
                    { onQr(QrContent("رابط المنشور", "صوّر الرمز بجوالك لفتح الرابط", link)) },
                    icon = R.drawable.ic_qr
                )
            }
        }
    }

    if (zoom && post.image != null) ImageZoom(post.image.orEmpty()) { zoom = false }
}

/** الصورة بملء الشاشة: موافق يكبّر (1× ← 2× ← 3×)، والأسهم تحرّك الصورة المكبّرة. */
@Composable
private fun ImageZoom(url: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val focus = remember { FocusRequester() }
        var size by remember { mutableStateOf(IntSize.Zero) }
        var level by remember { mutableIntStateOf(1) }
        var x by remember { mutableFloatStateOf(0f) }
        var y by remember { mutableFloatStateOf(0f) }
        val scale by animateFloatAsState(level.toFloat(), label = "zoom")
        val tx by animateFloatAsState(x, label = "x")
        val ty by animateFloatAsState(y, label = "y")
        LaunchedEffect(Unit) { focus.tryFocus() }

        fun pan(dx: Int, dy: Int) {
            val maxX = size.width * (level - 1) / 2f
            val maxY = size.height * (level - 1) / 2f
            x = (x + dx * size.width * 0.25f).coerceIn(-maxX, maxX)
            y = (y + dy * size.height * 0.25f).coerceIn(-maxY, maxY)
        }

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { size = it }
                .focusRequester(focus)
                .onPreviewKeyEvent { e ->
                    when {
                        e.isOk -> {
                            if (!e.isDown) {
                                level = level % 3 + 1
                                pan(0, 0)
                            }
                            true
                        }
                        e.key == Key.DirectionLeft -> { if (e.isDown) pan(1, 0); true }
                        e.key == Key.DirectionRight -> { if (e.isDown) pan(-1, 0); true }
                        e.key == Key.DirectionUp -> { if (e.isDown) pan(0, 1); true }
                        e.key == Key.DirectionDown -> { if (e.isDown) pan(0, -1); true }
                        else -> false
                    }
                }
                .focusable(),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                url,
                "صورة المنشور",
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = tx
                    translationY = ty
                },
                contentScale = ContentScale.Fit
            )
            Text(
                "موافق: تكبير ${level}×   ·   الأسهم: تحريك   ·   رجوع: إغلاق",
                Modifier.align(Alignment.BottomCenter).padding(24.dp),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp
            )
        }
    }
}

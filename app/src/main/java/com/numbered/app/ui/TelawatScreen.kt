package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.Section
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedapp.player.PlayItem
import com.sutstudio.numberedapp.player.PlayerConnection
import com.sutstudio.numberedapp.player.PlayerUi

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelawatScreen(
    section: Section<Telawa>,
    playerState: PlayerUi,
    player: PlayerConnection,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onDownload: (Telawa) -> Unit
) {
    var query by rememberSaveable { mutableStateOf("") }
    val mediaPlayer by player.player.collectAsStateWithLifecycle()
    // نتذكر شكل كل فيديو بعد تشغيله (طولي 9:16 أو عرضي 16:9…)
    val fullscreen = LocalFullscreen.current
    val aspects = remember { mutableStateMapOf<String, Float>() }
    LaunchedEffect(playerState.mediaId, playerState.videoAspect) {
        val id = playerState.mediaId
        if (id != null && playerState.videoAspect > 0f) aspects[id] = playerState.videoAspect
        if (playerState.videoAspect > 0f) fullscreen.videoAspect = playerState.videoAspect
    }
    val q = normalizeArabic(query)
    val shown = if (q.isEmpty()) section.items else section.items.filter {
        normalizeArabic(it.title).contains(q) || normalizeArabic(it.reader).contains(q)
    }

    PullToRefreshBox(
        isRefreshing = section.loading && section.items.isNotEmpty(),
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("ابحث عن قارئ أو سورة") },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton(onClick = { query = "" }) { Icon(painterResource(R.drawable.ic_close), "مسح") } }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NColors.Gold,
                        unfocusedBorderColor = NColors.Border,
                        focusedContainerColor = NColors.Surface,
                        unfocusedContainerColor = NColors.Surface
                    )
                )
            }

            when {
                section.items.isEmpty() && section.loading -> item {
                    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = NColors.Gold)
                    }
                }
                section.items.isEmpty() -> item {
                    EmptyState(section.error ?: "لا توجد تلاوات متاحة حاليًا", onRetry = onRefresh)
                }
                shown.isEmpty() -> item { EmptyState("لا توجد نتائج لـ «$query»") }
                else -> items(shown, key = { it.id }) { t ->
                    TelawaCard(
                        telawa = t,
                        playerState = playerState,
                        player = mediaPlayer,
                        aspect = aspects[t.id] ?: (16f / 9f),
                        fullscreen = fullscreen,
                        onPlay = {
                            player.playOrToggle(PlayItem(t.id, t.title, t.reader, t.url, isLive = false))
                        },
                        onDownload = { onDownload(t) }
                    )
                }
            }
            item { BottomSpacer() }
        }
    }
}

@Composable
private fun TelawaCard(
    telawa: Telawa,
    playerState: PlayerUi,
    player: Player?,
    aspect: Float,
    fullscreen: FullscreenController,
    onPlay: () -> Unit,
    onDownload: () -> Unit
) {
    val isCurrent = playerState.mediaId == telawa.id
    NCard(highlighted = isCurrent) {
        // التلاوة المرئية: الفيديو نفسه داخل البطاقة، مثل الموقع
        // إطار الفيديو يأخذ شكل الفيديو نفسه: طولي للطولي وعرضي للعرضي
        val frameAspect by animateFloatAsState(aspect.coerceIn(9f / 16f, 2.4f), label = "aspect")
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(frameAspect)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (isCurrent) {
                VideoSurface(
                    player = player,
                    attached = !fullscreen.videoFullscreen,
                    onFullscreen = fullscreen::toggleVideo,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(NColors.SurfaceHigh, Color.Black))
                        )
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(NColors.Gold),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_play),
                            "تشغيل",
                            tint = NColors.Background,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.size(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    telawa.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = NColors.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (telawa.reader.isNotBlank()) {
                    Text(telawa.reader, color = NColors.Gold, style = MaterialTheme.typography.bodyMedium)
                }
            }
            IconButton(onClick = onDownload) {
                Icon(painterResource(R.drawable.ic_download), "تحميل", tint = NColors.Gold)
            }
        }
    }
}

/** شريط التقدم: يمكن سحبه للتنقل داخل التلاوة. */
@Composable
fun SeekBar(state: PlayerUi, onSeekTo: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(1)
    val progress = if (dragging) dragValue else (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Column {
        Slider(
            value = progress,
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = {
                onSeekTo((dragValue * duration).toLong())
                dragging = false
            },
            enabled = state.durationMs > 0,
            colors = SliderDefaults.colors(
                thumbColor = NColors.Gold,
                activeTrackColor = NColors.Gold,
                inactiveTrackColor = NColors.SurfaceHigh
            )
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime((progress * duration).toLong()), color = NColors.Muted, style = MaterialTheme.typography.labelSmall)
            Text(
                if (state.durationMs > 0) formatTime(state.durationMs) else "--:--",
                color = NColors.Muted,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

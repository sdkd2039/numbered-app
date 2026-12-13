package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                        onPlay = {
                            player.playOrToggle(PlayItem(t.id, t.title, t.reader, t.url, isLive = false))
                        },
                        onSeekBy = player::seekBy,
                        onSeekTo = player::seekTo,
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
    onPlay: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onDownload: () -> Unit
) {
    val isCurrent = playerState.mediaId == telawa.id
    val playing = isCurrent && playerState.isPlaying
    NCard(highlighted = isCurrent) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(
                onClick = onPlay,
                modifier = Modifier.size(54.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = NColors.Gold, contentColor = NColors.Background)
            ) {
                if (isCurrent && playerState.isBuffering) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = NColors.Background, strokeWidth = 2.dp)
                } else {
                    Icon(
                        painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                        if (playing) "إيقاف مؤقت" else "تشغيل"
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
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
                Icon(painterResource(R.drawable.ic_download), "تحميل", tint = NColors.Muted)
            }
        }

        if (isCurrent) {
            Spacer(Modifier.size(10.dp))
            SeekBar(playerState, onSeekTo)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onSeekBy(-10_000) }) {
                    Icon(painterResource(R.drawable.ic_forward), "رجوع 10 ثواني", tint = NColors.Gold)
                }
                Text("10 ث", color = NColors.Muted, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(32.dp))
                Text("10 ث", color = NColors.Muted, style = MaterialTheme.typography.labelSmall)
                IconButton(onClick = { onSeekBy(10_000) }) {
                    Icon(painterResource(R.drawable.ic_rewind), "تقديم 10 ثواني", tint = NColors.Gold)
                }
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

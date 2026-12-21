package com.sutstudio.numberedtv.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.data.LiveChannel
import com.sutstudio.numberedapp.data.RadioStation
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.player.MediaKind
import com.sutstudio.numberedtv.player.PlayerUi

@Composable
fun LiveScreen(
    vm: TvViewModel,
    playerState: PlayerUi,
    listState: LazyListState,
    onYouTube: (List<LiveChannel>, Int) -> Unit
) {
    val lineup by vm.live.collectAsStateWithLifecycle()
    val memory = vm.focusMemory.getValue(Tab.Live)

    fun watch(ch: LiveChannel) {
        // رابط القناة كما هو في ورقة «بث مباشر»، بلا روابط بديلة داخل التطبيق
        vm.player.pause()
        onYouTube(lineup.channels, lineup.channels.indexOf(ch))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(CardGap)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedLiveIcon(36.dp)
                Spacer(Modifier.width(10.dp))
                ScreenTitle("البث المباشر")
            }
        }
        if (lineup.radios.isNotEmpty()) {
            item { Text("الإذاعات", color = NColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            items(lineup.radios.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                    row.forEach { s ->
                        RadioCard(
                            s,
                            playerState,
                            Modifier.weight(1f).remembersFocus(memory, "radio:" + s.url)
                        ) { vm.playRadio(s) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (lineup.channels.isNotEmpty()) {
            item { Text("القنوات", color = NColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            items(lineup.channels.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                    row.forEach { ch ->
                        ChannelCard(ch, Modifier.weight(1f).remembersFocus(memory, "ch:" + ch.name)) { watch(ch) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ChannelCard(ch: LiveChannel, modifier: Modifier, onClick: () -> Unit) {
    TvSurface(onClick, modifier.height(200.dp), shape = RoundedCornerShape(20.dp)) {
        Column {
            Box(
                Modifier.fillMaxWidth().weight(1f).background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (ch.videoId.isNotBlank()) {
                    AsyncImage(
                        "https://i.ytimg.com/vi/${ch.videoId}/hqdefault_live.jpg",
                        ch.name,
                        Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    StationLogo(ch.image, 92.dp)
                }
            }
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                StationLogo(ch.image, 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    ch.name,
                    Modifier.weight(1f),
                    color = NColors.Text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LiveBadge()
            }
        }
    }
}

/** موافق = تشغيل/إيقاف في مكانها، فتستمر الإذاعة أثناء تصفح باقي الأقسام. */
@Composable
private fun RadioCard(s: RadioStation, state: PlayerUi, modifier: Modifier, onClick: () -> Unit) {
    val current = state.mediaId == MediaKind.Radio.prefix + s.url
    TvSurface(
        onClick,
        modifier.height(92.dp),
        selected = current,
        contentAlignment = Alignment.CenterStart
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(s.logo.ifBlank { null }, null, Modifier.size(56.dp), contentScale = ContentScale.Fit)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    s.name,
                    color = NColors.Text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (current && state.error != null) {
                    Text("تعذر التشغيل، اضغط للمحاولة", color = NColors.Red, fontSize = 12.sp)
                } else {
                    LiveBadge()
                }
            }
            if (current && state.isBuffering && state.wantsToPlay) {
                CircularProgressIndicator(Modifier.size(28.dp), color = NColors.Gold, strokeWidth = 3.dp)
            } else {
                Icon(
                    painterResource(if (current && state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    if (current && state.isPlaying) "إيقاف" else "تشغيل",
                    Modifier.size(34.dp),
                    tint = NColors.Gold
                )
            }
        }
    }
}

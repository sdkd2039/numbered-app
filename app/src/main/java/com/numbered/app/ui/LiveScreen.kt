package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.player.PlayItem
import com.sutstudio.numberedapp.player.PlayerConnection
import com.sutstudio.numberedapp.player.PlayerUi

@Composable
fun LiveScreen(playerState: PlayerUi, player: PlayerConnection, listState: LazyListState) {
    val context = LocalContext.current
    var radioIndex by rememberSaveable { mutableIntStateOf(0) }
    val station = Config.radios[radioIndex]
    val radioId = "radio:$radioIndex"
    val isCurrent = playerState.mediaId == radioId
    val playing = isCurrent && playerState.isPlaying

    fun playStation(index: Int) {
        val s = Config.radios[index]
        player.playOrToggle(PlayItem("radio:$index", s.name, "بث مباشر", s.url, isLive = true, artworkUrl = s.logo))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionTitle("الإذاعات") }
        item {
            NCard(highlighted = isCurrent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val wasPlaying = playerState.isPlaying && playerState.mediaId?.startsWith("radio:") == true
                        radioIndex = (radioIndex - 1 + Config.radios.size) % Config.radios.size
                        if (wasPlaying) playStation(radioIndex)
                    }) { Icon(painterResource(R.drawable.ic_chevron_right), "الإذاعة السابقة", tint = NColors.Gold) }

                    AsyncImage(
                        model = station.logo,
                        contentDescription = null,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(NColors.SurfaceHigh)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(station.name, style = MaterialTheme.typography.titleMedium, color = NColors.Text)
                        LiveBadge()
                    }

                    IconButton(onClick = {
                        val wasPlaying = playerState.isPlaying && playerState.mediaId?.startsWith("radio:") == true
                        radioIndex = (radioIndex + 1) % Config.radios.size
                        if (wasPlaying) playStation(radioIndex)
                    }) { Icon(painterResource(R.drawable.ic_chevron_left), "الإذاعة التالية", tint = NColors.Gold) }
                }
                Spacer(Modifier.size(14.dp))
                FilledIconButton(
                    onClick = { playStation(radioIndex) },
                    modifier = Modifier.size(64.dp).align(Alignment.CenterHorizontally),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = NColors.Gold, contentColor = NColors.Background)
                ) {
                    if (isCurrent && playerState.isBuffering) {
                        CircularProgressIndicator(Modifier.size(26.dp), color = NColors.Background, strokeWidth = 2.dp)
                    } else {
                        Icon(
                            painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
                            if (playing) "إيقاف" else "تشغيل",
                            Modifier.size(30.dp)
                        )
                    }
                }
                if (isCurrent && playerState.error != null) {
                    Text(
                        playerState.error,
                        color = NColors.Red,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
                    )
                }
            }
        }

        item { SectionTitle("القنوات") }
        items(Config.channels, key = { it.channelId }) { ch ->
            NCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ch.name, style = MaterialTheme.typography.titleMedium, color = NColors.Text, modifier = Modifier.weight(1f))
                    LiveBadge()
                }
                Spacer(Modifier.size(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                        .clickable {
                            // يفتح البث الحالي للقناة في يوتيوب (يتحدّث تلقائيًا لو تغيّر رابط البث)
                            openUrl(context, "https://www.youtube.com/channel/${ch.channelId}/live")
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = "https://i.ytimg.com/vi/${ch.videoId}/hqdefault_live.jpg",
                        contentDescription = ch.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(NColors.Red.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(painterResource(R.drawable.ic_play), "مشاهدة", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
                Text(
                    "يفتح البث في يوتيوب",
                    color = NColors.Muted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)
                )
            }
        }
        item { BottomSpacer() }
    }
}

@Composable
private fun LiveBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(NColors.Red))
        Spacer(Modifier.width(6.dp))
        Text("مباشر", color = NColors.Red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
    }
}

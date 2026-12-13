package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.background
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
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
import com.sutstudio.numberedapp.data.LiveChannel
import com.sutstudio.numberedapp.data.LiveLineup
import com.sutstudio.numberedapp.player.PlayItem
import com.sutstudio.numberedapp.player.PlayerConnection
import com.sutstudio.numberedapp.player.PlayerUi

@Composable
fun LiveScreen(
    playerState: PlayerUi,
    player: PlayerConnection,
    listState: LazyListState,
    lineup: LiveLineup,
    onWatch: (LiveChannel) -> Unit
) {
    val fullscreen = LocalFullscreen.current
    val radios = lineup.radios
    var radioIndex by rememberSaveable { mutableIntStateOf(0) }
    if (radios.isNotEmpty() && radioIndex >= radios.size) radioIndex = 0
    val station = radios.getOrNull(radioIndex)
    val isCurrent = station != null && playerState.mediaId == "radio:${station.url}"
    val playing = isCurrent && playerState.isPlaying

    fun playStation(index: Int) {
        val s = radios.getOrNull(index) ?: return
        player.playOrToggle(
            PlayItem("radio:${s.url}", s.name, "بث مباشر", s.url, isLive = true, artworkUrl = s.logo.ifBlank { null })
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // رأس القسم: أيقونة البث تتحرك بهدوء
        item {
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedLiveIcon(72.dp)
                Spacer(Modifier.height(6.dp))
                Text("البث المباشر", style = MaterialTheme.typography.titleLarge, color = NColors.Text)
            }
        }
        if (station != null) item { SectionTitle("الإذاعات") }
        if (station != null) item {
            NCard(highlighted = isCurrent) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        val wasPlaying = playerState.isPlaying && playerState.mediaId?.startsWith("radio:") == true
                        radioIndex = (radioIndex - 1 + radios.size) % radios.size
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
                        radioIndex = (radioIndex + 1) % radios.size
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

        if (lineup.channels.isNotEmpty()) item { SectionTitle("القنوات") }
        items(lineup.channels, key = { it.name + "|" + (it.pageUrl ?: it.videoId) }) { ch ->
            ChannelCard(ch, onWatch = { onWatch(ch) })
        }
        item { BottomSpacer() }
    }
}

@Composable
private fun LiveBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LiveDot(14.dp)
        Spacer(Modifier.width(4.dp))
        Text("مباشر", color = NColors.Red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
    }
}

/** شعار القناة كاملًا داخل إطار دائري أنيق (بدون قص). */
@Composable
fun ChannelLogo(image: String?, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(NColors.Background)
            .border(1.5.dp, NColors.Gold.copy(alpha = 0.55f), CircleShape)
            .padding(size / 7),
        contentAlignment = Alignment.Center
    ) {
        if (image != null) {
            AsyncImage(
                model = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(painterResource(R.drawable.ic_nav_live), null, tint = NColors.Gold)
        }
    }
}

/**
 * بطاقة القناة: الشعار والاسم وحالة البث، وتحتها صورة البث الحالي.
 * الضغط يفتح المشغّل بملء العرض.
 */
@Composable
private fun ChannelCard(ch: LiveChannel, onWatch: () -> Unit) {
    NCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ChannelLogo(ch.image, 52.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    ch.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = NColors.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                LiveBadge()
            }
        }
        Spacer(Modifier.size(14.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(NColors.Background)
                .clickable(onClick = onWatch),
            contentAlignment = Alignment.Center
        ) {
            if (ch.videoId.isNotBlank()) {
                AsyncImage(
                    model = "https://i.ytimg.com/vi/${ch.videoId}/hqdefault_live.jpg",
                    contentDescription = ch.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                ChannelLogo(ch.image, 96.dp)
            }
            // تدرّج خفيف ليظهر زر التشغيل بوضوح
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
            )
            Box(
                Modifier.size(66.dp).clip(CircleShape).background(NColors.Gold),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_play), "مشاهدة البث", tint = NColors.Background, modifier = Modifier.size(36.dp))
            }
            Text(
                "مشاهدة البث",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
            )
        }
    }
}

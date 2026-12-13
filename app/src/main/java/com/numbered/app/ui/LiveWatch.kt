package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.LiveChannel

/**
 * مشغّل البث المباشر بعرض الشاشة.
 * المشغّل هنا خارج القوائم وبدون قص للحواف، لأن الفيديو داخل WebView يظهر أسود
 * (صوت بدون صورة) إذا كان داخل قائمة متحركة أو إطار بحواف مقصوصة.
 */
@Composable
fun LiveWatch(channel: LiveChannel, fullscreen: FullscreenController, onClose: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_close), "إغلاق", tint = Color.White)
            }
            Spacer(Modifier.width(4.dp))
            ChannelLogo(channel.image, 40.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    channel.name,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(NColors.Red))
                    Spacer(Modifier.width(6.dp))
                    Text("مباشر الآن", color = NColors.Red, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            YouTubeLive(
                channel = channel,
                videoId = channel.videoId.ifBlank { null },
                fullscreen = fullscreen,
                autoplay = true,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
            )
        }

        Text(
            "فتح في يوتيوب",
            color = NColors.Muted,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 16.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    val url = if (channel.videoId.isNotBlank()) "https://www.youtube.com/watch?v=${channel.videoId}"
                    else channel.pageUrl ?: "https://www.youtube.com/channel/${channel.channelId}/live"
                    openUrl(context, url)
                }
                .padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

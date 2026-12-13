package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.PulsePost
import com.sutstudio.numberedapp.data.Section

private val urlRegex = Regex("""(https?://[^\s]+|www\.[^\s]+)""")

/** يحوّل الروابط داخل النص إلى روابط قابلة للضغط. */
private fun linkify(text: String): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in urlRegex.findAll(text)) {
        append(text.substring(last, m.range.first))
        val raw = m.value.trimEnd('.', ',', '،', ')')
        val url = if (raw.startsWith("www.")) "https://$raw" else raw
        withLink(
            LinkAnnotation.Url(
                url,
                TextLinkStyles(SpanStyle(color = NColors.Gold, textDecoration = TextDecoration.Underline))
            )
        ) { append(raw) }
        last = m.range.first + raw.length
    }
    append(text.substring(last))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PulseScreen(
    section: Section<PulsePost>,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onDownloadImage: (String) -> Unit
) {
    val context = LocalContext.current
    var zoomImage by remember { mutableStateOf<String?>(null) }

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
            item { SectionTitle("منشورات العدة") }
            when {
                section.items.isEmpty() && section.loading -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NColors.Gold)
                    }
                }
                section.items.isEmpty() ->
                    item { EmptyState(section.error ?: "لا توجد منشورات حاليًا", onRetry = onRefresh) }
                else -> items(section.items, key = { it.number }) { post ->
                    NCard {
                        if (post.title.isNotBlank()) {
                            Text(post.title, style = MaterialTheme.typography.titleMedium, color = NColors.Gold)
                            Spacer(Modifier.size(8.dp))
                        }
                        if (post.text.isNotBlank()) {
                            SelectionContainer {
                                Text(linkify(post.text), style = MaterialTheme.typography.bodyLarge, color = NColors.Text)
                            }
                        }
                        post.image?.let { img ->
                            Spacer(Modifier.size(12.dp))
                            // معاينة واضحة: لمسة واحدة تفتح العارض بملء الشاشة
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(NColors.Background)
                                    .clickable { zoomImage = img }
                            ) {
                                AsyncImage(
                                    model = img,
                                    contentDescription = "صورة المنشور",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 420.dp)
                                )
                                Box(
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(10.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("اضغط لعرض الصورة", color = Color.White, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        TextButton(
                            onClick = { shareText(context, Config.pulsePostUrl(post.number)) },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(painterResource(R.drawable.ic_share), null, Modifier.size(16.dp), tint = NColors.Muted)
                            Spacer(Modifier.size(6.dp))
                            Text("مشاركة المنشور", color = NColors.Muted)
                        }
                    }
                }
            }
            item { BottomSpacer() }
        }
    }

    zoomImage?.let { img ->
        ImageViewer(
            url = img,
            onDismiss = { zoomImage = null },
            onDownload = { onDownloadImage(img) },
            onShare = { shareText(context, img) }
        )
    }
}

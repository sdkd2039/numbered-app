package com.sutstudio.numberedtv.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sutstudio.numberedtv.Policy
import com.sutstudio.numberedtv.PolicyBlock
import com.sutstudio.numberedtv.PrivacyPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** العناوين يمينًا والنص يسارًا. أعلى/أسفل تتنقل بين الأقسام، والنص الطويل يتمرر أولًا. */
@Composable
fun PrivacyScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var policy by remember { mutableStateOf<Policy?>(null) }
    var selected by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        policy = withContext(Dispatchers.IO) { PrivacyPolicy.local(context) }
        val fresh = withContext(Dispatchers.IO) { PrivacyPolicy.fetch(context) }
        if (fresh != null && fresh != policy) policy = fresh
    }
    val p = policy
    LaunchedEffect(p != null) { if (p != null) first.tryFocus() }
    if (p == null) {
        Loading()
        return
    }
    val section = p.sections.firstOrNull { it.title == selected } ?: p.sections.first()
    val scroll = remember(section.title) { ScrollState(0) }

    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp)) {
        Column(Modifier.width(290.dp)) {
            ScreenTitle("سياسة الخصوصية")
            Text(p.updated, color = NColors.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(p.sections) { i, s ->
                    TvSurface(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(31.dp)
                            .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { if (it.isFocused) selected = s.title }
                            .onPreviewKeyEvent { scrollTextWithKey(it, scroll, scope) },
                        shape = RoundedCornerShape(10.dp),
                        container = Color.Transparent,
                        focusedContainer = NColors.Gold,
                        focusScale = 1f,
                        outlined = false,
                        contentAlignment = Alignment.CenterStart
                    ) { focused ->
                        val color = if (focused) NColors.Background else NColors.Muted
                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("%02d".format(Locale.US, i + 1), Modifier.width(26.dp), color = color, fontSize = 11.sp)
                            Text(s.title, color = color, fontSize = 13.5.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(30.dp))
        val shape = RoundedCornerShape(22.dp)
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(NColors.Surface, shape)
                .border(1.dp, NColors.Border, shape)
                .padding(30.dp)
        ) {
            Text(section.title, color = NColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.width(44.dp).height(3.dp).background(NColors.Gold, RoundedCornerShape(2.dp)))
            Spacer(Modifier.height(16.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) { Blocks(section.blocks) }
            if (scroll.canScrollForward) {
                Text("▼ اضغط أسفل لإكمال النص", color = NColors.Gold, fontSize = 13.sp)
            }
        }
    }
}

private val BodyColor = Color(0xFFCBD5E1)

@Composable
private fun Blocks(blocks: List<PolicyBlock>) {
    val contacts = blocks.filterIsInstance<PolicyBlock.Contact>()
    blocks.forEach { block ->
        when (block) {
            is PolicyBlock.Text -> {
                Text(block.text, color = BodyColor, fontSize = 16.sp, lineHeight = 29.sp)
                Spacer(Modifier.height(12.dp))
            }
            is PolicyBlock.Bullet -> {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(NColors.SurfaceHigh, RoundedCornerShape(10.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(7.dp).background(NColors.Gold, CircleShape))
                    Spacer(Modifier.width(11.dp))
                    Text(block.text, color = NColors.Text, fontSize = 15.sp)
                }
                Spacer(Modifier.height(8.dp))
            }
            // البطاقات في صف واحد، نرسمها عند أول بطاقة
            is PolicyBlock.Contact -> if (block == contacts.first()) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    contacts.forEach { c ->
                        Column(
                            Modifier
                                .weight(1f)
                                .background(NColors.SurfaceHigh, RoundedCornerShape(13.dp))
                                .padding(horizontal = 18.dp, vertical = 14.dp)
                        ) {
                            Text(c.label, color = NColors.Muted, fontSize = 12.5.sp)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                c.value,
                                color = NColors.Gold,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            is PolicyBlock.Note -> Text(block.text, color = NColors.Muted, fontSize = 12.5.sp)
        }
    }
}

package com.sutstudio.numberedtv.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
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
import com.sutstudio.numberedtv.PrivacyPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    Row(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 30.dp)) {
        Column(Modifier.width(300.dp)) {
            ScreenTitle("سياسة الخصوصية")
            Text(p.updated, color = NColors.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(p.sections) { s ->
                    TvSurface(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .then(if (s == p.sections.first()) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged { if (it.isFocused) selected = s.title }
                            .onPreviewKeyEvent { scrollTextWithKey(it, scroll, scope) },
                        shape = RoundedCornerShape(10.dp),
                        container = Color.Transparent,
                        focusedContainer = NColors.Gold,
                        focusScale = 1f,
                        contentAlignment = Alignment.CenterStart
                    ) { focused ->
                        Text(
                            s.title,
                            Modifier.padding(horizontal = 14.dp),
                            color = if (focused) NColors.Background else NColors.Text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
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
            Text(section.title, color = NColors.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                section.paragraphs.forEach {
                    Text(it, color = NColors.Text, fontSize = 18.sp, lineHeight = 33.sp)
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (scroll.canScrollForward) {
                Text("▼ اضغط أسفل لإكمال النص", color = NColors.Gold, fontSize = 13.sp)
            }
        }
    }
}

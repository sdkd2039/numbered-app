package com.sutstudio.numberedtv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.Dhikr
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.TvSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** أعلى/أسفل تمرر النص الطويل أولًا، وعند نهايته ينتقل التركيز للأزرار. */
fun scrollTextWithKey(e: KeyEvent, scroll: ScrollState, scope: CoroutineScope): Boolean {
    if (!e.isDown) return false
    val step = (scroll.viewportSize * 0.55f).coerceAtLeast(120f)
    return when {
        e.key == Key.DirectionDown && scroll.canScrollForward -> {
            scope.launch { scroll.animateScrollBy(step) }
            true
        }
        e.key == Key.DirectionUp && scroll.canScrollBackward -> {
            scope.launch { scroll.animateScrollBy(-step) }
            true
        }
        else -> false
    }
}

@Composable
fun DhikrScreen(vm: TvViewModel, onQr: (QrContent) -> Unit) {
    val section by vm.dhikr.collectAsStateWithLifecycle()
    val counts by vm.counter.counts.collectAsStateWithLifecycle()
    val category = vm.dhikrCategory
    val list = remember(section.items, category) { section.items.filter { it.category == category } }

    Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 48.dp, top = 36.dp, bottom = 30.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Config.dhikrCategories.forEach { c ->
                TvButton(c, { vm.dhikrCategory = c }, Modifier.width(120.dp), selected = c == category)
            }
        }
        Spacer(Modifier.height(20.dp))
        when {
            list.isEmpty() && section.loading -> Loading()
            list.isEmpty() -> EmptyState(section.error ?: "لا توجد أذكار مضافة حاليًا") { vm.refreshDhikr() }
            else -> key(category) { DhikrCard(vm, list, counts, category, onQr) }
        }
    }
}

/**
 * والتركيز على البطاقة: موافق = تسبيحة · يسار = التالي · يمين = السابق (ومن أول ذكر: القائمة)
 */
@Composable
private fun DhikrCard(
    vm: TvViewModel,
    list: List<Dhikr>,
    counts: Map<String, Int>,
    category: String,
    onQr: (QrContent) -> Unit
) {
    val scope = rememberCoroutineScope()
    // نبدأ من أول ذكر لم يكتمل
    var page by rememberSaveable {
        mutableIntStateOf(list.indexOfFirst { (counts[it.id] ?: 0) < it.target }.coerceAtLeast(0))
    }
    val index = page.coerceIn(0, list.size - 1)
    val dhikr = list[index]
    val count = counts[dhikr.id] ?: 0
    val done = count >= dhikr.target
    val scroll = remember(index) { ScrollState(0) }
    var advanceFrom by remember { mutableIntStateOf(-1) }

    LaunchedEffect(advanceFrom) {
        if (advanceFrom >= 0 && TvSettings.dhikrAutoAdvance) {
            delay(650)
            if (page == advanceFrom && page < list.size - 1) page++
            advanceFrom = -1
        }
    }

    fun onKey(e: KeyEvent): Boolean {
        when (e.key) {
            Key.DirectionLeft, Key.ChannelUp, Key.PageDown -> {
                if (e.isDown && index < list.size - 1) page = index + 1
                return true
            }
            Key.ChannelDown, Key.PageUp -> {
                if (e.isDown && index > 0) page = index - 1
                return true
            }
            Key.DirectionRight -> {
                if (index == 0) return false
                if (e.isDown) page = index - 1
                return true
            }
        }
        return scrollTextWithKey(e, scroll, scope)
    }

    Column(Modifier.fillMaxSize()) {
        TvSurface(
            onClick = {
                val next = vm.counter.increment(dhikr.id, dhikr.target)
                if (next >= dhikr.target) advanceFrom = index
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .remembersFocus(vm.focusMemory.getValue(Tab.Dhikr), TvViewModel.DHIKR_COUNTER)
                .onPreviewKeyEvent(::onKey),
            shape = RoundedCornerShape(24.dp),
            focusedContainer = NColors.Surface,
            focusScale = 1f
        ) { focused ->
            Row(Modifier.fillMaxSize().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "ذكر ${index + 1} من ${list.size}",
                        color = NColors.Muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
                        contentAlignment = Alignment.Center
                    ) {
                        val base = when {
                            dhikr.text.length < 120 -> 30
                            dhikr.text.length < 320 -> 25
                            else -> 21
                        }
                        val size = base * TvSettings.dhikrTextScale
                        Text(
                            dhikr.text,
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            color = NColors.Text,
                            fontSize = size.sp,
                            lineHeight = (size * 1.8f).sp,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (scroll.canScrollForward) {
                        Text("▼ اضغط أسفل لإكمال النص", color = NColors.Gold, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.width(22.dp))
                Counter(count, dhikr.target, done, focused)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            TvButton("السابق", { if (index > 0) page = index - 1 }, icon = R.drawable.ic_chevron_right)
            TvButton("التالي", { if (index < list.size - 1) page = index + 1 }, icon = R.drawable.ic_chevron_left)
            TvButton(
                "على الجوال",
                {
                    onQr(
                        QrContent("أذكار $category", "صوّر الرمز بجوالك لفتح قسم الذكر", PhoneLinks.DHIKR)
                    )
                },
                icon = R.drawable.ic_qr
            )
        }
    }
}

@Composable
private fun Counter(count: Int, target: Int, done: Boolean, focused: Boolean) {
    val progress by animateFloatAsState((count.toFloat() / target).coerceIn(0f, 1f), label = "progress")
    val color = if (done) NColors.Green else NColors.Gold
    Column(Modifier.width(130.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(104.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        if (done) listOf(Color(0xFF86EFAC), NColors.Green, Color(0xFF15803D))
                        else listOf(Color(0xFFE8CDA0), NColors.Gold, NColors.GoldDark)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(if (done) R.drawable.ic_check else R.drawable.ic_add),
                if (done) "تم" else "تسبيحة",
                Modifier.size(46.dp),
                tint = Color.Black
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("$count / $target", color = color, fontSize = 28.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(NColors.SurfaceHigh)
        ) {
            Box(Modifier.fillMaxWidth(progress).height(8.dp).background(color))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            if (done) "اكتمل" else if (focused) "اضغط موافق للتسبيح" else "",
            color = NColors.Muted,
            fontSize = 12.sp
        )
    }
}

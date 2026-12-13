package com.sutstudio.numberedapp.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.Dhikr
import com.sutstudio.numberedapp.data.DhikrCounter
import com.sutstudio.numberedapp.data.Section
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/** الصباح من الفجر تقريبًا إلى العصر، وبعده المساء. */
private fun defaultCategory(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return if (hour in 3..14) "الصباح" else "المساء"
}

@Composable
fun DhikrScreen(section: Section<Dhikr>, counts: Map<String, Int>, counter: DhikrCounter, onRetry: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(defaultCategory()) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        CategoryTabs(selected = category, onSelect = { category = it })
        Spacer(Modifier.height(12.dp))

        val list = section.items.filter { it.category == category }
        when {
            list.isEmpty() && section.loading ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NColors.Gold)
                }
            list.isEmpty() -> EmptyState(section.error ?: "لا توجد أذكار مضافة حاليًا", onRetry = onRetry)
            // مفتاح لكل فئة حتى تبدأ كل فئة من أول ذكر
            else -> key(category) { DhikrPager(list, counts, counter, category) }
        }
    }
}

@Composable
private fun CategoryTabs(selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(NColors.Surface, RoundedCornerShape(18.dp))
            .border(1.dp, NColors.Border, RoundedCornerShape(18.dp))
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Config.dhikrCategories.forEach { cat ->
            val active = cat == selected
            val bg by animateColorAsState(if (active) NColors.Gold else Color.Transparent, label = "tabBg")
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .clickable { onSelect(cat) }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    cat,
                    color = if (active) NColors.Background else NColors.Muted,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * نفس ترتيب بطاقة الموقع: «ذكر x من y» مع الأسهم، ثم النص، ثم شريط التقدم،
 * ثم العدد، ثم زر العداد، ثم المشاركة. التنقل بالسحب يمين ويسار مثل الآيفون.
 */
@Composable
private fun DhikrPager(list: List<Dhikr>, counts: Map<String, Int>, counter: DhikrCounter, category: String) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    // نبدأ من أول ذكر لم يكتمل بعد
    val firstUnfinished = list.indexOfFirst { (counts[it.id] ?: 0) < it.target }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = firstUnfinished) { list.size }
    var advanceFrom by remember { mutableStateOf(-1) }

    // بعد إكمال الذكر: ننتقل تلقائيًا للتالي
    LaunchedEffect(advanceFrom) {
        if (advanceFrom >= 0) {
            delay(650)
            if (pager.currentPage == advanceFrom && advanceFrom < list.size - 1) {
                pager.animateScrollToPage(advanceFrom + 1)
            }
            advanceFrom = -1
        }
    }

    val current = list[pager.currentPage.coerceIn(0, list.size - 1)]
    val currentCount = counts[current.id] ?: 0

    Column(
        Modifier
            .fillMaxSize()
            .padding(bottom = 12.dp)
            .background(NColors.Surface, RoundedCornerShape(24.dp))
            .border(
                1.dp,
                if (currentCount >= current.target) NColors.Green.copy(alpha = 0.6f) else NColors.Border,
                RoundedCornerShape(24.dp)
            )
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            NavArrow(R.drawable.ic_chevron_right, "الذكر السابق", enabled = pager.currentPage > 0) {
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            }
            Text(
                "ذكر ${pager.currentPage + 1} من ${list.size}",
                color = NColors.Muted,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            NavArrow(R.drawable.ic_chevron_left, "الذكر التالي", enabled = pager.currentPage < list.size - 1) {
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().weight(1f),
            key = { "$it-${list[it].id}" }
        ) { page ->
            val d = list[page]
            val count = counts[d.id] ?: 0
            DhikrPage(
                dhikr = d,
                count = count,
                onCount = {
                    val next = counter.increment(d.id, d.target)
                    if (next >= d.target && count < d.target) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        advanceFrom = page
                    } else {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                }
            )
        }

        HorizontalDivider(Modifier.padding(horizontal = 18.dp, vertical = 6.dp), color = NColors.Border)
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ActionChip(R.drawable.ic_share, "مشاركة", Modifier.weight(1f)) {
                shareText(
                    context,
                    "أذكار $category\n\n${current.text}\n\nعدد التكرار: ${current.target}\n\n🔗 ${Config.SITE_URL}"
                )
            }
            ActionChip(R.drawable.ic_refresh, "إعادة العد", Modifier.weight(1f), enabled = currentCount > 0) {
                counter.reset(current.id)
            }
        }
    }
}

@Composable
private fun NavArrow(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(NColors.SurfaceHigh)
            .border(1.dp, NColors.Border, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), label, tint = if (enabled) NColors.Gold else NColors.Muted.copy(alpha = 0.4f))
    }
}

@Composable
private fun ActionChip(icon: Int, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(NColors.Gold.copy(alpha = 0.08f))
            .border(1.dp, NColors.Gold.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val tint = if (enabled) NColors.Gold else NColors.Muted.copy(alpha = 0.5f)
        Icon(painterResource(icon), null, Modifier.size(16.dp), tint = tint)
        Spacer(Modifier.size(6.dp))
        Text(label, color = tint, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun DhikrPage(dhikr: Dhikr, count: Int, onCount: () -> Unit) {
    val done = count >= dhikr.target
    val progress by animateFloatAsState((count.toFloat() / dhikr.target).coerceIn(0f, 1f), label = "progress")

    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // النص الطويل يتمرر داخل البطاقة، والعداد يبقى ظاهرًا دائمًا
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
            Text(
                dhikr.text,
                color = NColors.Text,
                fontSize = 21.sp,
                lineHeight = 40.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
            color = if (done) NColors.Green else NColors.Gold,
            trackColor = NColors.SurfaceHigh,
            drawStopIndicator = {}
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "$count / ${dhikr.target}",
            color = if (done) NColors.Green else NColors.Gold,
            fontSize = 26.sp,
            fontWeight = FontWeight.Black
        )
        Spacer(Modifier.height(10.dp))
        CounterButton(done = done, onClick = onCount)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CounterButton(done: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, label = "press")
    val brush = if (done) {
        Brush.radialGradient(listOf(Color(0xFF86EFAC), NColors.Green, Color(0xFF15803D)))
    } else {
        Brush.radialGradient(listOf(Color(0xFFE8CDA0), NColors.Gold, NColors.GoldDark))
    }
    Box(
        Modifier
            .size(92.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(brush)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(if (done) R.drawable.ic_check else R.drawable.ic_add),
            if (done) "تم" else "تسبيحة",
            tint = Color.Black,
            modifier = Modifier.size(40.dp)
        )
    }
}

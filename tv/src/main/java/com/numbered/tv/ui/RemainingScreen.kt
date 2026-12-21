package com.sutstudio.numberedtv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.data.Occasion
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.channels.ChannelData
import kotlinx.coroutines.delay

private fun displayName(name: String): String = when {
    name.contains("رمضان") -> "شهر رمضان المبارك"
    name.contains("الفطر") -> "عيد الفطر المبارك"
    name.contains("الأضحى") || name.contains("الاضحى") -> "عيد الأضحى المبارك"
    name.contains("عشر") -> "عشر ذي الحجة"
    else -> name
}

/** صور بلا اسم مكتوب، فلا يتداخل مع العد التنازلي؛ الاسم نكتبه نحن. */
private fun poster(name: String): Int = when {
    name.contains("رمضان") -> R.drawable.occasion_ramadan
    name.contains("الفطر") -> R.drawable.occasion_eid_fitr
    name.contains("الأضحى") || name.contains("الاضحى") -> R.drawable.occasion_eid_adha
    name.contains("عشر") -> R.drawable.occasion_hajj
    else -> R.drawable.tv_banner
}

private fun hijriYear(o: Occasion): Int? = ChannelData.hijriYear(o.hijriDate)

/**
 * مناسبات السنة الهجرية الحالية فقط. بعد انتهاء آخرها (عيد الأضحى) تظهر مناسبات السنة التالية تلقائيًا.
 */
private fun currentYear(occasions: List<Occasion>, now: Long): List<Occasion> {
    val upcoming = occasions.filter { it.millis > now }.sortedBy { it.millis }
    val year = upcoming.firstOrNull()?.let(::hijriYear)
    return upcoming.filter { hijriYear(it) == year }
}

/** الوقت الحالي، يتحدث كل ثانية. تقرؤه خانات العدّاد وحدها فلا يُعاد رسم الصور معها. */
@Composable
private fun rememberNow(): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now.longValue = System.currentTimeMillis()
            delay(1000 - now.longValue % 1000)
        }
    }
    return now
}

@Composable
fun RemainingScreen(vm: TvViewModel, listState: LazyListState) {
    val occasions by vm.occasions.collectAsStateWithLifecycle()
    val memory = vm.focusMemory.getValue(Tab.Remaining)
    val now = rememberNow()
    val upcoming by remember(occasions) { derivedStateOf { currentYear(occasions, now.value) } }
    val year = upcoming.firstOrNull()?.let(::hijriYear)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(CardGap)
    ) {
        item { ScreenTitle(if (year != null) "العد التنازلي للعام $year هـ" else "العد التنازلي") }
        if (upcoming.isEmpty()) item {
            Box(Modifier.height(280.dp)) { EmptyState("لا توجد مواعيد قادمة مضافة حاليًا") }
        }
        items(upcoming.chunked(2)) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(CardGap)) {
                row.forEach { o ->
                    TvSurface(
                        onClick = { vm.open(Overlay.Countdown(o.millis)) },
                        modifier = Modifier.weight(1f).height(236.dp).remembersFocus(memory, o.millis),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column {
                            AsyncImage(
                                poster(o.name),
                                displayName(o.name),
                                Modifier.fillMaxWidth().weight(1f),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                displayName(o.name),
                                Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp),
                                color = NColors.Text,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                "${o.hijriDate} - ${o.gregorianDate}",
                                Modifier.padding(horizontal = 14.dp),
                                color = NColors.Muted,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                            TimeRow(o.millis, now, 20.sp, 11.sp, Modifier.padding(10.dp))
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TimeRow(target: Long, now: State<Long>, valueSize: TextUnit, labelSize: TextUnit, modifier: Modifier) {
    val d = (target - now.value).coerceAtLeast(0)
    val parts = listOf(
        d / 86_400_000 to "يوم",
        d % 86_400_000 / 3_600_000 to "ساعة",
        d % 3_600_000 / 60_000 to "دقيقة",
        d % 60_000 / 1000 to "ثانية"
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { (value, label) ->
            Column(
                Modifier
                    .weight(1f)
                    .background(NColors.Background.copy(alpha = 0.72f), RoundedCornerShape(12.dp))
                    .padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(value.toString(), color = NColors.Gold, fontSize = valueSize, fontWeight = FontWeight.Black)
                Text(label, color = NColors.Muted, fontSize = labelSize)
            }
        }
    }
}

/** العد التنازلي بملء الشاشة. يسار/يمين للمناسبة التالية/السابقة. */
@Composable
fun CountdownScreen(vm: TvViewModel, millis: Long) {
    val occasions by vm.occasions.collectAsStateWithLifecycle()
    val now = rememberNow()
    var current by remember(millis) { mutableLongStateOf(millis) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.tryFocus() }
    KeepScreenOn()

    val upcoming by remember(occasions) { derivedStateOf { currentYear(occasions, now.value) } }
    // المناسبة انتهت (بطاقة قديمة في الشاشة الرئيسية): نعرض الأقرب
    val index = upcoming.indexOfFirst { it.millis == current }.coerceAtLeast(0)
    val o = upcoming.getOrNull(index)

    Box(
        Modifier
            .fillMaxSize()
            .background(NColors.Background)
            .focusRequester(focus)
            .onPreviewKeyEvent { e ->
                when {
                    e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> {
                        if (e.isDown) {
                            val next = index + if (e.key == Key.DirectionLeft) 1 else -1
                            upcoming.getOrNull(next)?.let { current = it.millis }
                        }
                        true
                    }
                    else -> false
                }
            }
            .focusable()
    ) {
        if (o == null) {
            EmptyState(if (occasions.isEmpty()) "جارٍ التحميل…" else "لا توجد مواعيد قادمة مضافة حاليًا")
            return@Box
        }
        AsyncImage(poster(o.name), displayName(o.name), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(start = 48.dp, end = 48.dp, top = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(displayName(o.name), color = NColors.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            TimeRow(o.millis, now, 34.sp, 14.sp, Modifier.width(620.dp))
            Spacer(Modifier.height(8.dp))
            Text("${o.hijriDate} - ${o.gregorianDate}", color = NColors.Text, fontSize = 15.sp)
            // السهم في جهة زر الريموت نفسه: السابقة يمينًا والتالية يسارًا
            Text(
                listOfNotNull(
                    "▶ السابقة".takeIf { index > 0 },
                    "التالية ◀".takeIf { index < upcoming.size - 1 }
                ).joinToString("   ·   "),
                color = NColors.Muted,
                fontSize = 12.sp
            )
        }
    }
}

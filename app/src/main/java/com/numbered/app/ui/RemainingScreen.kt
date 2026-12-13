package com.sutstudio.numberedapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sutstudio.numberedapp.R
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.Occasion
import kotlinx.coroutines.delay

@Composable
fun RemainingScreen(occasions: List<Occasion>, listState: LazyListState) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    // أقرب أربعة مواعيد قادمة
    val upcoming = occasions.filter { it.millis > now }.sortedBy { it.millis }.take(4)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionTitle("العد التنازلي") }
        if (upcoming.isEmpty()) item { EmptyState("لا توجد مواعيد قادمة مضافة حاليًا") }
        items(upcoming, key = { it.name + it.millis }) { o ->
            val diff = (o.millis - now).coerceAtLeast(0)
            val days = diff / 86_400_000
            val hours = (diff % 86_400_000) / 3_600_000
            val minutes = (diff % 3_600_000) / 60_000
            val seconds = (diff % 60_000) / 1000
            NCard {
                Text(o.name, style = MaterialTheme.typography.titleLarge, color = NColors.Text)
                Text(
                    "${o.hijriDate} · ${o.gregorianDate}",
                    color = NColors.Muted,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeBox(days, "يوم", Modifier.weight(1f))
                    TimeBox(hours, "ساعة", Modifier.weight(1f))
                    TimeBox(minutes, "دقيقة", Modifier.weight(1f))
                    TimeBox(seconds, "ثانية", Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        shareText(
                            context,
                            "⏳ المتبقي على ${o.name}:\n$days يوم و $hours ساعة و $minutes دقيقة.\n" +
                                "نسأل الله أن يبلغنا إياها ونحن بصحة وعافية.\n\n🔗 ${Config.SITE_URL}"
                        )
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(painterResource(R.drawable.ic_share), null, Modifier.size(18.dp), tint = NColors.Gold)
                    Spacer(Modifier.size(8.dp))
                    Text("مشاركة الموعد", color = NColors.Gold)
                }
            }
        }
        item { BottomSpacer() }
    }
}

@Composable
private fun TimeBox(value: Long, label: String, modifier: Modifier) {
    Box(
        modifier
            .background(NColors.SurfaceHigh, RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value.toString(), color = NColors.Gold, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text(label, color = NColors.Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

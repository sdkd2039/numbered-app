package com.sutstudio.numberedtv.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sutstudio.numberedtv.R
import com.sutstudio.numberedtv.TvSettings

/** الإعدادات: موافق يغيّر الخيار مباشرة، ورجوع يغلق. */
@Composable
fun SettingsScreen(vm: TvViewModel) {
    val context = LocalContext.current
    val first = remember { FocusRequester() }
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
    LaunchedEffect(Unit) { if (!vm.settingsFocus.pending) first.tryFocus() }

    Row(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenTitle("الإعدادات")
            SettingRow(
                "تشغيل التلاوة التالية تلقائيًا",
                "عند انتهاء التلاوة تبدأ التي بعدها",
                onOff(TvSettings.autoNext),
                Modifier.focusRequester(first),
                TvSettings::toggleAutoNext
            )
            SettingRow(
                "استمرار الإذاعة في الخلفية",
                "تكمل الإذاعة بعد الضغط على زر Home",
                onOff(TvSettings.radioInBackground),
                onClick = TvSettings::toggleRadioInBackground
            )
            SettingRow(
                "الانتقال التلقائي بين الأذكار",
                "عند اكتمال العدد ينتقل للذكر التالي",
                onOff(TvSettings.dhikrAutoAdvance),
                onClick = TvSettings::toggleDhikrAutoAdvance
            )
            SettingRow(
                "حجم نص الأذكار",
                "للقراءة المريحة من بعيد",
                listOf("عادي", "كبير", "كبير جدًا")[TvSettings.dhikrTextSize],
                onClick = TvSettings::cycleDhikrTextSize
            )
            SettingRow(
                "مقدمة الشعار عند الفتح",
                "يمكنك تخطيها بكل سهولة",
                onOff(TvSettings.intro),
                onClick = TvSettings::toggleIntro
            )
            SettingRow(
                "سياسة الخصوصية",
                "خصوصيتك محل اهتمامنا، اطّلع على التفاصيل",
                "عرض",
                Modifier.remembersFocus(vm.settingsFocus, "privacy")
            ) { vm.open(Overlay.Privacy) }
            if (version.isNotEmpty()) {
                Text("معدودات للتلفزيون · الإصدار $version", color = NColors.Muted, fontSize = 13.sp)
            }
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { GlowingLogo() }
    }
}

/** شعار معدودات: هالة ذهبية تتحرك ببطء خلفه، ولمعة هادئة تمر على حروفه. */
@Composable
private fun GlowingLogo() {
    val t = rememberInfiniteTransition(label = "logo")
    val drift by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(5_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "drift"
    )
    val sheen by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "sheen"
    )
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(280.dp)) {
            val c = Offset(size.width * (0.36f + 0.28f * drift), size.height * 0.5f)
            val radius = size.minDimension * (0.40f + 0.08f * drift)
            drawCircle(
                Brush.radialGradient(
                    listOf(NColors.Gold.copy(alpha = 0.34f), Color.Transparent),
                    center = c,
                    radius = radius
                ),
                radius = radius,
                center = c
            )
        }
        Image(
            painterResource(R.drawable.tv_logo),
            "معدودات",
            Modifier
                .width(240.dp)
                // طبقة مستقلة حتى تلوّن اللمعة حروف الشعار فقط لا ما خلفها
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    // من اليمين إلى اليسار مثل اتجاه القراءة
                    val band = size.width * 0.35f
                    val x = size.width + band - (size.width + 2 * band) * sheen
                    drawRect(
                        Brush.linearGradient(
                            listOf(Color.Transparent, GlowColor, Color.Transparent),
                            start = Offset(x - band, 0f),
                            end = Offset(x + band, size.height * 0.5f)
                        ),
                        blendMode = BlendMode.SrcAtop
                    )
                }
        )
    }
}

private val GlowColor = Color(0xFFFFE3B0)

private fun onOff(value: Boolean) = if (value) "مفعّل" else "متوقف"

@Composable
private fun SettingRow(
    title: String,
    hint: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TvSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(58.dp),
        focusScale = 1.02f,
        contentAlignment = Alignment.CenterStart
    ) {
        Row(Modifier.padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = NColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(hint, color = NColors.Muted, fontSize = 12.sp, maxLines = 1)
            }
            Spacer(Modifier.width(16.dp))
            Text(
                value,
                color = if (value == "متوقف") NColors.Muted else NColors.Gold,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

package com.sutstudio.numberedtv.ui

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        FlowingBackdrop(Modifier.matchParentSize())
        Column(Modifier.width(640.dp).padding(vertical = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
    }
}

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
        // شبه شفافة لتظهر الحركة خلفها
        container = NColors.Surface.copy(alpha = 0.88f),
        focusedContainer = NColors.SurfaceHigh.copy(alpha = 0.92f),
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

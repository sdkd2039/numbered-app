package com.sutstudio.numberedapp.ui

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp

/** ألوان معدودات (نفس ألوان الموقع). */
object NColors {
    val Background = Color(0xFF0D1117)
    val Surface = Color(0xFF161B22)
    val SurfaceHigh = Color(0xFF1F2630)
    val Border = Color(0x1FFFFFFF)
    val Gold = Color(0xFFC5A880)
    val GoldDark = Color(0xFF9C7D54)
    val Blue = Color(0xFF0052CC)
    val Text = Color(0xFFF8FAFC)
    val Muted = Color(0xFF94A3B8)
    val Red = Color(0xFFEF4444)
    val Green = Color(0xFF22C55E)
}

/** خط «سنة الحِرَف» المستخدم في عناوين معدودات (موجود أصلًا داخل التطبيق). */
val LocalTitleFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

/** خط الموقع (TheYearofHandicrafts)، ومعه النسخة المضمّنة في التطبيق احتياطًا. */
private fun loadTitleFont(context: Context): FontFamily {
    for (path in listOf("fonts/TheYearofHandicrafts-Bold.otf", "fonts/year_of_handicrafts_bold.otf")) {
        try {
            return FontFamily(
                androidx.compose.ui.text.font.Typeface(
                    android.graphics.Typeface.createFromAsset(context.assets, path)
                )
            )
        } catch (_: Exception) {
        }
    }
    return FontFamily.Default
}

@Composable
fun NumberedTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val titleFont = remember { loadTitleFont(context) }
    val scheme = darkColorScheme(
        primary = NColors.Gold,
        onPrimary = Color.Black,
        secondary = NColors.Blue,
        onSecondary = Color.White,
        background = NColors.Background,
        onBackground = NColors.Text,
        surface = NColors.Surface,
        onSurface = NColors.Text,
        surfaceVariant = NColors.SurfaceHigh,
        onSurfaceVariant = NColors.Muted,
        surfaceContainer = NColors.Surface,
        outline = NColors.Border,
        error = NColors.Red
    )
    // خط الموقع لكل نصوص التطبيق، مثل الموقع تمامًا
    val base = Typography()
    fun TextStyle.site() = copy(fontFamily = titleFont)
    val typography = Typography(
        displayLarge = base.displayLarge.site(),
        displayMedium = base.displayMedium.site(),
        displaySmall = base.displaySmall.site(),
        headlineLarge = base.headlineLarge.site(),
        headlineMedium = base.headlineMedium.site(),
        headlineSmall = base.headlineSmall.site(),
        titleLarge = base.titleLarge.site(),
        titleMedium = base.titleMedium.site(),
        titleSmall = base.titleSmall.site(),
        bodyLarge = TextStyle(fontFamily = titleFont, fontSize = 17.sp, lineHeight = 30.sp),
        bodyMedium = base.bodyMedium.site(),
        bodySmall = base.bodySmall.site(),
        labelLarge = base.labelLarge.site(),
        labelMedium = base.labelMedium.site(),
        labelSmall = base.labelSmall.site()
    )
    // التطبيق عربي بالكامل: الاتجاه من اليمين لليسار دائمًا حتى لو كانت لغة الجهاز غير العربية
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTitleFont provides titleFont
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography) {
            androidx.compose.material3.ProvideTextStyle(typography.bodyMedium, content)
        }
    }
}

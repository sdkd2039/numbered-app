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
import androidx.compose.ui.text.font.FontWeight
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

private fun loadTitleFont(context: Context): FontFamily = try {
    FontFamily(
        androidx.compose.ui.text.font.Typeface(
            android.graphics.Typeface.createFromAsset(context.assets, "fonts/year_of_handicrafts_bold.otf")
        )
    )
} catch (_: Exception) {
    FontFamily.Default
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
    val base = Typography()
    val typography = base.copy(
        headlineSmall = base.headlineSmall.copy(fontFamily = titleFont, fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontFamily = titleFont, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
        bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 30.sp)
    )
    // التطبيق عربي بالكامل: الاتجاه من اليمين لليسار دائمًا حتى لو كانت لغة الجهاز غير العربية
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTitleFont provides titleFont
    ) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}

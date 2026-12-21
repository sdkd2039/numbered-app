package com.sutstudio.numberedtv.ui

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.Typeface as ComposeTypeface

/** ألوان معدودات (نفس الجوال والموقع). */
object NColors {
    val Background = Color(0xFF0D1117)
    val Surface = Color(0xFF161B22)
    val SurfaceHigh = Color(0xFF1F2630)
    val Border = Color(0x1FFFFFFF)
    val Gold = Color(0xFFC5A880)
    val GoldDark = Color(0xFF9C7D54)
    val Text = Color(0xFFF8FAFC)
    val Muted = Color(0xFF94A3B8)
    val Red = Color(0xFFEF4444)
    val Green = Color(0xFF22C55E)
}

private fun loadFont(context: Context): FontFamily {
    for (path in listOf("fonts/TheYearofHandicrafts-Bold.otf", "fonts/year_of_handicrafts_bold.otf")) {
        try {
            return FontFamily(ComposeTypeface(Typeface.createFromAsset(context.assets, path)))
        } catch (_: Exception) {
        }
    }
    return FontFamily.Default
}

@Composable
fun TvTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val font = remember { loadFont(context) }
    val scheme = darkColorScheme(
        primary = NColors.Gold,
        onPrimary = Color.Black,
        background = NColors.Background,
        onBackground = NColors.Text,
        surface = NColors.Surface,
        onSurface = NColors.Text
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalContentColor provides NColors.Text
        ) {
            ProvideTextStyle(TextStyle(fontFamily = font, fontSize = 16.sp), content)
        }
    }
}

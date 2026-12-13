package com.sutstudio.numberedapp.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

private val IconWhite = Color(0xFFF8FAFC)

/**
 * أيقونة «بث مباشر» المتحركة (نفس شكل أيقونة الموقع):
 * القوس الخارجي يدور ببطء، والنقطة الحمراء تنبض وتخرج منها موجات هادئة مثل إشارة البث.
 */
@Composable
fun AnimatedLiveIcon(size: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "live")
    // دورة كاملة للقوس كل 9 ثواني
    val rotation by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing)),
        label = "rotation"
    )
    // موجتان متتاليتان، كل موجة 2.8 ثانية
    val wave by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_800, easing = LinearEasing)),
        label = "wave"
    )
    val beat by t.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(tween(1_400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beat"
    )

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)

        // موجات البث تخرج من النقطة الحمراء وتتلاشى
        for (k in 0..1) {
            val p = (wave + k * 0.5f) % 1f
            drawCircle(
                color = NColors.Red.copy(alpha = (1f - p) * 0.45f),
                radius = 3f * u + p * 8.5f * u,
                center = c,
                style = Stroke(width = 1.1f * u)
            )
        }

        // الدائرة الداخلية
        drawCircle(color = IconWhite, radius = 7f * u, center = c, style = Stroke(width = 2f * u))

        // القوس الخارجي يدور ببطء
        drawArc(
            color = IconWhite,
            startAngle = rotation,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(c.x - 10f * u, c.y - 10f * u),
            size = Size(20f * u, 20f * u),
            style = Stroke(width = 2f * u, cap = StrokeCap.Round)
        )

        // النقطة الحمراء تنبض
        drawCircle(color = NColors.Red, radius = 3f * u * beat, center = c)
    }
}

/** نقطة «مباشر» الحمراء مع موجة هادئة حولها. */
@Composable
fun LiveDot(size: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "dot")
    val wave by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_200, easing = LinearEasing)),
        label = "dotWave"
    )
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(NColors.Red.copy(alpha = (1f - wave) * 0.5f), radius = r * (0.45f + wave * 0.55f), center = c)
        drawCircle(NColors.Red, radius = r * 0.45f, center = c)
    }
}

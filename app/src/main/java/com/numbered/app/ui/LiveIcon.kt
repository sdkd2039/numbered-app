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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/**
 * أيقونة «بث مباشر» المتحركة: نقطة حمراء في الوسط وموجات بث على الجانبين ((( ● ))).
 * الموجات تضيء بهدوء من الداخل للخارج، والنقطة تنبض ببطء، مثل إشارة البث.
 */
@Composable
fun AnimatedLiveIcon(size: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "live")
    // دورة الموجات: 2.6 ثانية
    val phase by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2_600, easing = LinearEasing)),
        label = "phase"
    )
    val beat by t.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1_300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beat"
    )

    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)

        // ثلاث موجات على كل جانب؛ كل موجة تضيء بعد التي قبلها
        val radii = floatArrayOf(5.2f, 7.6f, 10.0f)
        for (k in radii.indices) {
            var d = phase - k * 0.22f
            if (d < 0f) d += 1f
            val glow = (1f - d * 3.2f).coerceIn(0f, 1f)
            val alpha = 0.28f + 0.72f * glow
            val r = (radii[k] + glow * 0.4f) * u
            val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round)
            val topLeft = Offset(c.x - r, c.y - r)
            val arcSize = Size(r * 2f, r * 2f)
            val sweep = 64f - k * 6f
            // اليمين
            drawArc(NColors.Red.copy(alpha = alpha), -sweep / 2f, sweep, false, topLeft, arcSize, style = stroke)
            // اليسار
            drawArc(NColors.Red.copy(alpha = alpha), 180f - sweep / 2f, sweep, false, topLeft, arcSize, style = stroke)
        }

        // هالة خفيفة ثم النقطة الحمراء
        drawCircle(NColors.Red.copy(alpha = 0.18f), radius = 4.4f * u * beat, center = c)
        drawCircle(NColors.Red, radius = 3f * u * beat, center = c)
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

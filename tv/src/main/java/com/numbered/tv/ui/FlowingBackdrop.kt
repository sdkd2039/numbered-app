package com.sutstudio.numberedtv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()
private const val LOOP_MS = 16_000
private const val STEPS = 40
private val Silk = Color(0xFFE2C496)
private val Dust = Color(0xFFE8CDA0)

/** موجة: موضعها من ارتفاع الشاشة، واتساعها، وعدد تموجاتها وسرعتها (عدد صحيح حتى تتصل النهاية بالبداية). */
private class Wave(
    val y: Float,
    val amplitude: Float,
    val cycles: Int,
    val speed: Int,
    val offset: Float,
    val alpha: Float
)

private val WAVES = listOf(
    Wave(0.60f, 0.097f, 1, 1, 0f, 0.16f),
    Wave(0.52f, 0.132f, 1, 1, 2.1f, 0.11f),
    Wave(0.70f, 0.076f, 2, 1, 4.2f, 0.13f)
)

private class Particle(
    val x: Float,
    val y: Float,
    val radius: Float,
    val speed: Int,
    val offset: Float,
    val sway: Float
)

/**
 * خلفية حيّة تتحرك باستمرار: أمواج ذهبية ناعمة وذرات ضوء ترتفع ببطء.
 * الزمن يُقرأ أثناء الرسم فقط، فلا يُعاد بناء الواجهة مع كل إطار.
 */
@Composable
fun FlowingBackdrop(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "backdrop")
    val time by transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(LOOP_MS, easing = LinearEasing)), label = "time"
    )
    val path = remember { Path() }
    val particles = remember {
        val random = Random(7)
        List(40) {
            Particle(
                random.nextFloat(),
                random.nextFloat(),
                0.6f + random.nextFloat() * 1.5f,
                1 + random.nextInt(2),
                random.nextFloat(),
                0.015f + random.nextFloat() * 0.04f
            )
        }
    }
    Canvas(modifier) {
        val p = time
        val w = size.width
        val h = size.height
        val thickness = 18.dp.toPx()

        for (wave in WAVES) {
            fun y(fx: Float, shift: Float): Float =
                h * wave.y +
                    h * wave.amplitude * sin(TAU * (wave.cycles * fx * 0.8f + wave.speed * p) + wave.offset + shift) +
                    h * wave.amplitude * 0.45f * sin(TAU * (fx * 1.7f - p) + wave.offset * 2 + shift * 0.6f)

            path.reset()
            path.moveTo(0f, y(0f, 0f))
            for (i in 1..STEPS) {
                val fx = i / STEPS.toFloat()
                path.lineTo(w * fx, y(fx, 0f))
            }
            for (i in STEPS downTo 0) {
                val fx = i / STEPS.toFloat()
                path.lineTo(w * fx, y(fx, 1.05f) + thickness)
            }
            path.close()
            // أسطع نقطة في الموجة تتحرك معها
            val peak = 0.5f + 0.3f * sin(TAU * p + wave.offset)
            drawPath(
                path,
                Brush.horizontalGradient(
                    0f to Color.Transparent,
                    peak to Silk.copy(alpha = wave.alpha),
                    1f to Color.Transparent
                )
            )
        }

        val fade = 54.dp.toPx()
        for (d in particles) {
            var y = (d.y - d.speed * p) % 1f
            if (y < 0f) y += 1f
            y *= h
            val twinkle = 0.5f + 0.5f * sin(TAU * (2 * p + d.offset))
            val edge = min(1f, min(y, h - y) / fade).coerceAtLeast(0f)
            drawCircle(
                Dust.copy(alpha = (0.10f + 0.40f * twinkle) * edge),
                radius = d.radius.dp.toPx(),
                center = Offset(w * (d.x + d.sway * sin(TAU * (p + d.offset))), y)
            )
        }
    }
}

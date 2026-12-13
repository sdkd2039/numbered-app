package com.sutstudio.numberedapp.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * شريط اختيار بأسلوب الآيفون:
 * - لمسة عادية تختار العنصر.
 * - ضغط مطوّل ثم سحب الإصبع: المؤشر يتبع الإصبع بين العناصر مع اهتزاز خفيف عند كل عنصر،
 *   والعنصر تحت الإصبع يكبر قليلًا، وعند رفع الإصبع يُختار.
 * يُستخدم للشريط السفلي ولفئات الأذكار.
 */
@Composable
fun PressDragSelector(
    count: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    indicatorColor: Color,
    activeIndicatorColor: Color = indicatorColor,
    indicatorPadding: Dp = 6.dp,
    indicatorCorner: Dp = 18.dp,
    item: @Composable (index: Int, highlighted: Boolean) -> Unit
) {
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val currentOnSelect by rememberUpdatedState(onSelect)
    var hover by remember { mutableStateOf<Int?>(null) }
    val shown = (hover ?: selected).coerceIn(0, (count - 1).coerceAtLeast(0))

    BoxWithConstraints(modifier) {
        val itemWidth = maxWidth / count.coerceAtLeast(1)
        val indicatorX by animateDpAsState(
            targetValue = itemWidth * shown,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            label = "indicator"
        )
        val pressed = hover != null
        val indicatorScale by animateFloatAsState(if (pressed) 1.04f else 1f, label = "indicatorScale")

        // المؤشر المنزلق خلف العنصر المختار (offset يحترم اتجاه اليمين لليسار)
        Box(
            Modifier
                .offset(x = indicatorX)
                .width(itemWidth)
                .fillMaxHeight()
                .padding(indicatorPadding)
                .scale(indicatorScale)
                .clip(RoundedCornerShape(indicatorCorner))
                .background(if (pressed) activeIndicatorColor else indicatorColor)
        )

        Row(
            Modifier
                .fillMaxSize()
                .pointerInput(count, rtl) {
                    fun indexAt(x: Float): Int {
                        val raw = (x / (size.width.toFloat() / count)).toInt().coerceIn(0, count - 1)
                        return if (rtl) count - 1 - raw else raw
                    }
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            hover = indexAt(offset.x)
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        },
                        onDrag = { change, _ ->
                            val i = indexAt(change.position.x)
                            if (i != hover) {
                                hover = i
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            change.consume()
                        },
                        onDragEnd = {
                            hover?.let { currentOnSelect(it) }
                            hover = null
                        },
                        onDragCancel = { hover = null }
                    )
                }
        ) {
            for (i in 0 until count) {
                val highlighted = i == shown
                val itemScale by animateFloatAsState(
                    targetValue = if (pressed && i == hover) 1.15f else 1f,
                    animationSpec = spring(dampingRatio = 0.6f),
                    label = "itemScale"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { currentOnSelect(i) }
                        .scale(itemScale),
                    contentAlignment = Alignment.Center
                ) {
                    item(i, highlighted)
                }
            }
        }
    }
}

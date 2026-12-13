package com.sutstudio.numberedapp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.sutstudio.numberedapp.R
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MAX_ZOOM = 5f

/**
 * عارض صور احترافي:
 * - تكبير بإصبعين، ونقرتين للتكبير عند مكان النقر أو الرجوع.
 * - تحريك الصورة وهي مكبّرة.
 * - سحب الصورة لأعلى أو لأسفل لإغلاقها (مثل تطبيقات الصور).
 * - حفظ الصورة ومشاركتها.
 */
@Composable
fun ImageViewer(
    url: String,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val scope = rememberCoroutineScope()
        val scale = remember { Animatable(1f) }
        val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
        val dismissDrag = remember { Animatable(0f) }
        val appear = remember { Animatable(0.85f) }
        var size by remember { mutableStateOf(IntSize.Zero) }
        var chromeVisible by remember { mutableStateOf(true) }

        LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 500f)) }

        fun clampOffset(o: Offset, s: Float): Offset {
            val maxX = (size.width * (s - 1f)) / 2f
            val maxY = (size.height * (s - 1f)) / 2f
            return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
        }

        // يبهت الخلفية كلما سُحبت الصورة للإغلاق
        val dragFraction = (abs(dismissDrag.value) / (size.height.coerceAtLeast(1) * 0.5f)).coerceIn(0f, 1f)
        val bgAlpha = (1f - dragFraction * 0.8f) * ((appear.value - 0.85f) / 0.15f).coerceIn(0f, 1f)

        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = bgAlpha))
                .onSizeChanged { size = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { chromeVisible = !chromeVisible },
                        onDoubleTap = { tap ->
                            scope.launch {
                                if (scale.value > 1.05f) {
                                    launch { scale.animateTo(1f, tween(250)) }
                                    offset.animateTo(Offset.Zero, tween(250))
                                } else {
                                    val target = 2.5f
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val focus = clampOffset((center - tap) * (target - 1f), target)
                                    launch { scale.animateTo(target, tween(250)) }
                                    offset.animateTo(focus, tween(250))
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var dismissing = false
                        do {
                            val event = awaitPointerEvent()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val pointers = event.changes.count { it.pressed }
                            val zoomed = scale.value > 1.01f || pointers > 1
                            if (zoomed && !dismissing) {
                                val newScale = (scale.value * zoom).coerceIn(1f, MAX_ZOOM)
                                scope.launch {
                                    scale.snapTo(newScale)
                                    offset.snapTo(clampOffset(offset.value + pan, newScale))
                                }
                            } else if (pan != Offset.Zero && (dismissing || abs(pan.y) > abs(pan.x))) {
                                dismissing = true
                                scope.launch { dismissDrag.snapTo(dismissDrag.value + pan.y) }
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (event.changes.any { it.pressed })

                        if (dismissing) {
                            if (abs(dismissDrag.value) > size.height * 0.18f) {
                                onDismiss()
                            } else {
                                scope.launch { dismissDrag.animateTo(0f, spring(dampingRatio = 0.75f)) }
                            }
                        } else if (scale.value < 1.01f) {
                            scope.launch { offset.animateTo(Offset.Zero) }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = url,
                contentDescription = "صورة المنشور",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = scale.value * appear.value * (1f - dragFraction * 0.15f)
                        scaleX = s
                        scaleY = s
                        translationX = offset.value.x
                        translationY = offset.value.y + dismissDrag.value
                    }
            )

            if (chromeVisible) {
                Row(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ViewerButton(R.drawable.ic_close, "إغلاق", onDismiss)
                    Spacer(Modifier.weight(1f))
                    ViewerButton(R.drawable.ic_share, "مشاركة", onShare)
                    Spacer(Modifier.size(10.dp))
                    ViewerButton(R.drawable.ic_download, "حفظ الصورة", onDownload)
                }
                Text(
                    "نقرتان للتكبير • اسحب لأسفل للإغلاق",
                    color = Color.White.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ViewerButton(icon: Int, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(46.dp).clip(CircleShape),
        colors = IconButtonDefaults.iconButtonColors(containerColor = Color.Black.copy(alpha = 0.5f))
    ) {
        Icon(painterResource(icon), label, tint = Color.White)
    }
}

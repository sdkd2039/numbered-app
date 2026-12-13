package com.sutstudio.numberedapp.ui

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.sutstudio.numberedapp.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** المقدمة بين 5 و10 ثواني حسب طول حركة الشعار. */
private const val MIN_INTRO_MS = 5_000L
private const val MAX_INTRO_MS = 10_000L

/** يحسب مدة الـ GIF من تأخير إطاراته (كتل Graphic Control Extension). */
private fun gifDurationMs(bytes: ByteArray): Long {
    var total = 0L
    var i = 0
    while (i + 5 < bytes.size) {
        if (bytes[i] == 0x21.toByte() && bytes[i + 1] == 0xF9.toByte() && bytes[i + 2] == 0x04.toByte()) {
            val delay = (bytes[i + 4].toInt() and 0xFF) or ((bytes[i + 5].toInt() and 0xFF) shl 8)
            // المتصفحات تعامل التأخير الأقل من 2 كـ 10 (أي 100 مللي ثانية)
            total += (if (delay < 2) 10 else delay) * 10L
            i += 6
        } else {
            i++
        }
    }
    return total
}

/**
 * مقدمة التطبيق: نفس شعار معدودات المتحرك في مقدمة الموقع (نسخة الجوال)، بملء الشاشة.
 * تظهر بقدر حركة الشعار (بين 5 و10 ثواني)، ويمكن تخطيها بلمسة.
 */
@Composable
fun SplashIntro(onDone: () -> Unit) {
    val context = LocalContext.current
    val loader = remember {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .build()
    }
    var visible by remember { mutableStateOf(true) }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(300),
        label = "splash",
        finishedListener = { if (!visible) onDone() }
    )
    LaunchedEffect(Unit) {
        val gifMs = withContext(Dispatchers.IO) {
            runCatching {
                context.resources.openRawResource(R.raw.splash_intro).use { gifDurationMs(it.readBytes()) }
            }.getOrDefault(0L)
        }
        delay(gifMs.coerceIn(MIN_INTRO_MS, MAX_INTRO_MS) - 300)
        visible = false
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(NColors.Background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                visible = false
            }
    ) {
        AsyncImage(
            model = R.raw.splash_intro,
            contentDescription = "شعار معدودات المتحرك",
            imageLoader = loader,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

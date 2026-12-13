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
import kotlinx.coroutines.delay

/** مدة المقدمة نفسها في الموقع (15 ثانية). */
private const val INTRO_MS = 15_000L

/**
 * مقدمة التطبيق: نفس شعار معدودات المتحرك في مقدمة الموقع (نسخة الجوال)، بملء الشاشة.
 * تختفي تدريجيًا بعد 15 ثانية مثل الموقع، ويمكن تخطيها بلمسة.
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
        delay(INTRO_MS - 300)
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

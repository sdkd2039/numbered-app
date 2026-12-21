package com.sutstudio.numberedtv.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedtv.R

// ------------------------------------------------------------------ التركيز

/** يتذكر آخر عنصر كان عليه التركيز ليرجع إليه بعد إغلاق شاشة كاملة. */
class FocusMemory {
    var key: Any? = null
    var pending by mutableStateOf(false)

    /** صحيح أثناء إرجاع التركيز فقط. */
    var restoring = false
}

/** طلب التركيز يرمي استثناء إذا لم يكن العنصر معروضًا بعد؛ هنا نتجاهله بأمان. */
fun FocusRequester.tryFocus(): Boolean =
    try {
        requestFocus()
        true
    } catch (_: IllegalStateException) {
        false
    }

fun Modifier.remembersFocus(memory: FocusMemory, key: Any): Modifier = composed {
    val requester = remember { FocusRequester() }
    LaunchedEffect(key, memory.pending) {
        if (memory.pending && memory.key == key) {
            memory.pending = false
            memory.restoring = true
            requester.tryFocus()
            memory.restoring = false
        }
    }
    this
        .focusRequester(requester)
        .onFocusChanged { if (it.hasFocus) memory.key = key }
}

val KeyEvent.isDown: Boolean get() = type == KeyEventType.KeyDown
val KeyEvent.isOk: Boolean get() = key == Key.DirectionCenter || key == Key.Enter || key == Key.NumPadEnter

/** عنصر قابل للتركيز بالريموت: يكبر قليلًا وتظهر له حافة ذهبية واضحة من بعيد. */
@Composable
fun TvSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    shape: Shape = RoundedCornerShape(16.dp),
    container: Color = NColors.Surface,
    focusedContainer: Color = NColors.SurfaceHigh,
    focusScale: Float = 1.04f,
    outlined: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.(focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) focusScale else 1f, tween(140), label = "focus")
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .onFocusChanged { focused = it.isFocused }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (focused) focusedContainer else container)
            .border(
                if (focused) 3.dp else 1.dp,
                when {
                    !outlined -> Color.Transparent
                    focused -> NColors.Gold
                    selected -> NColors.Gold.copy(alpha = 0.55f)
                    else -> NColors.Border
                },
                shape
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = contentAlignment
    ) { content(focused) }
}

/** زر نصي بأيقونة؛ يمتلئ بالذهبي عند التركيز. */
@Composable
fun TvButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    selected: Boolean = false
) {
    TvSurface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        selected = selected,
        shape = RoundedCornerShape(22.dp),
        container = if (selected) NColors.Gold.copy(alpha = 0.2f) else NColors.Surface,
        focusedContainer = NColors.Gold
    ) { focused ->
        val tint = when {
            focused -> NColors.Background
            selected -> NColors.Gold
            else -> NColors.Text
        }
        Row(
            Modifier.padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(painterResource(icon), null, Modifier.size(20.dp), tint = tint)
                Spacer(Modifier.width(8.dp))
            }
            Text(label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** زر دائري لأدوات المشغّل. */
@Composable
fun TvIconButton(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    active: Boolean = false,
    text: String? = null
) {
    TvSurface(
        onClick = onClick,
        modifier = modifier.size(size),
        selected = active,
        shape = CircleShape,
        container = Color.Black.copy(alpha = 0.55f),
        focusedContainer = NColors.Gold,
        focusScale = 1.12f
    ) { focused ->
        val tint = if (focused) NColors.Background else if (active) NColors.Gold else NColors.Text
        if (text != null) Text(text, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        else Icon(painterResource(icon), label, Modifier.size(size * 0.5f), tint = tint)
    }
}

// ------------------------------------------------------------------ عناصر عامة

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = NColors.Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
}

@Composable
fun EmptyState(message: String, onRetry: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(message, color = NColors.Muted, fontSize = 20.sp, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(20.dp))
            TvButton("إعادة المحاولة", onRetry, icon = R.drawable.ic_refresh)
        }
    }
}

/** شعار القناة أو الإذاعة كاملًا داخل دائرة. */
@Composable
fun StationLogo(image: String?, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(NColors.Background)
            .border(1.5.dp, NColors.Gold.copy(alpha = 0.55f), CircleShape)
            .padding(size / 7),
        contentAlignment = Alignment.Center
    ) {
        if (image.isNullOrBlank()) {
            Icon(painterResource(R.drawable.ic_nav_live), null, Modifier.fillMaxSize(), tint = NColors.Gold)
        } else {
            AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
    }
}

@Composable
fun LiveBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LiveDot(16.dp)
        Spacer(Modifier.width(5.dp))
        Text("مباشر", color = NColors.Red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** نقطة «مباشر» الحمراء مع موجة هادئة حولها (نفس الجوال). */
@Composable
fun LiveDot(size: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "dot")
    val wave by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2_200, easing = LinearEasing)), label = "wave"
    )
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        drawCircle(NColors.Red.copy(alpha = (1f - wave) * 0.5f), radius = r * (0.45f + wave * 0.55f), center = c)
        drawCircle(NColors.Red, radius = r * 0.45f, center = c)
    }
}

/** أيقونة البث المتحركة (( ● )) كما في الجوال. */
@Composable
fun AnimatedLiveIcon(size: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "live")
    val phase by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2_600, easing = LinearEasing)), label = "phase"
    )
    val beat by t.animateFloat(
        0.92f, 1.08f,
        infiniteRepeatable(tween(1_300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beat"
    )
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val radii = floatArrayOf(6.0f, 9.6f)
        for (k in radii.indices) {
            var d = phase - k * 0.3f
            if (d < 0f) d += 1f
            val glow = (1f - d * 3.2f).coerceIn(0f, 1f)
            val color = NColors.Red.copy(alpha = 0.28f + 0.72f * glow)
            val r = (radii[k] + glow * 0.4f) * u
            val stroke = Stroke(width = 1.9f * u, cap = StrokeCap.Round)
            val topLeft = Offset(c.x - r, c.y - r)
            val arc = Size(r * 2f, r * 2f)
            val sweep = 70f - k * 6f
            drawArc(color, -sweep / 2f, sweep, false, topLeft, arc, style = stroke)
            drawArc(color, 180f - sweep / 2f, sweep, false, topLeft, arc, style = stroke)
        }
        drawCircle(NColors.Red.copy(alpha = 0.18f), radius = 4.4f * u * beat, center = c)
        drawCircle(NColors.Red, radius = 3f * u * beat, center = c)
    }
}

/** يمنع شاشة التوقف ما دام العنصر معروضًا. */
@Composable
fun KeepScreenOn(enabled: Boolean = true) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

// ------------------------------------------------------------------ المشاركة مع الجوال (QR)

private fun qrBitmap(text: String, side: Int = 480): Bitmap? =
    try {
        val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, side, side, hints)
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            if (matrix.get(i % matrix.width, i / matrix.width)) android.graphics.Color.BLACK
            else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    } catch (_: Exception) {
        null
    }

/**
 * روابط أقسام الموقع التي يفتحها رمز QR على الجوال.
 * عند نشر التطبيق في Google Play يكفي تغييرها هنا.
 */
object PhoneLinks {
    const val DHIKR = Config.SITE_URL + "#dhikr"
}

/** ما يظهر في نافذة QR. */
data class QrContent(val title: String, val hint: String, val payload: String)

/** المشاركة على التلفزيون: يصوّر المستخدم الرمز بجواله ويكمل من هناك. */
@Composable
fun QrDialog(content: QrContent, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val close = remember { FocusRequester() }
        val bitmap = remember(content.payload) { qrBitmap(content.payload) }
        LaunchedEffect(Unit) { close.tryFocus() }
        Column(
            Modifier
                .width(420.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(NColors.Surface)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                content.title,
                color = NColors.Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Spacer(Modifier.height(16.dp))
            if (bitmap != null) {
                Image(
                    bitmap.asImageBitmap(),
                    "رمز QR",
                    Modifier.size(240.dp).clip(RoundedCornerShape(12.dp))
                )
            } else {
                Text("تعذر إنشاء الرمز", color = NColors.Muted)
            }
            Spacer(Modifier.height(14.dp))
            Text(content.hint, color = NColors.Text, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            TvButton("إغلاق", onDismiss, Modifier.focusRequester(close), icon = R.drawable.ic_close)
        }
    }
}

// ------------------------------------------------------------------ أدوات

/** ملفات الموقع (شعارات الأقسام، المقدمة) اختيارية: يرجّع 0 إذا لم تُنزَّل وقت البناء. */
@SuppressLint("DiscouragedApi")
fun optionalResource(context: Context, name: String, type: String): Int =
    context.resources.getIdentifier(name, type, context.packageName)

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.US, h, m, s)
    else "%02d:%02d".format(java.util.Locale.US, m, s)
}

/** تطبيع النص العربي للبحث (نفس قاعدة الجوال). */
fun normalizeArabic(s: String): String =
    s.replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
        .replace(Regex("[أإآٱ]"), "ا")
        .replace('ى', 'ي')
        .replace('ة', 'ه')
        .lowercase()
        .trim()

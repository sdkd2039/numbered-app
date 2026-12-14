package com.sutstudio.numberedapp

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.widget.RemoteViews
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * أدوات رسم الويدجت: كل ويدجت تُرسم صورةً واحدة بمقاسها الفعلي (بالـ dp)،
 * فتطابق التصميم تمامًا (حلقات، تدرجات، صور) بدل قيود RemoteViews.
 */
object WidgetColors {
    val GOLD = Color.rgb(212, 180, 131)
    val GOLD_L = Color.rgb(236, 211, 168)
    val TEXT = Color.rgb(246, 247, 250)
    val MUTED = Color.rgb(140, 150, 168)
    val DIM = Color.rgb(95, 104, 120)
    val SOFT = Color.rgb(200, 206, 216)
    val RED = Color.rgb(239, 68, 68)
    val GREEN = Color.rgb(74, 222, 128)
    val DARK = Color.rgb(13, 17, 23)

    fun alpha(color: Int, a: Float): Int =
        Color.argb((a * 255).roundToInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}

/**
 * مقاسات الويدجت الفعلية بالـ dp. في أندرويد 12+ يعطي النظام المقاسات الدقيقة (طولي وعرضي)
 * فنرسم لكل مقاس صورة ويختار النظام المناسبة؛ وفي الأقدم نقدّر المقاس من الحدود.
 */
fun widgetSizesDp(context: Context, widgetId: Int, defW: Float, defH: Float): List<Pair<Float, Float>> {
    if (Build.VERSION.SDK_INT >= 31) {
        try {
            val o = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
            @Suppress("DEPRECATION")
            val sizes = o.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            val list = sizes.orEmpty()
                .filter { it.width >= 40f && it.height >= 40f }
                .map { it.width to it.height }
                .distinct()
                .take(3)
            if (list.isNotEmpty()) return list
        } catch (_: Exception) {
        }
    }
    return listOf(widgetSizeDp(context, widgetId, defW, defH))
}

/** RemoteViews لكل مقاس (أندرويد 12+ يعرض المطابق للمقاس الفعلي فلا يتمدد الرسم ولا تنزاح مناطق اللمس). */
fun responsiveViews(sizes: List<Pair<Float, Float>>, build: (w: Float, h: Float, maxPixels: Float) -> RemoteViews): RemoteViews {
    if (Build.VERSION.SDK_INT >= 31 && sizes.size > 1) {
        val budget = 2_600_000f / sizes.size
        return RemoteViews(sizes.associate { (w, h) -> android.util.SizeF(w, h) to build(w, h, budget) })
    }
    val (w, h) = sizes.first()
    return build(w, h, 1_150_000f)
}

/** مقاس الويدجت الفعلي بالـ dp (العرض والارتفاع حسب اتجاه الشاشة). */
fun widgetSizeDp(context: Context, widgetId: Int, defW: Float, defH: Float): Pair<Float, Float> {
    return try {
        val o = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val w = (if (portrait) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)).toFloat()
        val h = (if (portrait) o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        else o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)).toFloat()
        (if (w >= 60f) w else defW) to (if (h >= 60f) h else defH)
    } catch (_: Exception) {
        defW to defH
    }
}

/** فتح التطبيق على قسم معيّن (remaining / dhikr / live). */
fun openTabIntent(context: Context, tab: String, requestCode: Int): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        action = "com.sutstudio.numberedapp.OPEN_$tab"
        putExtra(MainActivity.EXTRA_OPEN_TAB, tab)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
    return PendingIntent.getActivity(
        context, requestCode, intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class WidgetCanvas(val context: Context, val w: Float, val h: Float, maxPixels: Float = 1_150_000f) {

    /** بكسل لكل dp (نحدّه حتى لا تتجاوز الصورة حدود ذاكرة الويدجت). */
    private val k: Float = run {
        val density = context.resources.displayMetrics.density
        min(density, sqrt(maxPixels / (w * h))).coerceAtLeast(1f)
    }

    val bitmap: Bitmap = Bitmap.createBitmap(
        (w * k).roundToInt().coerceAtLeast(1),
        (h * k).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888
    )
    val canvas = Canvas(bitmap).apply { scale(k, k) }

    val title: Typeface = WidgetText.typeface(context)

    // ---------- الخلفية ----------

    /**
     * خلفية زجاجية: طبقة داكنة شبه شفافة تُظهر الخلفية من ورائها، مع لمعة خفيفة من الأعلى
     * وحدّ فاتح رفيع (مثل ويدجت «الزجاج» المعروفة).
     */
    fun card(radius: Float = 24f, glow: Boolean = true) {
        val r = RectF(0f, 0f, w, h)
        val clip = Path().apply { addRoundRect(r, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        // الزجاج: داكن شفاف
        canvas.drawRect(r, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, Color.argb(150, 28, 32, 46), Color.argb(175, 14, 17, 26), Shader.TileMode.CLAMP)
        })
        // لمعة قطرية من أعلى اليمين
        canvas.drawRect(r, Paint().apply {
            shader = LinearGradient(
                w, 0f, w * 0.35f, h * 0.9f,
                intArrayOf(Color.argb(46, 255, 255, 255), Color.argb(10, 255, 255, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
            )
        })
        if (glow) {
            canvas.drawRect(r, Paint().apply {
                shader = RadialGradient(
                    w * 0.92f, 0f, maxOf(w, h) * 0.6f,
                    WidgetColors.alpha(WidgetColors.GOLD, 0.10f), Color.TRANSPARENT, Shader.TileMode.CLAMP
                )
            })
        }
        canvas.restore()
        // حدّ زجاجي: أفتح في الأعلى
        canvas.drawRoundRect(RectF(0.6f, 0.6f, w - 0.6f, h - 0.6f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            shader = LinearGradient(0f, 0f, 0f, h, Color.argb(80, 255, 255, 255), Color.argb(22, 255, 255, 255), Shader.TileMode.CLAMP)
        })
    }

    // ---------- النصوص ----------

    enum class Align { RIGHT, LEFT, CENTER }

    private fun rtl(s: String) = "‏" + s

    fun paint(size: Float, color: Int, face: Typeface = title) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face
        textSize = size
        this.color = color
    }

    fun measure(s: String, size: Float, face: Typeface = title): Float = paint(size, Color.WHITE, face).measureText(rtl(s))

    /**
     * سطر واحد؛ y هو منتصف السطر. إذا زاد عن maxWidth يصغر الخط حتى 70% ثم يُختصر بـ «…».
     * يعيد عرض النص المرسوم.
     */
    fun text(
        s: String, size: Float, color: Int, x: Float, y: Float,
        align: Align = Align.RIGHT, maxWidth: Float = Float.MAX_VALUE, face: Typeface = title
    ): Float {
        if (s.isEmpty()) return 0f
        val p = paint(size, color, face)
        var str = rtl(s)
        var width = p.measureText(str)
        if (width > maxWidth) {
            p.textSize = maxOf(size * 0.7f, size * maxWidth / width)
            width = p.measureText(str)
            if (width > maxWidth) {
                str = rtl(TextUtils.ellipsize(s, p, maxWidth, TextUtils.TruncateAt.END).toString())
                width = p.measureText(str)
            }
        }
        p.textAlign = when (align) {
            Align.RIGHT -> Paint.Align.RIGHT
            Align.LEFT -> Paint.Align.LEFT
            Align.CENTER -> Paint.Align.CENTER
        }
        val fm = p.fontMetrics
        canvas.drawText(str, x, y - (fm.ascent + fm.descent) / 2f, p)
        return width
    }

    /** نص متعدد الأسطر في الوسط، يصغر تلقائيًا حتى يتسع في الصندوق. */
    fun paragraph(s: String, size: Float, minSize: Float, color: Int, box: RectF, spacing: Float = 1.35f) {
        val p = paint(size, color)
        val width = box.width().roundToInt().coerceAtLeast(10)
        var layout = layout(s, p, width, spacing, Int.MAX_VALUE)
        while (layout.height > box.height() && p.textSize > minSize) {
            p.textSize -= 0.5f
            layout = layout(s, p, width, spacing, Int.MAX_VALUE)
        }
        if (layout.height > box.height() && layout.lineCount > 0) {
            val lines = (box.height() / (layout.height.toFloat() / layout.lineCount)).toInt().coerceAtLeast(1)
            layout = layout(s, p, width, spacing, lines)
        }
        canvas.save()
        canvas.translate(box.left, box.centerY() - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun layout(s: String, p: TextPaint, width: Int, spacing: Float, maxLines: Int): StaticLayout =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            StaticLayout.Builder.obtain(s, 0, s.length, p, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(0f, spacing)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
        } else {
            @Suppress("DEPRECATION")
            StaticLayout(rtl(s), p, width, Layout.Alignment.ALIGN_CENTER, spacing, 0f, false)
        }

    // ---------- الأشكال ----------

    fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    /** حلقة تقدّم تبدأ من الأعلى وتمتلئ مع عقارب الساعة. */
    fun ring(cx: Float, cy: Float, r: Float, frac: Float, color: Int = WidgetColors.GOLD, width: Float = 6f) {
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        canvas.drawOval(rect, stroke(Color.argb(28, 255, 255, 255), width))
        val sweep = 360f * frac.coerceIn(0f, 1f)
        if (sweep > 0.5f) canvas.drawArc(rect, -90f, sweep, false, stroke(color, width))
    }

    /** شريط تقدّم يمتلئ من اليمين. */
    fun bar(x0: Float, y: Float, x1: Float, frac: Float, height: Float = 4f, color: Int = WidgetColors.GOLD) {
        val r = height / 2f
        canvas.drawRoundRect(RectF(x0, y, x1, y + height), r, r, fill(Color.argb(26, 255, 255, 255)))
        val f = frac.coerceIn(0f, 1f)
        if (f > 0f) canvas.drawRoundRect(RectF(x1 - (x1 - x0) * f, y, x1, y + height), r, r, fill(color))
    }

    fun chevron(cx: Float, cy: Float, pointRight: Boolean, color: Int, size: Float = 6f, width: Float = 2f) {
        val s = if (pointRight) 1f else -1f
        val path = Path().apply {
            moveTo(cx - size * 0.5f * s, cy - size)
            lineTo(cx + size * 0.5f * s, cy)
            lineTo(cx - size * 0.5f * s, cy + size)
        }
        canvas.drawPath(path, stroke(color, width))
    }

    fun chevronDown(cx: Float, cy: Float, color: Int, size: Float = 4f) {
        val path = Path().apply {
            moveTo(cx - size, cy - size * 0.5f); lineTo(cx, cy + size * 0.5f); lineTo(cx + size, cy - size * 0.5f)
        }
        canvas.drawPath(path, stroke(color, 1.6f))
    }

    /** زر دائري شفاف. */
    fun circleButton(cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r, fill(Color.argb(16, 255, 255, 255)))
        canvas.drawCircle(cx, cy, r, stroke(Color.argb(32, 255, 255, 255), 1f))
    }

    /** أيقونة التصفير (سهم دائري). */
    fun resetIcon(cx: Float, cy: Float, color: Int, r: Float = 7f) {
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 50f, 290f, false, stroke(color, 1.8f))
        val path = Path().apply {
            moveTo(cx + r * 1.0f, cy - r * 1.3f)
            lineTo(cx + r * 1.3f, cy - r * 0.25f)
            lineTo(cx + r * 0.25f, cy - r * 0.45f)
            close()
        }
        canvas.drawPath(path, fill(color))
    }

    /** أيقونة البث الحمراء: نقطة وموجتان على كل جانب. */
    fun liveIcon(cx: Float, cy: Float, scale: Float = 1f) {
        val p = stroke(WidgetColors.RED, 2f * scale)
        for (r in floatArrayOf(11f * scale, 16f * scale)) {
            val rect = RectF(cx - r, cy - r, cx + r, cy + r)
            canvas.drawArc(rect, 135f, 90f, false, p)
            canvas.drawArc(rect, -45f, 90f, false, p)
        }
        canvas.drawCircle(cx, cy, 5f * scale, fill(WidgetColors.RED))
    }

    /** شارة «مباشر» الحمراء، x هو طرفها الأيمن. */
    fun liveBadge(right: Float, cy: Float, size: Float = 9.5f) {
        val tw = measure("مباشر", size)
        val wBadge = tw + 26f
        val r = RectF(right - wBadge, cy - 10f, right, cy + 10f)
        canvas.drawRoundRect(r, 10f, 10f, fill(WidgetColors.RED))
        canvas.drawCircle(right - 9f, cy, 3f, fill(Color.WHITE))
        text("مباشر", size, Color.WHITE, right - 16f, cy)
    }

    fun playButton(cx: Float, cy: Float, r: Float = 13f) {
        canvas.drawCircle(cx, cy, r, fill(WidgetColors.GOLD))
        val path = Path().apply {
            moveTo(cx - r * 0.3f, cy - r * 0.45f)
            lineTo(cx - r * 0.3f, cy + r * 0.45f)
            lineTo(cx + r * 0.48f, cy)
            close()
        }
        canvas.drawPath(path, fill(WidgetColors.DARK))
    }

    // ---------- الصور ----------

    /** صورة تملأ المستطيل (قص من الوسط) بزوايا دائرية، مع تدرج داكن اختياري من الأسفل. */
    fun image(bmp: Bitmap, dst: RectF, radius: Float, shade: Boolean = false, circle: Boolean = false) {
        val srcRatio = bmp.width.toFloat() / bmp.height
        val dstRatio = dst.width() / dst.height()
        val src = if (srcRatio > dstRatio) {
            val sw = (bmp.height * dstRatio).roundToInt()
            Rect((bmp.width - sw) / 2, 0, (bmp.width + sw) / 2, bmp.height)
        } else {
            val sh = (bmp.width / dstRatio).roundToInt()
            Rect(0, (bmp.height - sh) / 2, bmp.width, (bmp.height + sh) / 2)
        }
        canvas.save()
        val clip = Path().apply {
            if (circle) addOval(dst, Path.Direction.CW) else addRoundRect(dst, radius, radius, Path.Direction.CW)
        }
        canvas.clipPath(clip)
        canvas.drawBitmap(bmp, src, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        if (shade) {
            canvas.drawRect(dst, Paint().apply {
                shader = LinearGradient(
                    0f, dst.top + dst.height() * 0.25f, 0f, dst.bottom,
                    Color.TRANSPARENT, Color.argb(235, 10, 13, 18), Shader.TileMode.CLAMP
                )
            })
        }
        canvas.restore()
    }

    /** شعار من موارد التطبيق بارتفاع محدد؛ right هو طرفه الأيمن. يعيد عرضه. */
    fun logo(res: Int, right: Float, top: Float, height: Float, alpha: Float = 0.9f): Float {
        val bmp = loadResource(context, res) ?: return 0f
        val width = height * bmp.width / bmp.height
        canvas.drawBitmap(
            bmp, null, RectF(right - width, top, right, top + height),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { this.alpha = (alpha * 255).toInt() }
        )
        return width
    }

    companion object {
        const val MAX_PIXELS = 1_150_000f
        private val resCache = HashMap<Int, Bitmap>()

        fun loadResource(context: Context, res: Int): Bitmap? = synchronized(resCache) {
            resCache[res] ?: BitmapFactory.decodeResource(
                context.resources, res, BitmapFactory.Options().apply { inScaled = false }
            )?.also { resCache[res] = it }
        }
    }
}

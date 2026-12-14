package com.sutstudio.numberedapp

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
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
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * بطاقات صور للمشاركة (المتبقي والذكر) بهوية معدودات:
 * خلفية داكنة، لمسات ذهبية، شعار القسم في الأعلى وشعار معدودات في الأسفل.
 */
object ShareImage {

    private const val W = 1080
    private const val H = 1350

    private val BG_TOP = Color.parseColor("#161B22")
    private val BG_BOTTOM = Color.parseColor("#0D1117")
    private val SURFACE = Color.parseColor("#1F2630")
    private val GOLD = Color.parseColor("#C5A880")
    private val TEXT = Color.parseColor("#F8FAFC")
    private val MUTED = Color.parseColor("#94A3B8")

    // ---------- المتبقي ----------

    suspend fun shareRemaining(
        context: Context,
        name: String,
        dateLine: String,
        days: Long,
        hours: Long,
        minutes: Long,
        caption: String
    ) {
        val file = withContext(Dispatchers.Default) {
            val (bmp, canvas) = base(context, R.drawable.residual)
            val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = WidgetText.typeface(context) }

            var y = 360f
            y += drawCentered(canvas, "المتبقي على", title.sized(46f, GOLD), y, 900)
            y += 6f
            y += drawCentered(canvas, name, title.sized(86f, TEXT), y, 940)
            y += 60f

            // ثلاث خانات: اليوم يمينًا ثم الساعة ثم الدقيقة
            val box = 270f
            val gap = 36f
            val startX = (W - (box * 3 + gap * 2)) / 2f
            val values = listOf(minutes to "دقيقة", hours to "ساعة", days to "يوم")
            values.forEachIndexed { i, (v, label) ->
                val left = startX + i * (box + gap)
                val r = RectF(left, y, left + box, y + box)
                val isDays = i == 2
                canvas.drawRoundRect(r, 44f, 44f, fill(if (isDays) withAlpha(GOLD, 0.16f) else SURFACE))
                canvas.drawRoundRect(r, 44f, 44f, stroke(withAlpha(GOLD, if (isDays) 0.7f else 0.28f), 3f))
                val num = title.sized(if (v >= 1000) 96f else 120f, if (isDays) GOLD else TEXT)
                drawAt(canvas, v.toString(), num, r.centerX(), y + box * 0.42f, box.toInt())
                drawAt(canvas, label, title.sized(40f, MUTED), r.centerX(), y + box * 0.80f, box.toInt())
            }
            y += box + 54f

            if (dateLine.isNotBlank()) {
                y += drawCentered(canvas, dateLine, title.sized(36f, MUTED), y, 960)
                y += 22f
            }
            drawCentered(
                canvas,
                "نسأل الله أن يبلغنا إياه ونحن بصحة وعافية",
                title.sized(38f, withAlpha(TEXT, 0.85f)),
                y, 960
            )
            save(context, bmp, "remaining")
        }
        send(context, file, caption)
    }

    // ---------- الذكر ----------

    suspend fun shareDhikr(context: Context, category: String, text: String, repeat: Int, caption: String) {
        val file = withContext(Dispatchers.Default) {
            val (bmp, canvas) = base(context, R.drawable.male)
            val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = WidgetText.typeface(context) }

            val heading = if (category.startsWith("أذكار")) category
            else if (category == "منوعة") "أذكار منوعة" else "أذكار $category"
            drawCentered(canvas, heading, title.sized(64f, GOLD), 350f, 900)

            // لوحة النص: يصغر الخط تلقائيًا حتى يتسع النص
            val panel = RectF(90f, 470f, W - 90f, 1040f)
            canvas.drawRoundRect(panel, 48f, 48f, fill(withAlpha(SURFACE, 0.9f)))
            canvas.drawRoundRect(panel, 48f, 48f, stroke(withAlpha(GOLD, 0.25f), 3f))
            val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = TEXT
            }
            val innerW = (panel.width() - 100f).toInt()
            val innerH = panel.height() - 80f
            var size = 58f
            var layout = layout(text, body.also { it.textSize = size }, innerW, Int.MAX_VALUE, 1.45f)
            while (layout.height > innerH && size > 22f) {
                size -= 2f
                layout = layout(text, body.also { it.textSize = size }, innerW, Int.MAX_VALUE, 1.45f)
            }
            val maxLines = (innerH / (layout.height.toFloat() / layout.lineCount)).toInt().coerceAtLeast(1)
            if (layout.height > innerH) layout = layout(text, body, innerW, maxLines, 1.45f)
            canvas.save()
            canvas.translate(panel.left + 50f, panel.centerY() - layout.height / 2f)
            layout.draw(canvas)
            canvas.restore()

            // شارة عدد التكرار
            val pillText = when (repeat) {
                1 -> "مرة واحدة"
                2 -> "مرتان"
                in 3..10 -> "$repeat مرات"
                else -> "$repeat مرة"
            }
            val pill = title.sized(40f, GOLD)
            val pw = pill.measureText(pillText) + 90f
            val pr = RectF((W - pw) / 2f, 1080f, (W + pw) / 2f, 1160f)
            canvas.drawRoundRect(pr, 40f, 40f, fill(withAlpha(GOLD, 0.14f)))
            canvas.drawRoundRect(pr, 40f, 40f, stroke(withAlpha(GOLD, 0.55f), 2.5f))
            drawAt(canvas, pillText, pill, pr.centerX(), pr.centerY(), pw.toInt())
            save(context, bmp, "dhikr")
        }
        send(context, file, caption)
    }

    // ---------- أدوات الرسم ----------

    /** الخلفية والإطار وشعار القسم في الأعلى وشعار معدودات في الأسفل. */
    private fun base(context: Context, sectionLogo: Int): Pair<Bitmap, Canvas> {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, H.toFloat(), BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP)
        })
        // توهج ذهبي هادئ خلف الشعار
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply {
            shader = RadialGradient(
                W / 2f, 170f, 520f,
                withAlpha(GOLD, 0.20f), Color.TRANSPARENT, Shader.TileMode.CLAMP
            )
        })
        val frame = RectF(36f, 36f, W - 36f, H - 36f)
        c.drawRoundRect(frame, 56f, 56f, stroke(withAlpha(GOLD, 0.22f), 3f))

        drawLogo(context, c, sectionLogo, RectF(W / 2f - 230f, 80f, W / 2f + 230f, 300f))

        // التذييل: خط فاصل ثم شعار معدودات والرابط
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                200f, 0f, W - 200f, 0f,
                intArrayOf(Color.TRANSPARENT, withAlpha(GOLD, 0.5f), Color.TRANSPARENT), null,
                Shader.TileMode.CLAMP
            )
            strokeWidth = 2f
        }
        c.drawLine(200f, 1196f, W - 200f, 1196f, line)
        drawLogo(context, c, R.drawable.numbered, RectF(W / 2f - 150f, 1190f, W / 2f + 150f, 1300f))
        return bmp to c
    }

    private fun drawLogo(context: Context, canvas: Canvas, res: Int, box: RectF) {
        val opts = BitmapFactory.Options().apply { inScaled = false; inSampleSize = 2 }
        val logo = BitmapFactory.decodeResource(context.resources, res, opts) ?: return
        val scale = minOf(box.width() / logo.width, box.height() / logo.height)
        val w = logo.width * scale
        val h = logo.height * scale
        val dst = RectF(box.centerX() - w / 2f, box.centerY() - h / 2f, box.centerX() + w / 2f, box.centerY() + h / 2f)
        canvas.drawBitmap(logo, Rect(0, 0, logo.width, logo.height), dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        logo.recycle()
    }

    /** يرسم النص في المنتصف ويعيد ارتفاعه. */
    private fun drawCentered(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        top: Float,
        width: Int,
        cx: Float = W / 2f,
        maxLines: Int = 2
    ): Float {
        val l = layout(text, paint, width, maxLines, 1.1f)
        canvas.save()
        canvas.translate(cx - width / 2f, top)
        l.draw(canvas)
        canvas.restore()
        return l.height.toFloat()
    }

    /** يرسم سطرًا واحدًا ومنتصفه عند (cx, cy). */
    private fun drawAt(canvas: Canvas, text: String, paint: TextPaint, cx: Float, cy: Float, width: Int) {
        val l = layout(text, paint, width, 1, 1f)
        canvas.save()
        canvas.translate(cx - width / 2f, cy - l.height / 2f)
        l.draw(canvas)
        canvas.restore()
    }

    private fun layout(text: String, paint: TextPaint, width: Int, maxLines: Int, spacing: Float): StaticLayout =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setLineSpacing(0f, spacing)
                .setIncludePad(true)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
        } else {
            @Suppress("DEPRECATION")
            StaticLayout(text, paint, width, Layout.Alignment.ALIGN_CENTER, spacing, 0f, true)
        }

    private fun TextPaint.sized(size: Float, color: Int): TextPaint =
        TextPaint(this).apply { textSize = size; this.color = color }

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = width
    }

    private fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    // ---------- الحفظ والمشاركة ----------

    private fun save(context: Context, bmp: Bitmap, prefix: String): File {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        // نحذف الصور القديمة حتى لا تتراكم
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "$prefix-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    private fun send(context: Context, file: File, caption: String) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "مشاركة الصورة"))
        } catch (_: Exception) {
            Toast.makeText(context, "تعذرت مشاركة الصورة", Toast.LENGTH_SHORT).show()
        }
    }
}

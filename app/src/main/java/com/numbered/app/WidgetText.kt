package com.sutstudio.numberedapp

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.widget.RemoteViews
import kotlin.math.ceil
import kotlin.math.min

/**
 * يرسم نصوص الويدجت بخط "The Year of Handicrafts" كصورة،
 * فيظهر بنفس الشكل على كل الأجهزة مهما كان خط الجهاز.
 *
 * الصورة شفافة (قناع ALPHA_8) واللون يأتي من android:tint في ملف التصميم،
 * وهذا يجعل حجمها ربع حجم الصورة الملونة.
 */
object WidgetText {

    private const val FONT_ASSET = "fonts/year_of_handicrafts_bold.otf"

    @Volatile
    private var cachedTypeface: Typeface? = null

    private fun typeface(context: Context): Typeface {
        cachedTypeface?.let { return it }
        val tf = try {
            Typeface.createFromAsset(context.applicationContext.assets, FONT_ASSET)
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }
        cachedTypeface = tf
        return tf
    }

    /** عرض الويدجت الحالي بالـ dp (عرض الوضع الطولي)، مع قيمة افتراضية. */
    fun widgetWidthDp(context: Context, widgetId: Int, fallback: Int = 250): Int {
        return try {
            val w = AppWidgetManager.getInstance(context)
                .getAppWidgetOptions(widgetId)
                .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            if (w > 0) w else fallback
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * يضع [text] في ImageView رقمه [viewId] بالخط الخاص.
     * [maxWidthDp]: أقصى عرض للنص، وإذا زاد يُختصر بـ "…" (أو يُلف لعدة أسطر حسب [maxLines]).
     */
    fun set(
        context: Context,
        views: RemoteViews,
        viewId: Int,
        text: CharSequence,
        sizeSp: Float,
        maxWidthDp: Float,
        maxLines: Int = 1,
        lineSpacingDp: Float = 0f
    ) {
        views.setContentDescription(viewId, text)
        views.setImageViewBitmap(
            viewId,
            render(context, text, sizeSp, maxWidthDp, maxLines, lineSpacingDp)
        )
    }

    private fun render(
        context: Context,
        text: CharSequence,
        sizeSp: Float,
        maxWidthDp: Float,
        maxLines: Int,
        lineSpacingDp: Float
    ): Bitmap {
        val metrics = context.resources.displayMetrics

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = typeface(context)
            color = Color.BLACK
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
        }

        val maxWidthPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, maxWidthDp, metrics)
            .toInt().coerceAtLeast(1)
        val spacingPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, lineSpacingDp, metrics)

        val content: CharSequence = text.ifEmpty { " " }
        val desired = ceil(Layout.getDesiredWidth(content, paint)).toInt() + 2
        val width = if (maxLines == 1) min(desired, maxWidthPx) else maxWidthPx

        val layout: StaticLayout =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                StaticLayout.Builder.obtain(content, 0, content.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                    .setLineSpacing(spacingPx, 1f)
                    .setIncludePad(true)
                    .setMaxLines(maxLines)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .build()
            } else {
                val shown = if (maxLines == 1)
                    TextUtils.ellipsize(content, paint, width.toFloat(), TextUtils.TruncateAt.END)
                else content
                @Suppress("DEPRECATION")
                StaticLayout(shown, paint, width, Layout.Alignment.ALIGN_CENTER, 1f, spacingPx, true)
            }

        val lines = min(layout.lineCount, maxLines).coerceAtLeast(1)
        val height = layout.getLineBottom(lines - 1).coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        bitmap.density = metrics.densityDpi
        val canvas = Canvas(bitmap)
        canvas.clipRect(0, 0, width, height)
        layout.draw(canvas)
        return bitmap
    }
}

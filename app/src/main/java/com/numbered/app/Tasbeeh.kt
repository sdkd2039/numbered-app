package com.sutstudio.numberedapp

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.RemoteViews
import com.sutstudio.numberedapp.WidgetCanvas.Align
import com.sutstudio.numberedapp.WidgetColors.GOLD
import com.sutstudio.numberedapp.WidgetColors.GOLD_L
import com.sutstudio.numberedapp.WidgetColors.MUTED
import kotlin.math.min

/**
 * المسبحة الإلكترونية (ويدجت «الذكر – مربع»):
 * شاشة رقمية للعدد، وزر كبير للتسبيح، وزر صغير للتصفير.
 * لمس الذِّكر في الأعلى يبدّل بين التسبيحات، ولكل تسبيحة عدّادها.
 * كل 33 تسبيحة دورة، مع اهتزاز خفيف عند كل لمسة وأطول عند تمام الدورة.
 */
object Tasbeeh {

    private const val ROUND = 33
    private val PHRASES = listOf(
        "سبحان الله",
        "الحمد لله",
        "الله أكبر",
        "لا إله إلا الله",
        "أستغفر الله",
        "اللهم صلِّ على محمد"
    )

    private fun prefs(context: Context) = context.getSharedPreferences(DhikrWidgets.PREFS, Context.MODE_PRIVATE)
    private fun phraseKey(id: Int) = "tasbeeh_phrase_$id"
    private fun countKey(id: Int, phrase: Int) = "tasbeeh_count_${id}_$phrase"

    private fun phrase(context: Context, id: Int) = prefs(context).getInt(phraseKey(id), 0).coerceIn(0, PHRASES.lastIndex)
    private fun count(context: Context, id: Int) = prefs(context).getInt(countKey(id, phrase(context, id)), 0)

    fun tap(context: Context, id: Int) {
        val p = phrase(context, id)
        val n = count(context, id) + 1
        prefs(context).edit().putInt(countKey(id, p), n).apply()
        vibrate(context, if (n % ROUND == 0) 140L else 18L)
        update(context, id)
    }

    fun nextPhrase(context: Context, id: Int) {
        prefs(context).edit().putInt(phraseKey(id), (phrase(context, id) + 1) % PHRASES.size).apply()
        update(context, id)
    }

    fun reset(context: Context, id: Int) {
        prefs(context).edit().putInt(countKey(id, phrase(context, id)), 0).apply()
        vibrate(context, 40L)
        update(context, id)
    }

    private fun vibrate(context: Context, ms: Long) {
        try {
            val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            else @Suppress("DEPRECATION") v.vibrate(ms)
        } catch (_: Exception) {
        }
    }

    private fun update(context: Context, id: Int) {
        try {
            AppWidgetManager.getInstance(context).updateAppWidget(id, buildViews(context, id, null))
        } catch (_: Exception) {
        }
    }

    fun buildViews(context: Context, id: Int, size: Pair<Float, Float>?): RemoteViews {
        val p = phrase(context, id)
        val n = count(context, id)
        val sizes = size?.let { listOf(it) } ?: widgetSizesDp(context, id, 170f, 170f)
        return responsiveViews(sizes) { w, h, budget ->
            val c = WidgetCanvas(context, w, h, budget)
            draw(c, PHRASES[p], n)
            RemoteViews(context.packageName, R.layout.widget_tasbeeh).apply {
                setImageViewBitmap(R.id.dhikr_image, c.bitmap)
                setContentDescription(R.id.dhikr_image, "المسبحة: ${PHRASES[p]} — $n")
                setOnClickPendingIntent(R.id.dhikr_category, DhikrWidgets.action(context, true, DhikrWidgets.ACTION_CATEGORY, id))
                setOnClickPendingIntent(R.id.dhikr_counter, DhikrWidgets.action(context, true, DhikrWidgets.ACTION_INCREMENT, id))
                setOnClickPendingIntent(R.id.dhikr_reset, DhikrWidgets.action(context, true, DhikrWidgets.ACTION_RESET, id))
            }
        }
    }

    private fun draw(c: WidgetCanvas, phrase: String, n: Int) {
        val w = c.w
        val h = c.h
        c.card()

        // الذِّكر في الأعلى (لمسة تبدّله)
        c.text(phrase, 13f, GOLD_L, w / 2f, 24f, Align.CENTER, w - 56f)
        c.chevron(18f, 24f, pointRight = false, color = WidgetColors.alpha(GOLD, 0.7f), size = 4f, width = 1.6f)
        c.chevron(w - 18f, 24f, pointRight = true, color = WidgetColors.alpha(GOLD, 0.7f), size = 4f, width = 1.6f)

        // الشاشة الرقمية
        val lcdH = (h * 0.26f).coerceIn(42f, 70f)
        val lcd = RectF(16f, 42f, w - 16f, 42f + lcdH)
        c.canvas.drawRoundRect(lcd, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, lcd.top, 0f, lcd.bottom, Color.rgb(8, 11, 9), Color.rgb(16, 21, 17), Shader.TileMode.CLAMP)
        })
        c.canvas.drawRoundRect(lcd, 12f, 12f, c.stroke(WidgetColors.alpha(GOLD, 0.28f), 1.2f))
        val digit = min(lcdH * 0.66f, lcd.width() / 3.4f)
        val shown = (n % 10000).toString().padStart(4, '0')
        val digitsRight = lcd.right - 14f
        // أرقام باهتة خلف العدد مثل شاشات المسابح
        c.text("8888", digit, Color.argb(20, 242, 213, 154), digitsRight, lcd.centerY(), Align.RIGHT, face = c.title)
        c.text(shown, digit, Color.rgb(242, 213, 154), digitsRight, lcd.centerY(), Align.RIGHT)
        val rounds = n / ROUND
        if (rounds > 0) c.text("×$rounds", 10f, WidgetColors.alpha(GOLD, 0.8f), lcd.left + 10f, lcd.bottom - 11f, Align.LEFT)

        // زر التسبيح الكبير مع حلقة الدورة
        val top = lcd.bottom + 10f
        val bottom = h - 10f
        val r = min(w * 0.30f, (bottom - top) / 2f - 7f).coerceAtLeast(16f)
        val cx = w / 2f
        val cy = (top + bottom) / 2f
        c.ring(cx, cy, r + 6f, (n % ROUND).toFloat() / ROUND, GOLD, 3.5f)
        c.canvas.drawCircle(cx, cy + 2f, r, c.fill(Color.argb(90, 0, 0, 0)))
        c.canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx - r * 0.3f, cy - r * 0.35f, r * 1.4f,
                Color.rgb(244, 222, 178), Color.rgb(150, 118, 76), Shader.TileMode.CLAMP
            )
        })
        c.canvas.drawCircle(cx, cy, r - 1f, c.stroke(Color.argb(70, 255, 255, 255), 1.2f))
        c.text("${n % ROUND} / $ROUND", (r * 0.28f).coerceIn(9f, 14f), Color.argb(170, 13, 17, 23), cx, cy, Align.CENTER)

        // زر التصفير الصغير (أسفل اليسار)
        if (w >= 130f) {
            c.circleButton(24f, h - 24f, 13f)
            c.resetIcon(24f, h - 24f, MUTED, 6f)
        }
    }
}

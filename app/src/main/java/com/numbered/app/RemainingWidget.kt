package com.sutstudio.numberedapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.RemoteViews
import com.sutstudio.numberedapp.WidgetCanvas.Align
import com.sutstudio.numberedapp.WidgetColors.DIM
import com.sutstudio.numberedapp.WidgetColors.GOLD
import com.sutstudio.numberedapp.WidgetColors.GOLD_L
import com.sutstudio.numberedapp.WidgetColors.MUTED
import com.sutstudio.numberedapp.WidgetColors.SOFT
import com.sutstudio.numberedapp.WidgetColors.TEXT
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.DiskCache
import com.sutstudio.numberedapp.data.Http
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * ويدجت «المتبقي» بثلاثة أشكال:
 * - RemainingWidget: «حلقة» (عريض) — الأيام داخل حلقة التقدّم، والساعات والدقائق رقميًا.
 * - RemainingCounterWidget: «عدّاد» (عريض) — يوم : ساعة : دقيقة بأرقام كبيرة.
 * - RemainingSquareWidget: مربع.
 * المواعيد من ورقة «المتبقي» (تُحدَّث كل 6 ساعات)، والضغط يفتح قسم المتبقي.
 */
abstract class RemainingBaseWidget : AppWidgetProvider() {

    abstract val style: RemainingWidgets.Style

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { RemainingWidgets.update(context, style, it) }
        RemainingWidgets.scheduleNext(context)
        RemainingWidgets.syncSheetIfStale(context, this)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        super.onAppWidgetOptionsChanged(context, manager, id, options)
        RemainingWidgets.update(context, style, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED,
            RemainingWidgets.ACTION_REFRESH -> {
                RemainingWidgets.refreshAll(context)
                RemainingWidgets.scheduleNext(context)
                RemainingWidgets.syncSheetIfStale(context, this)
            }
        }
    }
}

class RemainingWidget : RemainingBaseWidget() {
    override val style = RemainingWidgets.Style.RING
}

class RemainingCounterWidget : RemainingBaseWidget() {
    override val style = RemainingWidgets.Style.COUNTER
}

class RemainingSquareWidget : RemainingBaseWidget() {
    override val style = RemainingWidgets.Style.SQUARE
}

object RemainingWidgets {

    enum class Style { RING, COUNTER, SQUARE }

    const val ACTION_REFRESH = "com.sutstudio.numberedapp.action.REMAINING_REFRESH"
    private const val PREFS = "remaining_widget"
    private const val KEY_LAST_SYNC = "last_sheet_sync"
    private const val SYNC_INTERVAL = 6 * 60 * 60_000L
    private const val RETRY_AFTER = 30 * 60_000L

    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR

    private fun classOf(style: Style) = when (style) {
        Style.RING -> RemainingWidget::class.java
        Style.COUNTER -> RemainingCounterWidget::class.java
        Style.SQUARE -> RemainingSquareWidget::class.java
    }

    /** إعادة رسم كل ويدجت المتبقي بأشكالها الثلاثة. */
    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        var any = false
        Style.entries.forEach { style ->
            manager.getAppWidgetIds(ComponentName(context, classOf(style))).forEach {
                update(context, style, it); any = true
            }
        }
        if (any) scheduleNext(context)
    }

    fun update(context: Context, style: Style, widgetId: Int) {
        try {
            AppWidgetManager.getInstance(context).updateAppWidget(widgetId, buildViews(context, style, widgetId))
        } catch (_: Exception) {
        }
    }

    /** يبني شكل الويدجت لكل مقاس فعلي (يُستخدم أيضًا في اختبار الرسم). */
    fun buildViews(context: Context, style: Style, widgetId: Int, size: Pair<Float, Float>? = null): RemoteViews {
        val (defW, defH) = if (style == Style.SQUARE) 170f to 170f else 340f to 160f
        val sizes = size?.let { listOf(it) } ?: widgetSizesDp(context, widgetId, defW, defH)
        val now = System.currentTimeMillis()
        val next = RemainingRepository.nextUpcoming(context, now)
        val prev = next?.let { RemainingRepository.previousEvent(context, it) }
        val state = State.of(next, prev, now)
        return responsiveViews(sizes) { w, h, budget ->
            val c = WidgetCanvas(context, w, h, budget)
            c.card()
            when (style) {
                Style.RING -> drawRing(c, state)
                Style.COUNTER -> drawCounter(c, state)
                Style.SQUARE -> drawSquare(c, state)
            }
            RemoteViews(context.packageName, R.layout.widget_canvas).apply {
                setImageViewBitmap(R.id.widget_image, c.bitmap)
                setContentDescription(
                    R.id.widget_image,
                    if (state.name.isEmpty()) "المتبقي"
                    else "المتبقي على ${state.name}: ${state.days} يوم و ${state.hours} ساعة و ${state.minutes} دقيقة"
                )
                setOnClickPendingIntent(R.id.widget_root, openTabIntent(context, "remaining", 7100 + style.ordinal))
            }
        }
    }

    /** ما يُعرض: اسم المناسبة والوقت المتبقي ونسبة التقدّم منذ المناسبة السابقة. */
    private class State(
        val name: String, val hijri: String, val gregorian: String,
        val days: Long, val hours: Long, val minutes: Long, val progress: Float
    ) {
        companion object {
            fun of(next: RemainingItem?, prev: RemainingItem?, now: Long): State {
                if (next == null) return State("", "", "", 0, 0, 0, 0f)
                val left = (next.gregorianMillis - now).coerceAtLeast(0L)
                // بداية العدّ: المناسبة السابقة، وإن لم توجد نفترض 120 يومًا قبل المناسبة
                val start = prev?.gregorianMillis?.takeIf { it < next.gregorianMillis } ?: (next.gregorianMillis - 120 * DAY)
                val progress = ((now - start).toFloat() / (next.gregorianMillis - start)).coerceIn(0f, 1f)
                return State(
                    displayName(next.name), next.hijriDate, next.gregorianDate,
                    left / DAY, (left % DAY) / HOUR, (left % HOUR) / MINUTE, progress
                )
            }
        }
    }

    private fun displayName(name: String): String = when {
        name.contains("رمضان") -> "شهر رمضان"
        name.contains("الفطر") -> "عيد الفطر"
        name.contains("الأضحى") || name.contains("الاضحى") -> "عيد الأضحى"
        name.contains("عشر") -> "عشر ذي الحجة"
        else -> name
    }

    private fun two(n: Long) = n.toString().padStart(2, '0')

    /** التصميم مرسوم على مقاس مرجعي، ويُكبَّر أو يُصغَّر بالتناسب ليملأ الويدجت. */
    private inline fun scaled(c: WidgetCanvas, baseW: Float, baseH: Float, draw: (W: Float, H: Float) -> Unit) {
        val s = min(c.w / baseW, c.h / baseH)
        c.canvas.save()
        c.canvas.scale(s, s)
        draw(c.w / s, c.h / s)
        c.canvas.restore()
    }

    // ---------- الحلقة ----------
    // عريض: الحلقة يمينًا والنصوص يسارها. مرتفع: الاسم في الأعلى والحلقة والوقت في الوسط والتاريخ في الأسفل.

    private fun drawRing(c: WidgetCanvas, st: State) {
        val tall = c.h / c.w > 0.62f
        if (!tall) scaled(c, 360f, 160f) { W, H -> ringWide(c, st, W, H) }
        else scaled(c, 300f, 230f) { W, H -> ringTall(c, st, W, H) }
    }

    private fun ringDays(c: WidgetCanvas, st: State, cx: Float, cy: Float, r: Float) {
        c.ring(cx, cy, r, st.progress, width = (r * 0.11f).coerceIn(5f, 9f))
        c.text(st.days.toString(), if (st.days >= 100) r * 0.56f else r * 0.68f, GOLD_L, cx, cy - r * 0.12f, Align.CENTER)
        c.text("يوم", (r * 0.2f).coerceIn(11f, 15f), GOLD, cx, cy + r * 0.44f, Align.CENTER)
    }

    /** الساعات : الدقائق رقميًا، (cx, cy) منتصف الرقمين. */
    private fun hoursMinutes(c: WidgetCanvas, st: State, cx: Float, cy: Float, size: Float) {
        val gap = size * 1.15f
        val hx = cx + gap
        val mx = cx - gap
        c.text(two(st.hours), size, TEXT, hx, cy, Align.CENTER)
        c.text("ساعة", size * 0.3f, MUTED, hx, cy + size * 0.78f, Align.CENTER)
        c.text(":", size * 0.8f, Color.argb(80, 255, 255, 255), cx, cy - size * 0.1f, Align.CENTER)
        c.text(two(st.minutes), size, TEXT, mx, cy, Align.CENTER)
        c.text("دقيقة", size * 0.3f, MUTED, mx, cy + size * 0.78f, Align.CENTER)
    }

    private fun ringWide(c: WidgetCanvas, st: State, W: Float, H: Float) {
        val r = min(H / 2f - 20f, 60f)
        val cx = W - 20f - r
        val cy = H / 2f
        ringDays(c, st, cx, cy, r)
        val right = cx - r - 22f
        val textW = right - 20f
        val logoW = if (W > 300f) c.logo(R.drawable.widget_logo_remaining, 20f + 72f, 16f, 18f, 0.6f) else 0f
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة قادمة", 15f, TEXT, right, cy, maxWidth = textW)
            return
        }
        c.text("المتبقي على", 11f, MUTED, right, cy - 50f, maxWidth = textW - logoW)
        c.text(st.name, 22f, TEXT, right, cy - 24f, maxWidth = textW)
        hoursMinutes(c, st, right - 58f, cy + 18f, 30f)
        c.text("${st.hijri}  ·  ${st.gregorian}", 9.5f, DIM, right, cy + 63f, maxWidth = textW)
    }

    private fun ringTall(c: WidgetCanvas, st: State, W: Float, H: Float) {
        val right = W - 22f
        c.logo(R.drawable.widget_logo_remaining, 22f + 72f, 18f, 18f, 0.6f)
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة قادمة", 16f, TEXT, W / 2f, H / 2f, Align.CENTER)
            return
        }
        c.text("المتبقي على", 11f, MUTED, right, 26f, maxWidth = W - 130f)
        c.text(st.name, 24f, TEXT, right, 54f, maxWidth = W - 44f)
        // المنطقة الوسطى: الحلقة يمينًا والساعات والدقائق يسارها
        val top = 76f
        val bottom = H - 34f
        val r = min((bottom - top) / 2f - 4f, W * 0.23f)
        val cx = right - r
        val cy = (top + bottom) / 2f
        ringDays(c, st, cx, cy, r)
        val leftCenter = (22f + (cx - r - 12f)) / 2f
        hoursMinutes(c, st, leftCenter, cy - 6f, min(34f, (cx - r - 34f) / 3.4f))
        c.text("${st.hijri}  ·  ${st.gregorian}", 10f, DIM, W / 2f, H - 18f, Align.CENTER, W - 44f)
    }

    // ---------- العدّاد ----------

    private fun drawCounter(c: WidgetCanvas, st: State) {
        val tall = c.h / c.w > 0.62f
        if (!tall) scaled(c, 360f, 160f) { W, H -> counter(c, st, W, H, false) }
        else scaled(c, 300f, 230f) { W, H -> counter(c, st, W, H, true) }
    }

    private fun counter(c: WidgetCanvas, st: State, W: Float, H: Float, tall: Boolean) {
        val right = W - 22f
        val left = 22f
        val logoW = c.logo(R.drawable.widget_logo_remaining, left + 72f, 16f, 18f, 0.6f)
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة قادمة", 16f, TEXT, W / 2f, H / 2f, Align.CENTER)
            return
        }
        if (tall) {
            c.text("المتبقي على", 11f, MUTED, right, 26f, maxWidth = right - left - logoW - 10f)
            c.text(st.name, 22f, TEXT, right, 52f, maxWidth = right - left)
        } else {
            c.text("المتبقي على ${st.name}", 13f, TEXT, right, 27f, maxWidth = right - left - logoW - 10f)
        }
        val colW = (right - left) / 3f
        val top = if (tall) 72f else 44f
        val barY = H - 40f
        val numSize = min(if (tall) 52f else 44f, (barY - top) * 0.5f)
        val numY = top + (barY - top) * 0.42f
        val cols = listOf(
            Triple(st.days.toString(), "يوم", true),
            Triple(two(st.hours), "ساعة", false),
            Triple(two(st.minutes), "دقيقة", false)
        )
        cols.forEachIndexed { i, (num, label, gold) ->
            val ccx = right - colW * i - colW / 2f
            c.text(num, if (num.length > 2) numSize * 0.82f else numSize, if (gold) GOLD_L else TEXT, ccx, numY, Align.CENTER, colW)
            c.text(label, 11f, if (gold) GOLD else MUTED, ccx, numY + numSize * 0.72f, Align.CENTER)
            if (i < 2) c.text(":", numSize * 0.62f, Color.argb(70, 255, 255, 255), right - colW * (i + 1), numY - 4f, Align.CENTER)
        }
        c.bar(left, barY, right, st.progress)
        c.text(st.hijri, 9.5f, DIM, right, H - 20f, maxWidth = colW * 1.5f)
        c.text(st.gregorian, 9.5f, DIM, left, H - 20f, Align.LEFT, colW * 1.5f)
    }

    // ---------- المربع ----------

    private fun drawSquare(c: WidgetCanvas, st: State) {
        val ratio = c.h / c.w
        val (bw, bh) = if (ratio > 1.2f) 170f to 230f else if (ratio < 0.8f) 230f to 170f else 170f to 170f
        scaled(c, bw, bh) { W, H -> square(c, st, W, H) }
    }

    private fun square(c: WidgetCanvas, st: State, W: Float, H: Float) {
        val right = W - 16f
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة", 14f, TEXT, W / 2f, H / 2f, Align.CENTER)
            return
        }
        c.ring(32f, 34f, 14f, st.progress, width = 4f)
        c.text("المتبقي على", 9f, MUTED, right, 24f, maxWidth = right - 56f)
        c.text(st.name, 15f, TEXT, right, 44f, maxWidth = right - 56f)
        // الأيام في منتصف المساحة بين الرأس والتذييل
        val top = 58f
        val bottom = H - 40f
        val num = st.days.toString()
        val size = min(if (num.length >= 3) 46f else 58f, (bottom - top) * 0.85f)
        val cy = (top + bottom) / 2f
        val numW = c.text(num, size, GOLD_L, right, cy)
        c.text("يوم", 14f, GOLD, right - numW - 8f, cy + size * 0.22f, Align.RIGHT)
        c.canvas.drawLine(16f, H - 36f, right, H - 36f, c.stroke(Color.argb(22, 255, 255, 255), 1f))
        c.text("${two(st.hours)} ساعة  ·  ${two(st.minutes)} دقيقة", 10f, SOFT, right, H - 19f, maxWidth = right - 16f)
    }

    // ---------- التحديث ----------

    fun scheduleNext(context: Context) {
        val intent = Intent(context, RemainingWidget::class.java).apply { action = ACTION_REFRESH }
        val pending = PendingIntent.getBroadcast(
            context, 9001, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // بداية الدقيقة التالية حتى يتغير العدّ في وقته
        val now = System.currentTimeMillis()
        val at = now - now % MINUTE + MINUTE + 500L
        try {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC, at, pending)
        } catch (_: Exception) {
            alarm.set(AlarmManager.RTC, at, pending)
        }
    }

    /** يقرأ ورقة «المتبقي» من الشيت إن مرّ على آخر قراءة أكثر من 6 ساعات. */
    fun syncSheetIfStale(context: Context, receiver: AppWidgetProvider) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_SYNC, 0L) < SYNC_INTERVAL) return
        prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
        val pending = try { receiver.goAsync() } catch (_: Exception) { null }
        val app = context.applicationContext
        thread(name = "remaining-sheet") {
            try {
                val raw = Http.get(Config.sheetUrl(Config.SHEET_REMAINING))
                if (RemainingRepository.fromGviz(raw).isNotEmpty()) {
                    DiskCache(app).write(RemainingRepository.CACHE_FILE, raw)
                    refreshAll(app)
                }
            } catch (_: Exception) {
                prefs.edit().putLong(KEY_LAST_SYNC, now - SYNC_INTERVAL + RETRY_AFTER).apply()
            } finally {
                pending?.finish()
            }
        }
    }
}

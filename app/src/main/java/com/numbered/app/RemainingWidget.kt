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

    /** يبني شكل الويدجت (يُستخدم أيضًا في اختبار الرسم). */
    fun buildViews(context: Context, style: Style, widgetId: Int, size: Pair<Float, Float>? = null): RemoteViews {
        val (defW, defH) = if (style == Style.SQUARE) 170f to 170f else 340f to 160f
        val (w, h) = size ?: widgetSizeDp(context, widgetId, defW, defH)
        val now = System.currentTimeMillis()
        val next = RemainingRepository.nextUpcoming(context, now)
        val prev = next?.let { RemainingRepository.previousEvent(context, it) }
        val state = State.of(next, prev, now)

        val c = WidgetCanvas(context, w, h)
        c.card()
        when (style) {
            Style.RING -> drawRing(c, state)
            Style.COUNTER -> drawCounter(c, state)
            Style.SQUARE -> drawSquare(c, state)
        }

        val views = RemoteViews(context.packageName, R.layout.widget_canvas)
        views.setImageViewBitmap(R.id.widget_image, c.bitmap)
        views.setContentDescription(
            R.id.widget_image,
            if (state.name.isEmpty()) "المتبقي"
            else "المتبقي على ${state.name}: ${state.days} يوم و ${state.hours} ساعة و ${state.minutes} دقيقة"
        )
        views.setOnClickPendingIntent(R.id.widget_root, openTabIntent(context, "remaining", 7100 + style.ordinal))
        return views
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

    // ---------- الحلقة (عريض) ----------

    private fun drawRing(c: WidgetCanvas, st: State) = scaled(c, 360f, 160f) { W, H ->
        val r = min(H / 2f - 20f, 60f)
        val cx = W - 20f - r
        val cy = H / 2f
        c.ring(cx, cy, r, st.progress, width = 7f)
        c.text(st.days.toString(), if (st.days >= 100) r * 0.56f else r * 0.68f, GOLD_L, cx, cy - r * 0.12f, Align.CENTER)
        c.text("يوم", 12f, GOLD, cx, cy + r * 0.44f, Align.CENTER)

        val right = cx - r - 22f
        val textW = right - 20f
        val logoW = if (W > 300f) c.logo(R.drawable.widget_logo_remaining, 20f + 72f, 16f, 18f, 0.6f) else 0f
        val top = cy - 54f
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة قادمة", 15f, TEXT, right, cy, maxWidth = textW)
        } else {
            c.text("المتبقي على", 11f, MUTED, right, top + 4f, maxWidth = textW - logoW)
            c.text(st.name, 22f, TEXT, right, top + 30f, maxWidth = textW)
            // الساعات والدقائق رقميًا
            val hx = right - 24f
            val mx = right - 92f
            c.text(two(st.hours), 30f, TEXT, hx, cy + 18f, Align.CENTER)
            c.text("ساعة", 9f, MUTED, hx, cy + 41f, Align.CENTER)
            c.text(":", 24f, Color.argb(80, 255, 255, 255), (hx + mx) / 2f, cy + 15f, Align.CENTER)
            c.text(two(st.minutes), 30f, TEXT, mx, cy + 18f, Align.CENTER)
            c.text("دقيقة", 9f, MUTED, mx, cy + 41f, Align.CENTER)
            c.text("${st.hijri}  ·  ${st.gregorian}", 9.5f, DIM, right, cy + 63f, maxWidth = textW)
        }
    }

    // ---------- العدّاد (عريض) ----------

    private fun drawCounter(c: WidgetCanvas, st: State) = scaled(c, 360f, 160f) { W, H ->
        val right = W - 22f
        val left = 22f
        val oy = (H - 160f) / 2f
        val logoW = if (W > 300f) c.logo(R.drawable.widget_logo_remaining, left + 72f, oy + 16f, 18f, 0.6f) else 0f
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة قادمة", 16f, TEXT, W / 2f, H / 2f, Align.CENTER)
        } else {
            c.text("المتبقي على ${st.name}", 13f, TEXT, right, oy + 28f, maxWidth = right - left - logoW - 10f)
            val colW = (right - left) / 3f
            val cols = listOf(
                Triple(st.days.toString(), "يوم", true),
                Triple(two(st.hours), "ساعة", false),
                Triple(two(st.minutes), "دقيقة", false)
            )
            cols.forEachIndexed { i, (num, label, gold) ->
                val ccx = right - colW * i - colW / 2f
                c.text(num, if (num.length > 2) 36f else 44f, if (gold) GOLD_L else TEXT, ccx, oy + 78f, Align.CENTER, colW)
                c.text(label, 11f, if (gold) GOLD else MUTED, ccx, oy + 110f, Align.CENTER)
                if (i < 2) c.text(":", 28f, Color.argb(70, 255, 255, 255), right - colW * (i + 1), oy + 74f, Align.CENTER)
            }
            c.bar(left, oy + 128f, right, st.progress)
            c.text(st.hijri, 9f, DIM, right, oy + 145f, maxWidth = colW * 1.5f)
            c.text(st.gregorian, 9f, DIM, left, oy + 145f, Align.LEFT, colW * 1.5f)
        }
    }

    // ---------- المربع ----------

    private fun drawSquare(c: WidgetCanvas, st: State) = scaled(c, 170f, 170f) { W, H ->
        val right = W - 16f
        val oy = (H - 170f) / 2f
        if (st.name.isEmpty()) {
            c.text("لا توجد مناسبة", 14f, TEXT, W / 2f, H / 2f, Align.CENTER)
        } else {
            c.ring(32f, oy + 34f, 14f, st.progress, width = 4f)
            c.text("المتبقي على", 9f, MUTED, right, oy + 24f, maxWidth = right - 56f)
            c.text(st.name, 15f, TEXT, right, oy + 44f, maxWidth = right - 56f)
            val num = st.days.toString()
            val size = if (num.length >= 3) 46f else 54f
            val numW = c.text(num, size, GOLD_L, right, oy + 96f)
            c.text("يوم", 14f, GOLD, right - numW - 8f, oy + 108f, Align.RIGHT)
            c.canvas.drawLine(16f, oy + 134f, right, oy + 134f, c.stroke(Color.argb(22, 255, 255, 255), 1f))
            c.text("${two(st.hours)} ساعة  ·  ${two(st.minutes)} دقيقة", 10f, SOFT, right, oy + 151f, maxWidth = right - 16f)
        }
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

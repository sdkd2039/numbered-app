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
            RemainingWidgets.ACTION_NEXT, RemainingWidgets.ACTION_PREV -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                    RemainingWidgets.move(context, id, if (intent.action == RemainingWidgets.ACTION_NEXT) 1 else -1)
                    RemainingWidgets.update(context, style, id)
                }
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val edit = context.getSharedPreferences("remaining_widget", Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { edit.remove("index_$it") }
        edit.apply()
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
    const val ACTION_NEXT = "com.sutstudio.numberedapp.action.REMAINING_NEXT"
    const val ACTION_PREV = "com.sutstudio.numberedapp.action.REMAINING_PREV"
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

    /** المناسبات القادمة مرتبة (الأقرب أولًا). */
    private fun upcoming(context: Context, now: Long): List<RemainingItem> =
        RemainingRepository.load(context).filter { it.gregorianMillis > now }.sortedBy { it.gregorianMillis }

    /** التنقل بين المناسبات بالسهمين (0 = الأقرب). */
    fun move(context: Context, id: Int, delta: Int) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val count = upcoming(context, System.currentTimeMillis()).size
        val i = (p.getInt("index_$id", 0) + delta).coerceIn(0, (count - 1).coerceAtLeast(0))
        p.edit().putInt("index_$id", i).apply()
    }

    private fun arrowIntent(context: Context, style: Style, id: Int, next: Boolean): PendingIntent {
        val intent = Intent(context, classOf(style)).apply {
            action = if (next) ACTION_NEXT else ACTION_PREV
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        }
        return PendingIntent.getBroadcast(
            context, id * 4 + if (next) 1 else 2, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** يبني شكل الويدجت لكل مقاس فعلي (يُستخدم أيضًا في اختبار الرسم). */
    fun buildViews(context: Context, style: Style, widgetId: Int, size: Pair<Float, Float>? = null): RemoteViews {
        val (defW, defH) = if (style == Style.SQUARE) 170f to 170f else 340f to 160f
        val sizes = size?.let { listOf(it) } ?: widgetSizesDp(context, widgetId, defW, defH)
        val now = System.currentTimeMillis()
        val list = upcoming(context, now)
        val index = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt("index_$widgetId", 0).coerceIn(0, (list.size - 1).coerceAtLeast(0))
        val item = list.getOrNull(index)
        val prev = if (index > 0) list[index - 1] else item?.let { RemainingRepository.previousEvent(context, it) }
        val state = State.of(item, prev, now, hasPrev = index > 0, hasNext = index < list.size - 1)
        return responsiveViews(sizes) { w, h, budget ->
            val c = WidgetCanvas(context, w, h, budget)
            c.card()
            when (style) {
                Style.RING -> drawRing(c, state)
                Style.COUNTER -> drawCounter(c, state)
                Style.SQUARE -> drawSquare(c, state)
            }
            arrows(c, state)
            RemoteViews(context.packageName, R.layout.widget_remaining).apply {
                setImageViewBitmap(R.id.widget_image, c.bitmap)
                setContentDescription(
                    R.id.widget_image,
                    if (state.name.isEmpty()) "المتبقي"
                    else "المتبقي على ${state.name}: ${state.days} يوم و ${state.hours} ساعة و ${state.minutes} دقيقة"
                )
                setOnClickPendingIntent(R.id.widget_root, openTabIntent(context, "remaining", 7100 + style.ordinal))
                setOnClickPendingIntent(R.id.remaining_next, arrowIntent(context, style, widgetId, true))
                setOnClickPendingIntent(R.id.remaining_prev, arrowIntent(context, style, widgetId, false))
            }
        }
    }

    /** ما يُعرض: المناسبة المختارة والوقت المتبقي لها ونسبة التقدّم. */
    private class State(
        val name: String,
        val days: Long, val hours: Long, val minutes: Long, val progress: Float,
        val hasPrev: Boolean, val hasNext: Boolean
    ) {
        companion object {
            fun of(item: RemainingItem?, prev: RemainingItem?, now: Long, hasPrev: Boolean, hasNext: Boolean): State {
                if (item == null) return State("", 0, 0, 0, 0f, false, false)
                val left = (item.gregorianMillis - now).coerceAtLeast(0L)
                // بداية العدّ: المناسبة السابقة، وإن لم توجد نفترض 120 يومًا قبل المناسبة
                // (وإن كانت السابقة لم تأتِ بعد، نحسب التقدّم على سنة كاملة)
                val start = prev?.gregorianMillis?.takeIf { it < item.gregorianMillis && it <= now }
                    ?: if (prev != null && prev.gregorianMillis > now) item.gregorianMillis - 365 * DAY
                    else item.gregorianMillis - 120 * DAY
                val progress = ((now - start).toFloat() / (item.gregorianMillis - start)).coerceIn(0f, 1f)
                return State(
                    displayName(item.name), left / DAY, (left % DAY) / HOUR, (left % HOUR) / MINUTE,
                    progress, hasPrev, hasNext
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

    /**
     * السهمان أسفل اليسار بمقاس ثابت (بالـ dp الحقيقي) ليطابقا مناطق اللمس في widget_remaining:
     * «<» المناسبة التالية، «>» السابقة (الأقرب).
     */
    private fun arrows(c: WidgetCanvas, st: State) {
        val cy = c.h - 30f
        listOf(Triple(30f, false, st.hasNext), Triple(74f, true, st.hasPrev)).forEach { (cx, right, enabled) ->
            val a = if (enabled) 1f else 0.3f
            c.canvas.drawCircle(cx, cy, 15f, c.fill(Color.argb((20 * a).toInt(), 255, 255, 255)))
            c.canvas.drawCircle(cx, cy, 15f, c.stroke(Color.argb((48 * a).toInt(), 255, 255, 255), 1f))
            c.chevron(cx, cy, pointRight = right, color = WidgetColors.alpha(GOLD_L, a), size = 5f, width = 2f)
        }
    }

    private fun timeLine(st: State) = "${two(st.hours)} ساعة  ·  ${two(st.minutes)} دقيقة"

    private fun empty(c: WidgetCanvas, W: Float, H: Float) {
        c.text("لا توجد مناسبة قادمة", 16f, TEXT, W / 2f, H / 2f, Align.CENTER)
    }

    private fun logo(c: WidgetCanvas, left: Float, top: Float, height: Float) {
        val bmp = WidgetCanvas.loadResource(c.context, R.drawable.widget_logo_remaining) ?: return
        val w = height * bmp.width / bmp.height
        c.logo(R.drawable.widget_logo_remaining, left + w, top, height, 0.85f)
    }

    private fun ringDays(c: WidgetCanvas, st: State, cx: Float, cy: Float, r: Float) {
        c.ring(cx, cy, r, st.progress, width = (r * 0.11f).coerceIn(5f, 9f))
        c.text(st.days.toString(), if (st.days >= 100) r * 0.56f else r * 0.68f, GOLD_L, cx, cy - r * 0.12f, Align.CENTER)
        c.text("يوم", (r * 0.22f).coerceIn(10f, 15f), GOLD, cx, cy + r * 0.44f, Align.CENTER)
    }

    // ---------- الحلقة ----------
    // الشعار أعلى اليسار، والسهمان أسفل اليسار، والحلقة يمينًا، والاسم والوقت بينهما.

    private fun drawRing(c: WidgetCanvas, st: State) {
        if (c.h / c.w <= 0.62f) scaled(c, 360f, 160f) { W, H -> ringWide(c, st, W, H) }
        else scaled(c, 300f, 230f) { W, H -> ringTall(c, st, W, H) }
    }

    private fun ringWide(c: WidgetCanvas, st: State, W: Float, H: Float) {
        logo(c, 22f, 16f, 22f)
        if (st.name.isEmpty()) return empty(c, W, H)
        val r = min(H / 2f - 16f, 62f)
        val cx = W - 20f - r
        val cy = H / 2f
        ringDays(c, st, cx, cy, r)
        val right = cx - r - 22f
        val textW = right - 22f
        c.text("المتبقي على", 11f, MUTED, right, cy - 30f, maxWidth = textW)
        c.text(st.name, 23f, TEXT, right, cy - 4f, maxWidth = textW)
        c.text(timeLine(st), 13f, SOFT, right, cy + 26f, maxWidth = right - 100f)
    }

    private fun ringTall(c: WidgetCanvas, st: State, W: Float, H: Float) {
        logo(c, 22f, 18f, 22f)
        if (st.name.isEmpty()) return empty(c, W, H)
        val right = W - 22f
        c.text("المتبقي على", 11f, MUTED, right, 28f, maxWidth = W - 140f)
        c.text(st.name, 24f, TEXT, right, 56f, maxWidth = W - 44f)
        val top = 80f
        val bottom = H - 48f
        val r = min((bottom - top) / 2f, W * 0.3f)
        ringDays(c, st, W / 2f, (top + bottom) / 2f, r)
        c.text(timeLine(st), 13f, SOFT, right, H - 28f, maxWidth = W - 130f)
    }

    // ---------- العدّاد ----------

    private fun drawCounter(c: WidgetCanvas, st: State) {
        if (c.h / c.w <= 0.62f) scaled(c, 360f, 160f) { W, H -> counter(c, st, W, H) }
        else scaled(c, 300f, 230f) { W, H -> counter(c, st, W, H) }
    }

    private fun counter(c: WidgetCanvas, st: State, W: Float, H: Float) {
        logo(c, 22f, 16f, 22f)
        if (st.name.isEmpty()) return empty(c, W, H)
        val right = W - 22f
        val left = 22f
        c.text("المتبقي على ${st.name}", 14f, TEXT, right, 27f, maxWidth = (right - left) * 0.62f)
        val colW = (right - left) / 3f
        val top = 44f
        val bottom = H - 50f
        val numSize = min(64f, (bottom - top) * 0.5f)
        // الأرقام وأسماؤها في منتصف المساحة
        val numY = (top + bottom) / 2f - numSize * 0.3f
        val cols = listOf(
            Triple(st.days.toString(), "يوم", true),
            Triple(two(st.hours), "ساعة", false),
            Triple(two(st.minutes), "دقيقة", false)
        )
        cols.forEachIndexed { i, (num, label, gold) ->
            val ccx = right - colW * i - colW / 2f
            c.text(num, if (num.length > 2) numSize * 0.82f else numSize, if (gold) GOLD_L else TEXT, ccx, numY, Align.CENTER, colW)
            c.text(label, 11f, if (gold) GOLD else MUTED, ccx, numY + numSize * 0.68f, Align.CENTER)
            if (i < 2) c.text(":", numSize * 0.6f, Color.argb(70, 255, 255, 255), right - colW * (i + 1), numY - 3f, Align.CENTER)
        }
        c.bar(left + 100f, H - 30f, right, st.progress)
    }

    // ---------- المربع ----------

    private fun drawSquare(c: WidgetCanvas, st: State) {
        val ratio = c.h / c.w
        val (bw, bh) = if (ratio > 1.2f) 170f to 230f else if (ratio < 0.8f) 230f to 170f else 170f to 170f
        scaled(c, bw, bh) { W, H -> square(c, st, W, H) }
    }

    private fun square(c: WidgetCanvas, st: State, W: Float, H: Float) {
        logo(c, 14f, 12f, 18f)
        if (st.name.isEmpty()) return empty(c, W, H)
        val right = W - 16f
        c.text(st.name, 15f, TEXT, right, 46f, maxWidth = right - 16f)
        val num = st.days.toString()
        val size = if (num.length >= 3) 48f else 58f
        val cy = 46f + (H - 46f - 56f) / 2f + 10f
        val numW = c.text(num, size, GOLD_L, right, cy)
        c.text("يوم", 14f, GOLD, right - numW - 8f, cy + size * 0.22f, Align.RIGHT)
        c.text("${two(st.hours)} س · ${two(st.minutes)} د", 10.5f, SOFT, right, H - 22f, maxWidth = right - 100f)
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

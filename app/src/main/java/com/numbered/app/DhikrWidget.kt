package com.sutstudio.numberedapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.RectF
import android.os.Bundle
import android.widget.RemoteViews
import com.sutstudio.numberedapp.WidgetCanvas.Align
import com.sutstudio.numberedapp.WidgetColors.DIM
import com.sutstudio.numberedapp.WidgetColors.GOLD
import com.sutstudio.numberedapp.WidgetColors.GOLD_L
import com.sutstudio.numberedapp.WidgetColors.GREEN
import com.sutstudio.numberedapp.WidgetColors.MUTED
import com.sutstudio.numberedapp.WidgetColors.SOFT
import com.sutstudio.numberedapp.WidgetColors.TEXT
import java.util.Calendar
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * ويدجت «الذكر»:
 * - DhikrWidget: كبير (نص الذكر كاملًا، السابق والتالي، التصفير).
 * - DhikrSquareWidget: مربع (بداية الذكر والعدّاد).
 *
 * الفئة تتبدّل حسب الوقت (توقيت الرياض):
 * الفجر→الظهر: الصباح، الظهر→العصر: منوعة، العصر→منتصف الليل: المساء، منتصف الليل→الفجر: منوعة.
 * لمس اسم الفئة يختار غيرها حتى يحين وقت الفئة التالية.
 * عند اكتمال الذكر تصير الحلقة خضراء ثم ينتقل تلقائيًا للذكر التالي.
 * عدّاد كل فئة يبدأ من جديد مع كل فترة جديدة (صباح جديد، مساء جديد).
 */
abstract class DhikrBaseWidget : AppWidgetProvider() {

    abstract val square: Boolean

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { DhikrWidgets.update(context, square, it) }
        DhikrWidgets.scheduleBoundary(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        super.onAppWidgetOptionsChanged(context, manager, id, options)
        DhikrWidgets.update(context, square, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == Intent.ACTION_MY_PACKAGE_REPLACED || action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == DhikrWidgets.ACTION_REFRESH
        ) {
            DhikrWidgets.refreshAll(context)
            DhikrWidgets.scheduleBoundary(context)
            return
        }
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        when (action) {
            DhikrWidgets.ACTION_INCREMENT -> DhikrWidgets.increment(context, square, id, this)
            DhikrWidgets.ACTION_NEXT -> DhikrWidgets.move(context, square, id, 1)
            DhikrWidgets.ACTION_PREVIOUS -> DhikrWidgets.move(context, square, id, -1)
            DhikrWidgets.ACTION_RESET -> DhikrWidgets.reset(context, square, id)
            DhikrWidgets.ACTION_CATEGORY -> DhikrWidgets.cycleCategory(context, square, id)
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val prefs = context.getSharedPreferences(DhikrWidgets.PREFS, Context.MODE_PRIVATE)
        val edit = prefs.edit()
        appWidgetIds.forEach { id ->
            prefs.all.keys.filter { it.contains("_${id}_") || it.endsWith("_$id") }.forEach { edit.remove(it) }
        }
        edit.apply()
    }
}

class DhikrWidget : DhikrBaseWidget() {
    override val square = false
}

class DhikrSquareWidget : DhikrBaseWidget() {
    override val square = true
}

object DhikrWidgets {

    const val ACTION_INCREMENT = "com.sutstudio.numberedapp.DHIKR_INCREMENT"
    const val ACTION_NEXT = "com.sutstudio.numberedapp.DHIKR_NEXT"
    const val ACTION_PREVIOUS = "com.sutstudio.numberedapp.DHIKR_PREVIOUS"
    const val ACTION_RESET = "com.sutstudio.numberedapp.DHIKR_RESET"
    const val ACTION_CATEGORY = "com.sutstudio.numberedapp.DHIKR_CATEGORY"
    const val ACTION_REFRESH = "com.sutstudio.numberedapp.DHIKR_REFRESH"
    const val PREFS = "dhikr_widget_state"

    private const val MORNING = "الصباح"
    private const val EVENING = "المساء"
    private const val VARIOUS = "منوعة"
    private val ORDER = listOf(MORNING, EVENING, VARIOUS)

    // ---------- الفترات حسب الوقت ----------

    /** فترة الوقت الحالية: الفئة وبدايتها ونهايتها. */
    class Period(val category: String, val start: Long, val end: Long)

    fun period(now: Long): Period {
        val cal = Calendar.getInstance(PrayerTimes.zone).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val midnight = cal.timeInMillis
        val (fajr, dhuhr, asr) = PrayerTimes.minutes(now)
        val m = { minutes: Int -> midnight + minutes * 60_000L }
        val nextMidnight = midnight + 24 * 60 * 60_000L
        return when {
            now < m(fajr) -> Period(VARIOUS, midnight, m(fajr))
            now < m(dhuhr) -> Period(MORNING, m(fajr), m(dhuhr))
            now < m(asr) -> Period(VARIOUS, m(dhuhr), m(asr))
            else -> Period(EVENING, m(asr), nextMidnight)
        }
    }

    // ---------- الحالة ----------

    private class Snapshot(
        val category: String,
        val items: List<DhikrItem>,
        val index: Int,
        val counts: List<Int>
    ) {
        val item get() = items.getOrNull(index)
        val target get() = item?.count?.coerceAtLeast(1) ?: 1
        val count get() = counts.getOrNull(index) ?: 0
        val done get() = item != null && count >= target
        val completed get() = items.indices.count { counts[it] >= items[it].count.coerceAtLeast(1) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun countKey(id: Int, itemId: String) = "count_${id}_$itemId"
    private fun indexKey(id: Int, cat: String) = "index_${id}_$cat"
    private fun sessionKey(id: Int, cat: String) = "session_${id}_$cat"

    /** الفئة المعروضة الآن (اختيار المستخدم إن كان ما زال ساريًا، وإلا حسب الوقت). */
    private fun category(context: Context, id: Int, now: Long): Pair<String, Period> {
        val p = prefs(context)
        val per = period(now)
        val manual = p.getString("manual_$id", null)
        val until = p.getLong("manual_until_$id", 0L)
        val cat = if (manual != null && now < until) manual else per.category
        return cat to per
    }

    private fun snapshot(context: Context, id: Int): Snapshot {
        val now = System.currentTimeMillis()
        val (cat, per) = category(context, id, now)
        val all = DhikrRepository.load(context)
        val items = all.filter { it.category.trim() == cat }.ifEmpty { all }
        val p = prefs(context)
        // فترة جديدة: نبدأ عدّ هذه الفئة من جديد
        if (p.getLong(sessionKey(id, cat), 0L) != per.start) {
            val edit = p.edit()
            items.forEach { edit.remove(countKey(id, it.id)) }
            edit.putInt(indexKey(id, cat), 0)
            edit.putLong(sessionKey(id, cat), per.start)
            edit.apply()
        }
        val index = p.getInt(indexKey(id, cat), 0).coerceIn(0, (items.size - 1).coerceAtLeast(0))
        val counts = items.map { p.getInt(countKey(id, it.id), 0) }
        return Snapshot(cat, items, index, counts)
    }

    // ---------- الأفعال ----------

    fun increment(context: Context, square: Boolean, id: Int, receiver: AppWidgetProvider) {
        val s = snapshot(context, id)
        val item = s.item ?: return
        if (s.done) {
            // الذكر مكتمل: لمسة أخرى تنقل للتالي
            move(context, square, id, 1)
            return
        }
        val newCount = s.count + 1
        prefs(context).edit().putInt(countKey(id, item.id), newCount).apply()
        update(context, square, id)
        if (newCount >= s.target && s.index < s.items.lastIndex) {
            // نعرض علامة الاكتمال لحظة ثم ننتقل للذكر التالي
            val pending = try { receiver.goAsync() } catch (_: Exception) { null }
            val app = context.applicationContext
            thread(name = "dhikr-advance") {
                try {
                    Thread.sleep(900)
                    val p = prefs(app)
                    if (p.getInt(indexKey(id, s.category), 0) == s.index) {
                        p.edit().putInt(indexKey(id, s.category), s.index + 1).apply()
                        update(app, square, id)
                    }
                } catch (_: Exception) {
                } finally {
                    pending?.finish()
                }
            }
        }
    }

    fun move(context: Context, square: Boolean, id: Int, delta: Int) {
        val s = snapshot(context, id)
        if (s.items.isEmpty()) return
        val next = (s.index + delta + s.items.size) % s.items.size
        prefs(context).edit().putInt(indexKey(id, s.category), next).apply()
        update(context, square, id)
    }

    /** تصفير الفئة الحالية: كل العدّادات صفر والرجوع لأول ذكر. */
    fun reset(context: Context, square: Boolean, id: Int) {
        val s = snapshot(context, id)
        val edit = prefs(context).edit()
        s.items.forEach { edit.remove(countKey(id, it.id)) }
        edit.putInt(indexKey(id, s.category), 0)
        edit.apply()
        update(context, square, id)
    }

    fun cycleCategory(context: Context, square: Boolean, id: Int) {
        val now = System.currentTimeMillis()
        val (cat, per) = category(context, id, now)
        val next = ORDER[(ORDER.indexOf(cat).coerceAtLeast(0) + 1) % ORDER.size]
        prefs(context).edit()
            .putString("manual_$id", next)
            .putLong("manual_until_$id", per.end)
            .apply()
        update(context, square, id)
    }

    // ---------- التحديث ----------

    fun refreshAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        manager.getAppWidgetIds(ComponentName(context, DhikrWidget::class.java)).forEach { update(context, false, it) }
        manager.getAppWidgetIds(ComponentName(context, DhikrSquareWidget::class.java)).forEach { update(context, true, it) }
    }

    fun update(context: Context, square: Boolean, id: Int) {
        try {
            AppWidgetManager.getInstance(context).updateAppWidget(id, buildViews(context, square, id))
        } catch (_: Exception) {
        }
    }

    /** منبّه عند بداية الفترة التالية حتى تتبدّل الفئة في وقتها. */
    fun scheduleBoundary(context: Context) {
        val intent = Intent(context, DhikrWidget::class.java).apply { action = ACTION_REFRESH }
        val pending = PendingIntent.getBroadcast(
            context, 9101, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = period(System.currentTimeMillis()).end + 1_000L
        try {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC, at, pending)
        } catch (_: Exception) {
            alarm.set(AlarmManager.RTC, at, pending)
        }
    }

    private fun action(context: Context, square: Boolean, action: String, id: Int): PendingIntent {
        val cls = if (square) DhikrSquareWidget::class.java else DhikrWidget::class.java
        val intent = Intent(context, cls).apply {
            this.action = action
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        }
        return PendingIntent.getBroadcast(
            context, id * 10 + ORDER_OF_ACTIONS.indexOf(action), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val ORDER_OF_ACTIONS = listOf(ACTION_INCREMENT, ACTION_NEXT, ACTION_PREVIOUS, ACTION_RESET, ACTION_CATEGORY)

    /** يبني شكل الويدجت (يُستخدم أيضًا في اختبار الرسم). */
    fun buildViews(context: Context, square: Boolean, id: Int, size: Pair<Float, Float>? = null): RemoteViews {
        val s = snapshot(context, id)
        val (w, h) = size ?: if (square) widgetSizeDp(context, id, 170f, 170f) else widgetSizeDp(context, id, 340f, 250f)
        val c = WidgetCanvas(context, w, h)
        c.card()
        if (square) drawSquare(c, s) else drawBig(c, s)

        val views = RemoteViews(context.packageName, if (square) R.layout.widget_dhikr_square else R.layout.widget_dhikr)
        views.setImageViewBitmap(R.id.dhikr_image, c.bitmap)
        views.setContentDescription(
            R.id.dhikr_image,
            "أذكار ${s.category}: ${s.item?.text.orEmpty()} — ${s.count} من ${s.target}"
        )
        views.setOnClickPendingIntent(R.id.dhikr_category, action(context, square, ACTION_CATEGORY, id))
        views.setOnClickPendingIntent(R.id.dhikr_counter, action(context, square, ACTION_INCREMENT, id))
        if (square) {
            views.setOnClickPendingIntent(R.id.dhikr_text, action(context, true, ACTION_NEXT, id))
        } else {
            views.setOnClickPendingIntent(R.id.dhikr_text, action(context, false, ACTION_INCREMENT, id))
            views.setOnClickPendingIntent(R.id.dhikr_next, action(context, false, ACTION_NEXT, id))
            views.setOnClickPendingIntent(R.id.dhikr_previous, action(context, false, ACTION_PREVIOUS, id))
            views.setOnClickPendingIntent(R.id.dhikr_reset, action(context, false, ACTION_RESET, id))
        }
        return views
    }

    // ---------- الرسم ----------

    /** شريط مقسّم: جزء لكل ذكر (من اليمين). */
    private fun segments(c: WidgetCanvas, x0: Float, x1: Float, y: Float, s: Snapshot, dots: Boolean) {
        val n = s.items.size
        if (n == 0) return
        if (n > 40) {
            c.bar(x0, y, x1, s.completed.toFloat() / n)
            return
        }
        val gap = if (dots) 3f else 2.2f
        val segW = ((x1 - x0) - gap * (n - 1)) / n
        for (i in 0 until n) {
            val right = x1 - i * (segW + gap)
            val color = when {
                s.counts[i] >= s.items[i].count.coerceAtLeast(1) -> GOLD
                i == s.index -> WidgetColors.alpha(GOLD, 0.45f)
                else -> Color.argb(28, 255, 255, 255)
            }
            if (dots) {
                val r = min(segW / 2f, 2.4f)
                c.canvas.drawCircle(right - segW / 2f, y + 2f, r, c.fill(color))
            } else {
                c.canvas.drawRoundRect(RectF(right - segW, y, right, y + 4f), 2f, 2f, c.fill(color))
            }
        }
    }

    private fun counter(c: WidgetCanvas, s: Snapshot, cx: Float, cy: Float, r: Float, width: Float) {
        val color = if (s.done) GREEN else GOLD
        c.ring(cx, cy, r, s.count.toFloat() / s.target, color, width)
        c.canvas.drawCircle(cx, cy, r - width - 1f, c.fill(WidgetColors.alpha(color, 0.10f)))
        val k = r / 34f
        if (s.done) {
            val path = android.graphics.Path().apply {
                moveTo(cx - 9f * k, cy - 6f * k); lineTo(cx - 3f * k, cy); lineTo(cx + 10f * k, cy - 13f * k)
            }
            c.canvas.drawPath(path, c.stroke(GREEN, 3f * k))
            c.text("اكتمل", 9.5f * k, GREEN, cx, cy + 15f * k, Align.CENTER)
        } else {
            c.text(s.count.toString(), (if (s.count >= 100) 19f else 24f) * k, TEXT, cx, cy - 5f * k, Align.CENTER)
            c.text("من ${s.target}", 9f * k, MUTED, cx, cy + 15f * k, Align.CENTER)
        }
    }

    private fun drawBig(c: WidgetCanvas, s: Snapshot) {
        val w = c.w
        val h = c.h
        val pad = 18f
        val right = w - pad
        // الرأس: الشعار، الفئة، الرقم، التصفير
        val logoW = c.logo(R.drawable.widget_logo_dhikr, right, 15f, 30f, 0.95f)
        val r2 = right - logoW - 8f
        val pillW = c.measure(s.category, 12.5f) + 32f
        val pill = RectF(r2 - pillW, 16f, r2, 44f)
        c.canvas.drawRoundRect(pill, 14f, 14f, c.fill(WidgetColors.alpha(GOLD, 0.12f)))
        c.canvas.drawRoundRect(pill, 14f, 14f, c.stroke(WidgetColors.alpha(GOLD, 0.35f), 1f))
        c.text(s.category, 12.5f, GOLD_L, pill.centerX() + 5f, 30f, Align.CENTER)
        c.chevronDown(pill.left + 12f, 30f, GOLD)
        c.circleButton(pad + 14f, 30f, 14f)
        c.resetIcon(pad + 14f, 30f, MUTED)
        if (s.items.isNotEmpty()) c.text("${s.index + 1} من ${s.items.size}", 10.5f, MUTED, pad + 34f, 30f, Align.LEFT)
        segments(c, pad, right, 54f, s, dots = false)

        // نص الذكر
        val item = s.item
        val textColor = if (s.done) WidgetColors.alpha(TEXT, 0.6f) else TEXT
        c.paragraph(item?.text ?: "تعذر قراءة الأذكار", 15.5f, 9.5f, textColor, RectF(pad, 66f, w - pad, h - 104f))

        // العدّاد والسابق والتالي
        val cx = w / 2f
        val cy = h - 50f
        counter(c, s, cx, cy, 34f, 5f)
        c.circleButton(cx + 92f, cy, 20f)
        c.chevron(cx + 92f, cy, pointRight = true, color = TEXT)
        c.text("السابق", 8.5f, DIM, cx + 92f, cy + 31f, Align.CENTER)
        c.circleButton(cx - 92f, cy, 20f)
        c.chevron(cx - 92f, cy, pointRight = false, color = TEXT)
        c.text("التالي", 8.5f, DIM, cx - 92f, cy + 31f, Align.CENTER)
    }

    private fun drawSquare(c: WidgetCanvas, s: Snapshot) {
        val w = c.w
        val h = c.h
        val pad = 14f
        val right = w - pad
        val logoW = c.logo(R.drawable.widget_logo_dhikr, right, 10f, 24f, 0.95f)
        c.text(s.category, 12f, GOLD, right - logoW - 6f, 22f, maxWidth = w - 2 * pad - logoW - 50f)
        if (s.items.isNotEmpty()) c.text("${s.index + 1} من ${s.items.size}", 9.5f, MUTED, pad, 22f, Align.LEFT)
        val snippet = s.item?.text?.let { firstWords(it) } ?: ""
        c.text(snippet, 11f, if (s.done) WidgetColors.alpha(SOFT, 0.6f) else SOFT, w / 2f, 47f, Align.CENTER, w - 2 * pad)
        val top = 62f
        val bottom = h - 22f
        val r = min(40f, (bottom - top) / 2f - 3f).coerceAtLeast(18f)
        counter(c, s, w / 2f, (top + bottom) / 2f, r, if (r > 30f) 6f else 4.5f)
        segments(c, pad + 4f, right - 4f, h - 15f, s, dots = true)
    }

    /** بداية الذكر لسطر واحد. */
    private fun firstWords(text: String): String {
        val words = text.replace("\n", " ").split(" ").filter { it.isNotBlank() }
        val sb = StringBuilder()
        for (word in words) {
            if (sb.length + word.length > 26) break
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(word)
        }
        return if (sb.length < text.trim().length) sb.toString().trimEnd('،', ',') + "…" else sb.toString()
    }
}

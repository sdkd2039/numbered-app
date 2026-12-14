package com.sutstudio.numberedapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.DiskCache
import com.sutstudio.numberedapp.data.Http
import kotlin.concurrent.thread

/**
 * ويدجت «المتبقي»: أقرب مناسبة قادمة مع الأيام والساعات والدقائق المتبقية.
 * المواعيد من ورقة «المتبقي» في جوجل شيت (تُحدَّث من الويدجت كل 6 ساعات)،
 * وإن لم تتوفر فمن النسخة المضمّنة في التطبيق.
 */
class RemainingWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateWidget(context, it) }
        scheduleNextUpdate(context)
        syncSheetIfStale(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, widgetId, newOptions)
        // إعادة رسم النصوص عند تغيير حجم الويدجت
        updateWidget(context, widgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED,
            ACTION_REFRESH -> {
                refreshAll(context)
                scheduleNextUpdate(context)
                syncSheetIfStale(context)
            }
        }
    }

    /** يقرأ ورقة «المتبقي» من الشيت إن مرّ على آخر قراءة أكثر من 6 ساعات. */
    private fun syncSheetIfStale(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong(KEY_LAST_SYNC, 0L) < SYNC_INTERVAL) return
        prefs.edit().putLong(KEY_LAST_SYNC, now).apply()
        val pending = goAsync()
        val app = context.applicationContext
        thread(name = "remaining-sheet") {
            try {
                val raw = Http.get(Config.sheetUrl(Config.SHEET_REMAINING))
                if (RemainingRepository.fromGviz(raw).isNotEmpty()) {
                    DiskCache(app).write(RemainingRepository.CACHE_FILE, raw)
                    refreshAll(app)
                }
            } catch (_: Exception) {
                // بدون إنترنت: نحاول مرة أخرى بعد قليل
                prefs.edit().putLong(KEY_LAST_SYNC, now - SYNC_INTERVAL + RETRY_AFTER).apply()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {

        private const val ACTION_REFRESH = "com.sutstudio.numberedapp.action.REMAINING_REFRESH"
        private const val PREFS = "remaining_widget"
        private const val KEY_LAST_SYNC = "last_sheet_sync"

        private const val UPDATE_INTERVAL = 60_000L
        private const val SYNC_INTERVAL = 6 * 60 * 60_000L
        private const val RETRY_AFTER = 30 * 60_000L

        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR

        /** إعادة رسم كل نسخ الويدجت (بعد تحديث المواعيد من الشيت مثلًا). */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RemainingWidget::class.java))
            ids.forEach { updateWidget(context, it) }
            if (ids.isNotEmpty()) scheduleNextUpdate(context)
        }

        /** الاسم كما يظهر في التطبيق. */
        private fun displayName(name: String): String = when {
            name.contains("رمضان") -> "شهر رمضان"
            name.contains("الفطر") -> "عيد الفطر"
            name.contains("الأضحى") || name.contains("الاضحى") -> "عيد الأضحى"
            name.contains("عشر") -> "عشر ذي الحجة"
            else -> name
        }

        private fun updateWidget(context: Context, widgetId: Int) {
            AppWidgetManager.getInstance(context).updateAppWidget(widgetId, buildViews(context, widgetId))
        }

        /** يبني شكل الويدجت (يُستخدم أيضًا في اختبار الرسم). */
        internal fun buildViews(context: Context, widgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_remaining)

            // عرض النصوص حسب مقاس الويدجت (بالـ dp)
            val widthDp = WidgetText.widgetWidthDp(context, widgetId).toFloat()
            val nameW = widthDp - 120f
            val chipW = (widthDp - 40f) / 3f - 8f
            val dateW = widthDp - 32f

            WidgetText.set(context, views, R.id.remaining_days_label, "يوم", 10f, chipW / 2f)
            WidgetText.set(context, views, R.id.remaining_hours_label, "ساعة", 10f, chipW / 2f)
            WidgetText.set(context, views, R.id.remaining_minutes_label, "دقيقة", 10f, chipW / 2f)

            val now = System.currentTimeMillis()
            val next = RemainingRepository.nextUpcoming(context, now)

            if (next == null) {
                WidgetText.set(context, views, R.id.remaining_caption, "المتبقي", 9f, nameW)
                WidgetText.set(context, views, R.id.remaining_event_name, "لا توجد مناسبة قادمة", 13f, nameW)
                listOf(R.id.remaining_days, R.id.remaining_hours, R.id.remaining_minutes).forEach {
                    WidgetText.set(context, views, it, "0", 20f, chipW)
                }
                WidgetText.set(context, views, R.id.remaining_hijri_date, "", 9f, dateW)
                views.setProgressBar(R.id.remaining_progress, 100, 0, false)
            } else {
                // نفس طريقة موقع معدودات: الأيام ثم الساعات ثم الدقائق المكتملة
                val left = (next.gregorianMillis - now).coerceAtLeast(0L)
                val days = left / DAY
                val hours = (left % DAY) / HOUR
                val minutes = (left % HOUR) / MINUTE

                WidgetText.set(context, views, R.id.remaining_caption, "المتبقي على", 9f, nameW)
                WidgetText.set(context, views, R.id.remaining_event_name, displayName(next.name), 14f, nameW)
                WidgetText.set(context, views, R.id.remaining_days, days.toString(), 20f, chipW)
                WidgetText.set(context, views, R.id.remaining_hours, hours.toString(), 20f, chipW)
                WidgetText.set(context, views, R.id.remaining_minutes, minutes.toString(), 20f, chipW)
                WidgetText.set(
                    context, views, R.id.remaining_hijri_date,
                    "${next.hijriDate}  |  ${next.gregorianDate}", 9f, dateW
                )

                val previous = RemainingRepository.previousEvent(context, next)
                views.setProgressBar(
                    R.id.remaining_progress, 100,
                    progress(previous?.gregorianMillis, next.gregorianMillis, now), false
                )
            }

            // الضغط على الويدجت يفتح التطبيق
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                views.setOnClickPendingIntent(
                    R.id.remaining_root,
                    PendingIntent.getActivity(
                        context, widgetId, launch,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }

            return views
        }

        private fun progress(previous: Long?, next: Long, now: Long): Int {
            if (previous == null || next <= previous) return 0
            val total = next - previous
            val elapsed = (now - previous).coerceIn(0L, total)
            return (elapsed * 100 / total).toInt().coerceIn(0, 100)
        }

        private fun scheduleNextUpdate(context: Context) {
            val intent = Intent(context, RemainingWidget::class.java).apply { action = ACTION_REFRESH }
            val pending = PendingIntent.getBroadcast(
                context, 9001, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarm.setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + UPDATE_INTERVAL, pending)
        }
    }
}

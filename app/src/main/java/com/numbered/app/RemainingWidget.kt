package com.sutstudio.numberedapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

class RemainingWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        ids.forEach { widgetId ->
            updateWidget(
                context,
                widgetId
            )
        }

        scheduleNextUpdate(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        widgetId: Int,
        newOptions: android.os.Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, manager, widgetId, newOptions)
        // إعادة رسم النصوص عند تغيير حجم الويدجت
        updateWidget(context, widgetId)
    }

    override fun onReceive(
        context: Context,
        intent: Intent
    ) {
        super.onReceive(
            context,
            intent
        )

        when (intent.action) {

            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            ACTION_REFRESH -> {

                val manager =
                    AppWidgetManager.getInstance(
                        context
                    )

                val component =
                    ComponentName(
                        context,
                        RemainingWidget::class.java
                    )

                manager
                    .getAppWidgetIds(component)
                    .forEach { widgetId ->

                        updateWidget(
                            context,
                            widgetId
                        )
                    }

                scheduleNextUpdate(context)
            }
        }
    }

    companion object {

        private const val ACTION_REFRESH =
            "com.sutstudio.numberedapp.action.REMAINING_REFRESH"

        // تحديث الودجت كل دقيقة
        private const val UPDATE_INTERVAL =
            60L * 1000L

        private const val MILLIS_PER_MINUTE =
            1000L * 60L

        private const val MILLIS_PER_HOUR =
            1000L * 60L * 60L

        private const val MILLIS_PER_DAY =
            1000L * 60L * 60L * 24L

        private fun updateWidget(
            context: Context,
            widgetId: Int
        ) {

            val views =
                RemoteViews(
                    context.packageName,
                    R.layout.widget_remaining
                )

            // عرض النصوص حسب مقاس الويدجت (بالـ dp)
            val widthDp =
                WidgetText.widgetWidthDp(context, widgetId).toFloat()
            val nameW = widthDp - 65f
            val chipW = (widthDp - 20f) / 3f - 10f
            val dateW = widthDp - 24f

            WidgetText.set(context, views, R.id.remaining_days_label, "اليوم", 8f, chipW)
            WidgetText.set(context, views, R.id.remaining_hours_label, "الساعة", 8f, chipW)
            WidgetText.set(context, views, R.id.remaining_minutes_label, "الدقيقة", 8f, chipW)

            val now =
                System.currentTimeMillis()

            val nextEvent =
                RemainingRepository.nextUpcoming(
                    context,
                    now
                )

            if (nextEvent == null) {

                WidgetText.set(context, views, R.id.remaining_event_name, "لا توجد مناسبة قادمة", 15f, nameW)

                WidgetText.set(context, views, R.id.remaining_days, "0", 21f, chipW)

                WidgetText.set(context, views, R.id.remaining_hours, "0", 21f, chipW)

                WidgetText.set(context, views, R.id.remaining_minutes, "0", 21f, chipW)

                WidgetText.set(context, views, R.id.remaining_hijri_date, "", 8f, dateW)

                views.setViewVisibility(
                    R.id.remaining_days_box,
                    View.VISIBLE
                )

                views.setViewVisibility(
                    R.id.remaining_hours_box,
                    View.VISIBLE
                )

                views.setViewVisibility(
                    R.id.remaining_minutes_box,
                    View.VISIBLE
                )

                views.setProgressBar(
                    R.id.remaining_progress,
                    100,
                    0,
                    false
                )

                setOpenAppAction(
                    context,
                    widgetId,
                    views
                )

                updateAppWidget(
                    context,
                    widgetId,
                    views
                )

                return
            }

            val remainingMillis =
                (
                    nextEvent.gregorianMillis - now
                ).coerceAtLeast(0L)

            // نفس طريقة موقع معدودات:
            // الأيام ثم الساعات ثم الدقائق المكتملة
            val days =
                remainingMillis /
                    MILLIS_PER_DAY

            val hours =
                (
                    remainingMillis %
                        MILLIS_PER_DAY
                ) / MILLIS_PER_HOUR

            val minutes =
                (
                    remainingMillis %
                        MILLIS_PER_HOUR
                ) / MILLIS_PER_MINUTE

            WidgetText.set(context, views, R.id.remaining_event_name, nextEvent.name, 15f, nameW)

            WidgetText.set(context, views, R.id.remaining_days, days.toString(), 21f, chipW)

            WidgetText.set(context, views, R.id.remaining_hours, hours.toString(), 21f, chipW)

            WidgetText.set(context, views, R.id.remaining_minutes, minutes.toString(), 21f, chipW)

            WidgetText.set(context, views, R.id.remaining_hijri_date, "${nextEvent.hijriDate} | ${nextEvent.gregorianDate}", 8f, dateW)

            views.setViewVisibility(
                R.id.remaining_days_box,
                View.VISIBLE
            )

            views.setViewVisibility(
                R.id.remaining_hours_box,
                View.VISIBLE
            )

            views.setViewVisibility(
                R.id.remaining_minutes_box,
                View.VISIBLE
            )

            val previousEvent =
                RemainingRepository.previousEvent(
                    context,
                    nextEvent
                )

            val progress =
                calculateProgress(
                    previousEvent?.gregorianMillis,
                    nextEvent.gregorianMillis,
                    now
                )

            views.setProgressBar(
                R.id.remaining_progress,
                100,
                progress,
                false
            )

            // الضغط على الودجت يفتح التطبيق كما كان
            setOpenAppAction(
                context,
                widgetId,
                views
            )

            updateAppWidget(
                context,
                widgetId,
                views
            )
        }

        private fun setOpenAppAction(
            context: Context,
            widgetId: Int,
            views: RemoteViews
        ) {

            context.packageManager
                .getLaunchIntentForPackage(
                    context.packageName
                )
                ?.let { launchIntent ->

                    views.setOnClickPendingIntent(
                        R.id.remaining_root,
                        PendingIntent.getActivity(
                            context,
                            widgetId,
                            launchIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or
                                PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
        }

        private fun updateAppWidget(
            context: Context,
            widgetId: Int,
            views: RemoteViews
        ) {

            AppWidgetManager
                .getInstance(context)
                .updateAppWidget(
                    widgetId,
                    views
                )
        }

        private fun calculateProgress(
            previousMillis: Long?,
            nextMillis: Long,
            nowMillis: Long
        ): Int {

            if (previousMillis == null) {
                return 0
            }

            if (nextMillis <= previousMillis) {
                return 0
            }

            val totalDuration =
                nextMillis - previousMillis

            val elapsedDuration =
                (
                    nowMillis - previousMillis
                ).coerceIn(
                    0L,
                    totalDuration
                )

            val progress =
                (
                    elapsedDuration.toDouble() /
                        totalDuration.toDouble() *
                        100.0
                ).toInt()

            return progress.coerceIn(
                0,
                100
            )
        }

        private fun scheduleNextUpdate(
            context: Context
        ) {

            val intent =
                Intent(
                    context,
                    RemainingWidget::class.java
                ).apply {
                    action =
                        ACTION_REFRESH
                }

            val pendingIntent =
                PendingIntent.getBroadcast(
                    context,
                    9001,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
                )

            val alarmManager =
                context.getSystemService(
                    Context.ALARM_SERVICE
                ) as AlarmManager

            val triggerAt =
                System.currentTimeMillis() +
                    UPDATE_INTERVAL

            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC,
                triggerAt,
                pendingIntent
            )
        }
    }
}
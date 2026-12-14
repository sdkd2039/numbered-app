package com.sutstudio.numberedapp

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/** يرسم كل الويدجت كما يرسمها المشغّل ويحفظ صورة لكل منها. */
@RunWith(AndroidJUnit4::class)
class WidgetRenderTest {

    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext

    private fun px(dp: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, ctx.resources.displayMetrics).toInt()

    private fun save(name: String, v: View, wDp: Float, hDp: Float, bg: Boolean = true) {
        val w = px(wDp); val h = px(hDp)
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (bg) c.drawColor(Color.rgb(52, 58, 92))
        v.draw(c)
        val dir = File(ctx.filesDir, "widget-shots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun render(name: String, wDp: Float, hDp: Float, build: () -> RemoteViews) {
        var error: Throwable? = null
        inst.runOnMainSync {
            try {
                val v = build().apply(ctx, FrameLayout(ctx))
                save(name, v, wDp, hDp, bg = !name.startsWith("preview_"))
                Log.i("WidgetRenderTest", "OK $name")
            } catch (t: Throwable) {
                Log.e("WidgetRenderTest", "FAIL $name", t); error = t
            }
        }
        error?.let { throw it }
    }

    @Test fun all() {
        // صور البث من الإنترنت
        try { LiveWidgets.syncNow(ctx) } catch (t: Throwable) { Log.e("WidgetRenderTest", "sync", t) }
        Log.i("WidgetRenderTest", "stations=" + LiveWidgets.stations(ctx))

        for ((w, h) in listOf(340f to 160f, 300f to 130f, 380f to 190f)) {
            val tag = "${w.toInt()}x${h.toInt()}"
            render("ring_$tag", w, h) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.RING, 0, w to h) }
            render("counter_$tag", w, h) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.COUNTER, 0, w to h) }
        }
        for (s in listOf(170f, 140f)) render("square_${s.toInt()}", s, s) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.SQUARE, 0, s to s) }
        // مقاسات مرتفعة مثل شاشة المستخدم (خلايا طويلة)
        render("ring_tall", 316f, 232f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.RING, 0, 316f to 232f) }
        render("counter_tall", 316f, 232f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.COUNTER, 0, 316f to 232f) }
        render("square_tall", 180f, 270f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.SQUARE, 0, 180f to 270f) }
        render("tasbeeh_tall", 180f, 270f) { DhikrWidgets.buildViews(ctx, true, 7, 180f to 270f) }
        repeat(35) { Tasbeeh.tap(ctx, 7) }
        render("tasbeeh_170", 170f, 170f) { DhikrWidgets.buildViews(ctx, true, 7, 170f to 170f) }
        RemainingWidgets.move(ctx, 0, 1)
        render("ring_moved", 340f, 160f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.RING, 0, 340f to 160f) }
        render("square_moved", 170f, 170f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.SQUARE, 0, 170f to 170f) }
        RemainingWidgets.move(ctx, 0, -1)
        render("ring_tall2", 330f, 300f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.RING, 0, 330f to 300f) }
        render("counter_tall2", 330f, 300f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.COUNTER, 0, 330f to 300f) }
        LiveWidgets.choose(ctx, 90, "radio:إذاعة القرآن الكريم")
        render("live_sq_tall", 180f, 300f) { LiveWidgets.buildViews(ctx, true, 90, 180f to 300f) }
        render("live_tall", 316f, 232f) { LiveWidgets.buildViews(ctx, false, 0, 316f to 232f) }
        render("dhikr_tall", 316f, 300f) { DhikrWidgets.buildViews(ctx, false, 0, 316f to 300f) }

        for ((w, h) in listOf(350f to 260f, 310f to 220f)) {
            val tag = "${w.toInt()}x${h.toInt()}"
            render("dhikr_$tag", w, h) { DhikrWidgets.buildViews(ctx, false, 0, w to h) }
        }
        render("dhikr_sq_170", 170f, 170f) { DhikrWidgets.buildViews(ctx, true, 1, 170f to 170f) }
        // حالة الاكتمال
        repeat(5) { DhikrWidgets.increment(ctx, false, 0, DhikrWidget()) }
        Thread.sleep(300)
        render("dhikr_after_taps", 350f, 260f) { DhikrWidgets.buildViews(ctx, false, 0, 350f to 260f) }
        DhikrWidgets.cycleCategory(ctx, false, 0)
        render("dhikr_cat_cycled", 350f, 260f) { DhikrWidgets.buildViews(ctx, false, 0, 350f to 260f) }
        Log.i("WidgetRenderTest", "period=" + DhikrWidgets.period(System.currentTimeMillis()).category +
            " times=" + PrayerTimes.minutes(System.currentTimeMillis()))

        for ((w, h) in listOf(350f to 180f, 320f to 150f)) {
            val tag = "${w.toInt()}x${h.toInt()}"
            render("live_$tag", w, h) { LiveWidgets.buildViews(ctx, false, 0, w to h) }
        }
        LiveWidgets.switch(ctx, 0, false)
        render("live_switched", 350f, 180f) { LiveWidgets.buildViews(ctx, false, 0, 350f to 180f) }
        val st = LiveWidgets.stations(ctx)
        st.forEachIndexed { i, s ->
            LiveWidgets.choose(ctx, 100 + i, s.key)
            render("live_sq_$i", 170f, 170f) { LiveWidgets.buildViews(ctx, true, 100 + i, 170f to 170f) }
        }

        // صور المعاينة لقائمة الويدجت (خلفية شفافة)
        render("preview_remaining_ring", 340f, 160f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.RING, 0, 340f to 160f) }
        render("preview_remaining_counter", 340f, 160f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.COUNTER, 0, 340f to 160f) }
        render("preview_remaining_square", 170f, 170f) { RemainingWidgets.buildViews(ctx, RemainingWidgets.Style.SQUARE, 0, 170f to 170f) }
        render("preview_dhikr", 340f, 250f) { DhikrWidgets.buildViews(ctx, false, 555, 340f to 250f) }
        render("preview_dhikr_square", 170f, 170f) { DhikrWidgets.buildViews(ctx, true, 556, 170f to 170f) }
        render("preview_live", 340f, 175f) { LiveWidgets.buildViews(ctx, false, 557, 340f to 175f) }
        st.indexOfFirst { !it.radio }.takeIf { it >= 0 }?.let { LiveWidgets.choose(ctx, 558, st[it].key) }
        render("preview_live_square", 170f, 170f) { LiveWidgets.buildViews(ctx, true, 558, 170f to 170f) }
    }

    /** إضافة فعلية عبر AppWidgetHost (كما يفعل المشغّل). */
    @Test fun hosted() {
        val manager = AppWidgetManager.getInstance(ctx)
        val host = AppWidgetHost(ctx, 4343)
        host.startListening()
        val providers = listOf(
            RemainingWidget::class.java, RemainingCounterWidget::class.java, RemainingSquareWidget::class.java,
            DhikrWidget::class.java, DhikrSquareWidget::class.java, LiveWidget::class.java, LiveSquareWidget::class.java
        )
        for (cls in providers) {
            val id = host.allocateAppWidgetId()
            val cn = ComponentName(ctx, cls)
            val square = cls.simpleName.contains("Square")
            val wDp = if (square) 170 else 340
            val hDp = if (square) 170 else if (cls == DhikrWidget::class.java) 250 else 165
            val opts = Bundle().apply {
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, wDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, wDp)
                putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, hDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, hDp)
            }
            val bound = manager.bindAppWidgetIdIfAllowed(id, cn, opts)
            val info = manager.getAppWidgetInfo(id)
            Log.i("WidgetRenderTest", "host ${cls.simpleName} bound=$bound label=${info?.loadLabel(ctx.packageManager)} cfg=${info?.configure}")
            ctx.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(cn)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id)))
            Thread.sleep(3000)
            inst.runOnMainSync {
                val v = host.createView(ctx, id, info)
                save("host_${cls.simpleName}", v, wDp.toFloat(), hDp.toFloat())
            }
            host.deleteAppWidgetId(id)
        }
        host.stopListening()
    }
}

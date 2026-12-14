package com.sutstudio.numberedapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.RectF
import android.os.Bundle
import android.widget.RemoteViews
import com.sutstudio.numberedapp.WidgetCanvas.Align
import com.sutstudio.numberedapp.WidgetColors.DIM
import com.sutstudio.numberedapp.WidgetColors.GOLD
import com.sutstudio.numberedapp.WidgetColors.RED
import com.sutstudio.numberedapp.WidgetColors.SOFT
import com.sutstudio.numberedapp.WidgetColors.TEXT
import com.sutstudio.numberedapp.data.LiveResolver
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlin.math.min

/**
 * ويدجت «البث المباشر»:
 * - LiveWidget (عريض): بطاقة للإذاعة وبطاقة للقناة، مع أسهم للتنقل بين الإذاعات وبين القنوات.
 * - LiveSquareWidget (مربع): إذاعة أو قناة واحدة يختارها المستخدم عند الإضافة.
 * الأسماء والشعارات من ورقة «بث مباشر»، وصورة القناة من البث الجاري في يوتيوب.
 * الصور تُحفظ على الجهاز، والضغط يفتح قسم البث المباشر.
 */
abstract class LiveBaseWidget : AppWidgetProvider() {

    abstract val square: Boolean

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { LiveWidgets.update(context, square, it) }
        LiveWidgets.scheduleSync(context)
        LiveWidgets.syncIfStale(context, this)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        super.onAppWidgetOptionsChanged(context, manager, id, options)
        LiveWidgets.update(context, square, id)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_BOOT_COMPLETED -> {
                LiveWidgets.refreshAll(context)
                LiveWidgets.scheduleSync(context)
            }
            LiveWidgets.ACTION_SYNC -> {
                LiveWidgets.refreshAll(context)
                LiveWidgets.scheduleSync(context)
                LiveWidgets.syncIfStale(context, this, force = true)
            }
            LiveWidgets.ACTION_SWITCH -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val radio = intent.getBooleanExtra(LiveWidgets.EXTRA_RADIO, true)
                if (id != AppWidgetManager.INVALID_APPWIDGET_ID) LiveWidgets.switch(context, id, radio)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        val edit = context.getSharedPreferences(LiveWidgets.PREFS, Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { id ->
            edit.remove("station_$id").remove("radio_$id").remove("channel_$id")
        }
        edit.apply()
    }
}

class LiveWidget : LiveBaseWidget() {
    override val square = false
}

class LiveSquareWidget : LiveBaseWidget() {
    override val square = true
}

object LiveWidgets {

    const val ACTION_SYNC = "com.sutstudio.numberedapp.LIVE_SYNC"
    const val ACTION_SWITCH = "com.sutstudio.numberedapp.LIVE_SWITCH"
    const val EXTRA_RADIO = "radio"
    const val PREFS = "live_widget"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val SYNC_INTERVAL = 30 * 60_000L

    /** إذاعة أو قناة كما تُعرض في الويدجت. */
    data class Station(
        val key: String,
        val name: String,
        val radio: Boolean,
        val logo: String,
        val thumb: String?,
        val url: String = "",
        val channel: com.sutstudio.numberedapp.data.LiveChannel? = null
    )

    fun stations(context: Context): List<Station> {
        val lineup = LiveResolver(context).cachedLineup()
        val radios = lineup.radios.map { Station("radio:${it.name}", it.name, true, it.logo, null, url = it.url) }
        val channels = lineup.channels.map {
            Station(
                "channel:${it.name}", it.name, false, it.image.orEmpty(),
                it.videoId.takeIf { v -> v.isNotBlank() }?.let { v -> "https://i.ytimg.com/vi/$v/maxresdefault_live.jpg" },
                channel = it
            )
        }
        return radios + channels
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun chosenStation(context: Context, id: Int): String? = prefs(context).getString("station_$id", null)

    fun choose(context: Context, id: Int, key: String) {
        prefs(context).edit().putString("station_$id", key).apply()
    }

    fun switch(context: Context, id: Int, radio: Boolean) {
        val all = stations(context).filter { it.radio == radio }
        if (all.size < 2) return
        val key = if (radio) "radio_$id" else "channel_$id"
        val p = prefs(context)
        p.edit().putInt(key, (p.getInt(key, 0) + 1) % all.size).apply()
        update(context, false, id)
    }

    // ---------- الصور ----------

    private fun imageFile(context: Context, name: String): File {
        val dir = File(context.filesDir, "widget-img").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1").digest(name.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, hash)
    }

    private fun logoFile(context: Context, s: Station) = imageFile(context, "logo:" + s.logo)
    private fun thumbFile(context: Context, s: Station) = imageFile(context, "thumb:" + s.key)

    private fun loadImage(file: File, maxSide: Int): Bitmap? = try {
        if (!file.exists()) null else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSide && bounds.outHeight / (sample * 2) >= maxSide) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } catch (_: Exception) {
        null
    }

    private fun download(url: String, to: File): Boolean = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "NumberedApp-Android")
        try {
            if (conn.responseCode !in 200..299) false else {
                val tmp = File(to.path + ".tmp")
                conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                // نتأكد أنها صورة صالحة قبل استبدال القديمة
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(tmp.path, opts)
                val ok = opts.outWidth > 0
                if (ok) tmp.renameTo(to) else tmp.delete()
                ok
            }
        } finally {
            conn.disconnect()
        }
    } catch (_: Exception) {
        false
    }

    /** يحدّث الورقة وأرقام البث ويجلب الشعارات وصور القنوات (كل 30 دقيقة). */
    fun syncIfStale(context: Context, receiver: AppWidgetProvider, force: Boolean = false) {
        val p = prefs(context)
        val now = System.currentTimeMillis()
        if (!force && now - p.getLong(KEY_LAST_SYNC, 0L) < SYNC_INTERVAL) return
        if (!hasWidgets(context)) return
        p.edit().putLong(KEY_LAST_SYNC, now).apply()
        val pending = try { receiver.goAsync() } catch (_: Exception) { null }
        val app = context.applicationContext
        thread(name = "live-widget-sync") {
            try {
                syncNow(app)
                refreshAll(app)
            } catch (_: Exception) {
            } finally {
                pending?.finish()
            }
        }
    }

    /** المزامنة نفسها (تعمل في خيط خلفي). */
    fun syncNow(app: Context) {
        val resolver = LiveResolver(app)
        runCatching { runBlocking { resolver.refresh(resolver.cachedLineup()) } }
        for (s in stations(app)) {
            if (s.logo.startsWith("http")) {
                val f = logoFile(app, s)
                if (!f.exists()) download(s.logo, f)
            }
            s.thumb?.let { url ->
                val f = thumbFile(app, s)
                if (!download(url, f)) download(url.replace("maxresdefault_live", "mqdefault_live"), f)
            }
        }
    }

    private fun hasWidgets(context: Context): Boolean {
        val m = AppWidgetManager.getInstance(context)
        return m.getAppWidgetIds(ComponentName(context, LiveWidget::class.java)).isNotEmpty() ||
            m.getAppWidgetIds(ComponentName(context, LiveSquareWidget::class.java)).isNotEmpty()
    }

    fun scheduleSync(context: Context) {
        if (!hasWidgets(context)) return
        val intent = Intent(context, LiveWidget::class.java).apply { action = ACTION_SYNC }
        val pending = PendingIntent.getBroadcast(
            context, 9201, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.set(AlarmManager.RTC, System.currentTimeMillis() + SYNC_INTERVAL, pending)
    }

    // ---------- التحديث ----------

    fun refreshAll(context: Context) {
        val m = AppWidgetManager.getInstance(context)
        m.getAppWidgetIds(ComponentName(context, LiveWidget::class.java)).forEach { update(context, false, it) }
        m.getAppWidgetIds(ComponentName(context, LiveSquareWidget::class.java)).forEach { update(context, true, it) }
    }

    fun update(context: Context, square: Boolean, id: Int) {
        try {
            AppWidgetManager.getInstance(context).updateAppWidget(id, buildViews(context, square, id))
        } catch (_: Exception) {
        }
    }

    private fun switchIntent(context: Context, id: Int, radio: Boolean): PendingIntent {
        val intent = Intent(context, LiveWidget::class.java).apply {
            action = ACTION_SWITCH
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(EXTRA_RADIO, radio)
        }
        return PendingIntent.getBroadcast(
            context, id * 10 + if (radio) 1 else 2, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** الضغط على محطة: القناة تُفتح مباشرة في شاشة المشاهدة، والإذاعة تبدأ التشغيل في قسم البث. */
    private fun openStation(context: Context, s: Station?): PendingIntent {
        if (s == null) return openTabIntent(context, "live", 7300)
        val code = 7400 + (s.key.hashCode() and 0xFFF)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val ch = s.channel
        if (!s.radio && ch != null) {
            val intent = LiveActivity.intent(context, ch).apply {
                action = "com.sutstudio.numberedapp.WATCH_" + s.key.hashCode()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return PendingIntent.getActivity(context, code, intent, flags)
        }
        if (s.radio && s.url.isNotBlank()) {
            val intent = Intent(context, MainActivity::class.java).apply {
                action = "com.sutstudio.numberedapp.PLAY_" + s.key.hashCode()
                putExtra(MainActivity.EXTRA_OPEN_TAB, "live")
                putExtra(MainActivity.EXTRA_RADIO_URL, s.url)
                putExtra(MainActivity.EXTRA_RADIO_NAME, s.name)
                putExtra(MainActivity.EXTRA_RADIO_LOGO, s.logo)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            return PendingIntent.getActivity(context, code, intent, flags)
        }
        return openTabIntent(context, "live", 7300)
    }

    /** يبني شكل الويدجت (يُستخدم أيضًا في اختبار الرسم). */
    fun buildViews(context: Context, square: Boolean, id: Int, size: Pair<Float, Float>? = null): RemoteViews {
        val all = stations(context)
        val open = openTabIntent(context, "live", 7300)
        return if (square) {
            val key = chosenStation(context, id)
            val station = all.firstOrNull { it.key == key } ?: all.firstOrNull { !it.radio } ?: all.firstOrNull()
            val sizes = size?.let { listOf(it) } ?: widgetSizesDp(context, id, 170f, 170f)
            responsiveViews(sizes) { w, h, budget ->
                val c = WidgetCanvas(context, w, h, budget)
                drawSquare(context, c, station)
                RemoteViews(context.packageName, R.layout.widget_canvas).apply {
                    setImageViewBitmap(R.id.widget_image, c.bitmap)
                    setContentDescription(R.id.widget_image, "بث مباشر: ${station?.name.orEmpty()}")
                    setOnClickPendingIntent(R.id.widget_root, openStation(context, station))
                }
            }
        } else {
            val radios = all.filter { it.radio }
            val channels = all.filter { !it.radio }
            val p = prefs(context)
            val radio = radios.getOrNull(p.getInt("radio_$id", 0) % radios.size.coerceAtLeast(1))
            val channel = channels.getOrNull(p.getInt("channel_$id", 0) % channels.size.coerceAtLeast(1))
            val sizes = size?.let { listOf(it) } ?: widgetSizesDp(context, id, 340f, 170f)
            responsiveViews(sizes) { w, h, budget ->
                val c = WidgetCanvas(context, w, h, budget)
                drawWide(context, c, radio, channel, radios.size > 1, channels.size > 1)
                RemoteViews(context.packageName, R.layout.widget_live).apply {
                    setImageViewBitmap(R.id.live_image, c.bitmap)
                    setContentDescription(R.id.live_image, "بث مباشر: ${radio?.name.orEmpty()}، ${channel?.name.orEmpty()}")
                    setOnClickPendingIntent(R.id.live_header, open)
                    setOnClickPendingIntent(R.id.live_radio, openStation(context, radio))
                    setOnClickPendingIntent(R.id.live_channel, openStation(context, channel))
                    setOnClickPendingIntent(R.id.live_radio_switch, switchIntent(context, id, true))
                    setOnClickPendingIntent(R.id.live_channel_switch, switchIntent(context, id, false))
                }
            }
        }
    }

    // ---------- الرسم ----------

    private fun tileBg(c: WidgetCanvas, r: RectF) {
        c.canvas.drawRoundRect(r, 18f, 18f, c.fill(Color.argb(18, 255, 255, 255)))
        c.canvas.drawRoundRect(r, 18f, 18f, c.stroke(Color.argb(30, 255, 255, 255), 1f))
    }

    /** زر صغير للتنقل بين المحطات (أعلى يسار البطاقة). */
    private fun switchButton(c: WidgetCanvas, cx: Float, cy: Float, onImage: Boolean) {
        c.canvas.drawCircle(cx, cy, 15f, c.fill(if (onImage) Color.argb(170, 10, 13, 18) else Color.argb(22, 255, 255, 255)))
        c.canvas.drawCircle(cx, cy, 15f, c.stroke(Color.argb(60, 255, 255, 255), 1f))
        c.chevron(cx, cy, pointRight = false, color = TEXT, size = 5.5f, width = 2f)
    }

    /** شعار المحطة بزوايا دائرية، أو مربع ذهبي فيه أيقونة البث إن لم يتوفر. */
    private fun logoBox(context: Context, c: WidgetCanvas, s: Station?, r: RectF, circle: Boolean) {
        val bmp = s?.let { loadImage(logoFile(context, it), 256) }
        if (bmp != null) {
            c.image(bmp, r, r.width() * 0.22f, circle = circle)
        } else {
            if (circle) c.canvas.drawOval(r, c.fill(WidgetColors.alpha(GOLD, 0.15f)))
            else c.canvas.drawRoundRect(r, r.width() * 0.22f, r.width() * 0.22f, c.fill(WidgetColors.alpha(GOLD, 0.15f)))
            c.liveIcon(r.centerX(), r.centerY(), r.width() / 48f)
        }
        if (circle) c.canvas.drawOval(r, c.stroke(WidgetColors.alpha(GOLD, 0.55f), 1.2f))
    }

    private fun drawWide(context: Context, c: WidgetCanvas, radio: Station?, channel: Station?, moreRadios: Boolean, moreChannels: Boolean) {
        val w = c.w
        val h = c.h
        c.card()
        val right = w - 18f
        c.liveIcon(right - 14f, 25f, 0.8f)
        c.text("بث مباشر", 15f, TEXT, right - 34f, 25f)
        val logo = WidgetCanvas.loadResource(context, R.drawable.widget_logo_numbered)
        if (logo != null) {
            val lh = 20f
            val lw = lh * logo.width / logo.height
            c.canvas.drawBitmap(logo, null, RectF(18f, 25f - lh / 2f, 18f + lw, 25f + lh / 2f),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply { alpha = 200 })
        }

        val top = 46f
        val bottom = h - 12f
        val mid = w / 2f
        val tileH = bottom - top

        // الإذاعة (يمين)
        val rr = RectF(mid + 5f, top, right, bottom)
        tileBg(c, rr)
        // الشعار والاسم في منتصف المساحة فوق سطر «مباشر»
        val areaTop = top + 8f
        val areaBottom = bottom - 34f
        val rl = min(rr.width() * 0.5f, areaBottom - areaTop - 30f).coerceIn(26f, 96f)
        val blockTop = areaTop + ((areaBottom - areaTop) - (rl + 28f)) / 2f
        logoBox(context, c, radio, RectF(rr.centerX() - rl / 2f, blockTop, rr.centerX() + rl / 2f, blockTop + rl), circle = false)
        c.text(radio?.name ?: "لا توجد إذاعة", 12.5f, TEXT, rr.centerX(), blockTop + rl + 16f, Align.CENTER, rr.width() - 16f)
        c.canvas.drawCircle(rr.right - 16f, bottom - 17f, 3f, c.fill(RED))
        c.text("مباشر", 10f, RED, rr.right - 24f, bottom - 17f)
        c.playButton(rr.left + 22f, bottom - 18f, 12f)
        if (moreRadios) switchButton(c, rr.left + 20f, top + 20f, onImage = false)

        // القناة (يسار) بصورة البث
        val cr = RectF(18f, top, mid - 5f, bottom)
        val thumb = channel?.let { loadImage(thumbFile(context, it), 640) }
        if (thumb != null) {
            c.image(thumb, cr, 18f, shade = true)
            c.canvas.drawRoundRect(cr, 18f, 18f, c.stroke(Color.argb(34, 255, 255, 255), 1f))
        } else {
            tileBg(c, cr)
            val l = min(cr.width() * 0.5f, tileH - 80f).coerceIn(26f, 96f)
            val lt = top + (tileH - 44f - l) / 2f
            logoBox(context, c, channel, RectF(cr.centerX() - l / 2f, lt, cr.centerX() + l / 2f, lt + l), circle = true)
        }
        c.liveBadge(cr.right - 10f, top + 17f)
        logoBox(context, c, channel, RectF(cr.right - 38f, bottom - 38f, cr.right - 10f, bottom - 10f), circle = true)
        c.text(channel?.name ?: "لا توجد قناة", 11.5f, TEXT, cr.right - 44f, bottom - 24f, maxWidth = cr.width() - 80f)
        c.playButton(cr.left + 22f, bottom - 24f, 12f)
        if (moreChannels) switchButton(c, cr.left + 20f, top + 20f, onImage = thumb != null)
    }

    private fun drawSquare(context: Context, c: WidgetCanvas, s: Station?) {
        val w = c.w
        val h = c.h
        val full = RectF(0f, 0f, w, h)
        val thumb = s?.takeIf { !it.radio }?.let { loadImage(thumbFile(context, it), 640) }
        if (thumb != null && s != null) {
            // القناة: صورة البث تملأ المربع
            c.image(thumb, full, 24f, shade = true)
            c.canvas.drawRoundRect(RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), 24f, 24f, c.stroke(Color.argb(30, 255, 255, 255), 1f))
            c.liveBadge(w - 12f, 22f)
            logoBox(context, c, s, RectF(w - 46f, h - 50f, w - 14f, h - 18f), circle = true)
            c.text(s.name, 12.5f, TEXT, w - 54f, h - 42f, maxWidth = w - 70f)
            c.text("اضغط للمشاهدة", 9f, SOFT, w - 54f, h - 25f, maxWidth = w - 70f)
            return
        }
        // الإذاعة (أو قناة بدون صورة): الشعار والاسم والموجات في منتصف المساحة
        c.card()
        c.liveBadge(w - 12f, 22f)
        val areaTop = 38f
        val areaBottom = h - 12f
        val logo = min(min(w * 0.55f, 120f), areaBottom - areaTop - 64f).coerceAtLeast(36f)
        val blockH = logo + 18f + 30f
        val top = areaTop + (areaBottom - areaTop - blockH) / 2f
        logoBox(context, c, s, RectF(w / 2f - logo / 2f, top, w / 2f + logo / 2f, top + logo), circle = s?.radio == false)
        c.text(s?.name ?: "بث مباشر", 13f, TEXT, w / 2f, top + logo + 18f, Align.CENTER, w - 24f)
        if (s?.radio != false) {
            // موجات صوت
            val heights = floatArrayOf(6f, 12f, 18f, 10f, 15f, 8f, 13f, 5f)
            val y = top + logo + 42f
            val startX = w / 2f - (heights.size * 6f) / 2f
            heights.forEachIndexed { i, hh ->
                val x = startX + i * 6f
                c.canvas.drawRoundRect(RectF(x, y - hh / 2f, x + 3f, y + hh / 2f), 1.5f, 1.5f, c.fill(WidgetColors.alpha(GOLD, 0.8f)))
            }
        } else {
            c.text("اضغط للمشاهدة", 9.5f, SOFT, w / 2f, top + logo + 40f, Align.CENTER)
        }
    }
}

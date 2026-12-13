package com.sutstudio.numberedapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * يعرف رقم البث المباشر الحالي لكل قناة تلقائيًا، فلا تحتاج تعدّل الرابط كل ما تغيّر البث.
 *
 * الترتيب:
 * 1. شيت «البث» في Google Sheets (اختياري): لو كتبت فيه رابطًا لقناة، يُستخدم هو.
 * 2. صفحة البث المباشر للقناة في يوتيوب: يُقرأ منها رقم البث الجاري الآن.
 * 3. آخر رقم نجح سابقًا (محفوظ على الجهاز).
 * 4. الرقم الافتراضي في Config.
 */
class LiveResolver(context: Context) {

    private val prefs = context.getSharedPreferences("numbered_live", Context.MODE_PRIVATE)

    fun lastKnown(ch: LiveChannel): String = prefs.getString(ch.channelId, null) ?: ch.videoId

    suspend fun resolveAll(channels: List<LiveChannel>): Map<String, String> = withContext(Dispatchers.IO) {
        val overrides = runCatching { sheetOverrides() }.getOrDefault(emptyMap())
        channels.associate { ch ->
            val id = overrideFor(ch, overrides)
                ?: runCatching { fromYouTube(ch) }.getOrNull()
                ?: lastKnown(ch)
            prefs.edit().putString(ch.channelId, id).apply()
            ch.channelId to id
        }
    }

    private fun overrideFor(ch: LiveChannel, overrides: Map<String, String>): String? =
        overrides.entries.firstOrNull { (key, _) ->
            key == ch.channelId || ch.name.contains(key) || key.contains(ch.name)
        }?.value

    /** شيت «البث»: العمود الأول اسم القناة (مثل «القرآن» أو «السنة»)، والثاني رابط يوتيوب أو رقم الفيديو. */
    private fun sheetOverrides(): Map<String, String> =
        Gviz.rows(Http.get(Config.sheetUrl(Config.SHEET_LIVE)))
            .mapNotNull { r ->
                val key = r.getOrNull(0).orEmpty().trim()
                val id = extractVideoId(r.getOrNull(1).orEmpty())
                if (key.isBlank() || id == null) null else key to id
            }
            .toMap()

    /** صفحة /live للقناة تحوّل للبث الجاري، ورقمه موجود في الرابط الأساسي للصفحة. */
    private fun fromYouTube(ch: LiveChannel): String? {
        val html = Http.get(
            "https://www.youtube.com/channel/${ch.channelId}/live",
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36",
                "Accept-Language" to "ar,en;q=0.8",
                "Cookie" to "CONSENT=YES+1; SOCS=CAI"
            )
        )
        val canonical = Regex("""<link rel="canonical" href="https://www\.youtube\.com/watch\?v=([\w-]{11})"""")
            .find(html)?.groupValues?.get(1)
            ?: return null
        // نتأكد أنه بث جارٍ فعلًا وليس فيديو عاديًا
        val live = html.contains("\"isLiveNow\":true") || html.contains("\"isLive\":true") ||
            html.contains("\"isLiveContent\":true")
        return if (live) canonical else null
    }

    companion object {
        private val idPatterns = listOf(
            Regex("""(?:v=|youtu\.be/|/live/|/embed/|/shorts/)([\w-]{11})"""),
            Regex("""^([\w-]{11})$""")
        )

        fun extractVideoId(text: String): String? {
            val t = text.trim()
            for (p in idPatterns) p.find(t)?.let { return it.groupValues[1] }
            return null
        }
    }
}

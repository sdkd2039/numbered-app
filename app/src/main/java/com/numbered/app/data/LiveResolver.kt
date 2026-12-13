package com.sutstudio.numberedapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * قسم البث المباشر يُدار من ورقة «بث مباشر» في جوجل شيت:
 *
 *   النوع  | الاسم               | رابط البث                                   | رابط الصورة
 *   إذاعة  | إذاعة القرآن الكريم | https://...playlist.m3u8                     | https://...png
 *   مرئي   | قناة القرآن الكريم  | https://www.youtube.com/channel/UC.../live    | https://...png
 *
 * - أي إذاعة أو قناة تُضاف للورقة تظهر في التطبيق، بنفس ترتيب الصفوف.
 * - رابط القناة إذا كان صفحة «مباشر» (/live أو رابط القناة أو @الحساب)، يعرف التطبيق البث الجاري تلقائيًا.
 *   وإذا كان رابط فيديو محدد (watch?v=)، يُعرض ذاك الفيديو كما هو.
 * - آخر نسخة من الورقة تُحفظ على الجهاز، والقيم في Config احتياط لو ما توفرت.
 */
class LiveResolver(context: Context) {

    private val prefs = context.getSharedPreferences("numbered_live", Context.MODE_PRIVATE)
    private val cache = DiskCache(context)

    /** آخر محتوى محفوظ (يظهر فورًا عند فتح القسم). */
    fun cachedLineup(): LiveLineup {
        val saved = cache.read(CACHE)?.let { runCatching { parseLineup(it) }.getOrNull() }
            ?.takeIf { it.radios.isNotEmpty() || it.channels.isNotEmpty() }
            ?: Config.defaultLineup
        return saved.copy(channels = saved.channels.map { it.copy(videoId = lastKnown(it)) })
    }

    /** يقرأ الورقة ويعرف أرقام البث الحالية. لو تعذر الاتصال يبقى المحتوى الحالي. */
    suspend fun refresh(current: LiveLineup): LiveLineup = withContext(Dispatchers.IO) {
        val fromSheet = runCatching {
            val raw = Http.get(Config.sheetUrl(Config.SHEET_LIVE))
            parseLineup(raw).takeIf { it.radios.isNotEmpty() || it.channels.isNotEmpty() }
                ?.also { cache.write(CACHE, raw) }
        }.getOrNull()
        val lineup = fromSheet ?: current
        coroutineScope {
            lineup.copy(channels = lineup.channels.map { ch -> async { resolve(ch) } }.awaitAll())
        }
    }

    /**
     * لروابط «مباشر»: آخر رقم بث تأكدنا أنه من نفس القناة، وإلا فارغ
     * (فيعرض المشغّل بث القناة نفسها بدل فيديو قديم قد يكون لقناة أخرى).
     */
    private fun lastKnown(ch: LiveChannel): String =
        if (ch.pageUrl == null) ch.videoId else prefs.getString(key(ch), null).orEmpty()

    private fun key(ch: LiveChannel) = "v:" + (ch.pageUrl ?: ch.name)

    /** رقم البث الجاري الآن للقناة (للروابط من نوع «مباشر» فقط). */
    private fun resolve(ch: LiveChannel): LiveChannel {
        val page = ch.pageUrl ?: return ch
        val found = runCatching { fromYouTube(page) }.getOrNull()
        val liveId = found?.first
        if (liveId != null) prefs.edit().putString(key(ch), liveId).apply()
        return ch.copy(
            videoId = liveId ?: lastKnown(ch),
            channelId = ch.channelId.ifBlank { found?.second.orEmpty() }
        )
    }

    /** يقرأ من صفحة «مباشر» في يوتيوب رقم البث الجاري ومعرّف القناة. */
    private fun fromYouTube(pageUrl: String): Pair<String?, String?> {
        val html = Http.get(
            pageUrl,
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36",
                "Accept-Language" to "ar,en;q=0.8",
                "Cookie" to "CONSENT=YES+1; SOCS=CAI"
            )
        )
        val channelId = Regex(""""externalId":"(UC[\w-]{22})"""").find(html)?.groupValues?.get(1)
            ?: Regex("""youtube\.com/channel/(UC[\w-]{22})""").find(html)?.groupValues?.get(1)
        val canonical = Regex("""<link rel="canonical" href="https://www\.youtube\.com/watch\?v=([\w-]{11})"""")
            .find(html)?.groupValues?.get(1)
        // نتأكد أنه بث جارٍ فعلًا وليس فيديو عاديًا
        val live = html.contains("\"isLiveNow\":true") || html.contains("\"isLive\":true") ||
            html.contains("\"isLiveContent\":true")
        return (if (live) canonical else null) to channelId
    }

    companion object {
        private const val CACHE = "live.txt"

        private val videoPatterns = listOf(
            Regex("""(?:[?&]v=|youtu\.be/|/embed/|/shorts/)([\w-]{11})"""),
            Regex("""youtube\.com/live/([\w-]{11})"""),
            Regex("""^([\w-]{11})$""")
        )
        private val channelPattern = Regex("""/channel/(UC[\w-]{22})""")
        private val handlePattern = Regex("""youtube\.com/(@[^/?#\s]+)""")

        fun extractVideoId(text: String): String? {
            val t = text.trim()
            for (p in videoPatterns) p.find(t)?.let { return it.groupValues[1] }
            return null
        }

        private fun isYouTube(url: String) = url.contains("youtube.com") || url.contains("youtu.be")

        /** صفوف الورقة → إذاعات وقنوات. */
        fun parseLineup(raw: String): LiveLineup {
            val radios = ArrayList<RadioStation>()
            val channels = ArrayList<LiveChannel>()
            for (r in Gviz.rows(raw)) {
                val type = r.getOrNull(0).orEmpty().trim()
                val name = r.getOrNull(1).orEmpty().trim()
                val url = r.getOrNull(2).orEmpty().trim()
                val image = r.getOrNull(3).orEmpty().trim().takeIf { it.startsWith("http") }
                if (type == "النوع" || name.isBlank() || url.isBlank()) continue

                val isRadio = type.contains("إذاع") || type.contains("اذاع") || type.contains("راديو") ||
                    (type.isBlank() && !isYouTube(url))
                if (isRadio) {
                    if (url.startsWith("http")) radios.add(RadioStation(name, image.orEmpty(), url))
                    continue
                }
                if (!isYouTube(url) && extractVideoId(url) == null) continue

                val channelId = channelPattern.find(url)?.groupValues?.get(1).orEmpty()
                val fixedVideo = extractVideoId(url)
                val handle = handlePattern.find(url)?.groupValues?.get(1)
                val page = when {
                    fixedVideo != null -> null
                    channelId.isNotEmpty() -> "https://www.youtube.com/channel/$channelId/live"
                    handle != null -> "https://www.youtube.com/$handle/live"
                    else -> null
                }
                if (fixedVideo == null && page == null) continue
                channels.add(LiveChannel(name, channelId, fixedVideo.orEmpty(), image, page))
            }
            return LiveLineup(radios, channels)
        }
    }
}

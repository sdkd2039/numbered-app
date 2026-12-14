package com.sutstudio.numberedapp.data

import android.content.Context
import com.sutstudio.numberedapp.DhikrRepository
import com.sutstudio.numberedapp.RemainingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * مصدر المحتوى للتطبيق: يقرأ النسخة المحفوظة أولًا ثم يحدّث من الإنترنت.
 * الأذكار والمواعيد لها نسخة مضمّنة داخل التطبيق فتعمل حتى أول مرة بدون إنترنت.
 */
class ContentRepository(private val context: Context) {

    private val cache = DiskCache(context)

    // ---------- التلاوات ----------

    suspend fun cachedTelawat(): List<Telawa>? = withContext(Dispatchers.IO) {
        cache.read(TELAWAT)?.let { runCatching { parseTelawat(it) }.getOrNull() }
    }

    suspend fun fetchTelawat(): List<Telawa> = withContext(Dispatchers.IO) {
        val raw = Http.get(Config.sheetUrl(Config.SHEET_TELAWAT))
        val list = parseTelawat(raw)
        cache.write(TELAWAT, raw)
        list
    }

    private fun parseTelawat(raw: String): List<Telawa> =
        Gviz.rows(raw)
            .mapNotNull { r ->
                val url = r.getOrNull(2).orEmpty()
                if (!url.startsWith("http")) null
                else Telawa(r.getOrNull(0).orEmpty(), r.getOrNull(1).orEmpty(), url)
            }
            .reversed() // الأحدث أولًا مثل الموقع

    // ---------- الأذكار ----------

    suspend fun cachedDhikr(): List<Dhikr> = withContext(Dispatchers.IO) {
        cache.read(DHIKR)?.let { runCatching { parseDhikr(it) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: bundledDhikr()
    }

    suspend fun fetchDhikr(): List<Dhikr> = withContext(Dispatchers.IO) {
        val raw = Http.get(Config.sheetUrl(Config.SHEET_DHIKR))
        val list = parseDhikr(raw)
        if (list.isNotEmpty()) cache.write(DHIKR, raw)
        list
    }

    private fun parseDhikr(raw: String): List<Dhikr> =
        Gviz.rows(raw).mapNotNull { r ->
            val cat = r.getOrNull(0).orEmpty()
            val text = r.getOrNull(1).orEmpty()
            if (cat.isBlank() || text.isBlank()) return@mapNotNull null
            val target = r.getOrNull(2)?.toDoubleOrNull()?.toInt()?.coerceAtLeast(1) ?: 1
            val id = r.getOrNull(3).orEmpty().ifBlank { "auto_" + text.hashCode() }
            Dhikr(cat, text, target, id)
        }

    private fun bundledDhikr(): List<Dhikr> =
        DhikrRepository.load(context).map {
            Dhikr(
                category = it.category,
                text = it.text,
                target = it.count.coerceAtLeast(1),
                id = it.id.ifBlank { "auto_" + it.text.hashCode() }
            )
        }

    // ---------- نبض العدة ----------

    suspend fun cachedPulse(): List<PulsePost>? = withContext(Dispatchers.IO) {
        cache.read(PULSE)?.let { runCatching { parsePulse(it) }.getOrNull() }
    }

    suspend fun fetchPulse(): List<PulsePost> = withContext(Dispatchers.IO) {
        val raw = Http.get(Config.PULSE_URL + "?_t=" + System.currentTimeMillis())
        val list = parsePulse(raw)
        cache.write(PULSE, raw)
        list
    }

    private fun parsePulse(raw: String): List<PulsePost> {
        val arr = JSONArray(raw.trim())
        val total = arr.length()
        val out = ArrayList<PulsePost>(total)
        // نفس ترقيم الموقع: آخر منشور يحمل الرقم الأكبر
        for (i in total - 1 downTo 0) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                PulsePost(
                    number = i + 1,
                    title = o.optString("title").trim(),
                    text = o.optString("text").trim(),
                    image = o.optString("image").trim().takeIf { it.startsWith("http") }
                )
            )
        }
        return out
    }

    // ---------- المتبقي ----------

    /** آخر نسخة من ورقة «المتبقي»، وإلا المواعيد المضمّنة في التطبيق. */
    suspend fun occasions(): List<Occasion> = withContext(Dispatchers.IO) {
        RemainingRepository.load(context).map(::toOccasion)
    }

    /** يقرأ ورقة «المتبقي» من الشيت ويحفظها (يستخدمها الويدجت أيضًا). */
    suspend fun fetchOccasions(): List<Occasion> = withContext(Dispatchers.IO) {
        val raw = Http.get(Config.sheetUrl(Config.SHEET_REMAINING))
        val list = RemainingRepository.fromGviz(raw)
        if (list.isNotEmpty()) cache.write(RemainingRepository.CACHE_FILE, raw)
        list.map(::toOccasion)
    }

    private fun toOccasion(it: com.sutstudio.numberedapp.RemainingItem) =
        Occasion(it.name, it.hijriDate, it.gregorianDate, it.gregorianMillis)

    private companion object {
        const val TELAWAT = "telawat.txt"
        const val DHIKR = "dhikr.txt"
        const val PULSE = "pulse.json"
    }
}

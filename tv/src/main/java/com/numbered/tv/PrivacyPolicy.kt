package com.sutstudio.numberedtv

import android.content.Context
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.DiskCache
import com.sutstudio.numberedapp.data.Http

data class PolicySection(val title: String, val paragraphs: List<String>)

data class Policy(val updated: String, val sections: List<PolicySection>)

/** سياسة الخصوصية من صفحة الموقع نفسها، مع آخر نسخة محفوظة ونسخة مضمّنة تعمل بدون إنترنت. */
object PrivacyPolicy {

    private const val URL = Config.SITE_URL + "Privacy-Policy"
    private const val CACHE = "privacy-policy.html"
    private const val ASSET = "pages/privacy-policy.html"

    private val SECTION = Regex("""<section[^>]*class="policy-section"[^>]*>([\s\S]*?)</section>""")
    private val HEADING = Regex("""<h2[^>]*>([\s\S]*?)</h2>""")
    private val DROP = Regex("""<svg[\s\S]*?</svg>|<!--[\s\S]*?-->|<span class="section-number">[\s\S]*?</span>""")
    private val ITEM = Regex("""<li[^>]*>""")
    private val BLOCK = Regex("""</?(?:p|li|ul|ol|div|a|h3|h4|br|strong)\b[^>]*>""")
    private val TAG = Regex("""<[^>]+>""")
    private val SPACES = Regex("""\s+""")
    private val UPDATED = Regex("""آخر تحديث:[^<]*""")

    /** تُقرأ خارج الخيط الرئيسي. */
    fun local(context: Context): Policy? =
        DiskCache(context).read(CACHE)?.let(::parse)
            ?: try {
                parse(context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })
            } catch (_: Exception) {
                null
            }

    fun fetch(context: Context): Policy? =
        try {
            val html = Http.get(URL)
            parse(html)?.also { DiskCache(context).write(CACHE, html) }
        } catch (_: Exception) {
            null
        }

    /** null إذا تغيّر شكل الصفحة ولم نجد فيها أقسامًا، فتبقى النسخة السابقة. */
    fun parse(html: String): Policy? {
        val sections = SECTION.findAll(html).mapNotNull { match ->
            val body = match.groupValues[1].replace(DROP, " ")
            val title = HEADING.find(body)?.groupValues?.get(1)?.let(::text).orEmpty()
            val paragraphs = body.replace(HEADING, " ")
                .replace(ITEM, "\u0000• ")
                .replace(BLOCK, "\u0000")
                .split('\u0000')
                .map(::text)
                .filter { it.isNotEmpty() && it != "•" }
            if (title.isEmpty() || paragraphs.isEmpty()) null else PolicySection(title, paragraphs)
        }.toList()
        if (sections.isEmpty()) return null
        return Policy(UPDATED.find(html)?.value?.let(::text).orEmpty(), sections)
    }

    private fun text(html: String): String = html
        .replace(TAG, " ")
        .replace("&nbsp;", " ")
        .replace("&copy;", "©")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")
        .replace(SPACES, " ")
        .trim()
}

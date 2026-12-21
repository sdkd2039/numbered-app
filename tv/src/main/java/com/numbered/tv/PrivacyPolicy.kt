package com.sutstudio.numberedtv

import android.content.Context
import com.sutstudio.numberedapp.data.Config
import com.sutstudio.numberedapp.data.DiskCache
import com.sutstudio.numberedapp.data.Http

sealed interface PolicyBlock {
    data class Text(val text: String) : PolicyBlock
    data class Bullet(val text: String) : PolicyBlock

    /** عنوان وقيمته معًا: بريد أو موقع أو رابط. */
    data class Contact(val label: String, val value: String) : PolicyBlock
    data class Note(val text: String) : PolicyBlock
}

data class PolicySection(val title: String, val blocks: List<PolicyBlock>)

data class Policy(val updated: String, val sections: List<PolicySection>)

/**
 * سياسة الخصوصية من صفحة الموقع نفسها، مع آخر نسخة محفوظة ونسخة مضمّنة تعمل بدون إنترنت.
 * ما يخص الإشعارات (OneSignal) لا يظهر هنا لأن تطبيق التلفزيون لا يستخدمها؛ يبقى في الموقع لتطبيق الجوال.
 */
object PrivacyPolicy {

    private const val URL = Config.SITE_URL + "Privacy-Policy"
    private const val NOTIFICATIONS = "الإشعارات"
    private const val CACHE = "privacy-policy.html"
    private const val ASSET = "pages/privacy-policy.html"

    private val SECTION = Regex("""<section[^>]*class="policy-section"[^>]*>([\s\S]*?)</section>""")
    private val HEADING = Regex("""<h2[^>]*>([\s\S]*?)</h2>""")
    private val DROP = Regex("""<svg[\s\S]*?</svg>|<!--[\s\S]*?-->|<span class="section-number">[\s\S]*?</span>""")
    private val LINK = Regex("""<a\b[^>]*href="https?://([^"]+)"[^>]*>([\s\S]*?)</a>""")
    private val ADDRESS = Regex("""\S+@\S+|[\w.-]+\.[a-z]{2,}""")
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
                .replace(LINK) { m ->
                    // رابط بنص وصفي: نحتفظ بعنوانه لأن التلفزيون لا يفتح الروابط
                    val label = text(m.groupValues[2])
                    if (label.isEmpty() || ADDRESS.matches(label)) m.value
                    else "\u0000$label\u0001${m.groupValues[1]}\u0000"
                }
                .replace(ITEM, "\u0000• ")
                .replace(BLOCK, "\u0000")
                .split('\u0000')
                .map(::text)
                .filter { it.isNotEmpty() && it != "•" }
            if (title.isEmpty() || paragraphs.isEmpty() || title == NOTIFICATIONS) null
            else PolicySection(
                title,
                blocks(paragraphs).filterNot { it is PolicyBlock.Bullet && NOTIFICATIONS in it.text }
            )
        }.toList()
        if (sections.isEmpty()) return null
        return Policy(UPDATED.find(html)?.value?.let(::text).orEmpty(), sections)
    }

    private fun blocks(paragraphs: List<String>): List<PolicyBlock> {
        val content = ArrayList<PolicyBlock>()
        val notes = ArrayList<PolicyBlock>()
        paragraphs.forEachIndexed { i, p ->
            val next = paragraphs.getOrNull(i + 1)
            when {
                p.startsWith("•") -> content.add(PolicyBlock.Bullet(p.removePrefix("•").trim()))
                '\u0001' in p -> content.add(
                    PolicyBlock.Contact(p.substringBefore('\u0001').trim(), p.substringAfter('\u0001').trim().trimEnd('/'))
                )
                // عنوان يليه بريد أو موقع
                next != null && ADDRESS.matches(next) -> content.add(PolicyBlock.Contact(p, next))
                ADDRESS.matches(p) && i > 0 -> Unit
                // «لمزيد من المعلومات:» قبل بطاقة الرابط مباشرة
                p.endsWith(":") && next != null && '\u0001' in next -> Unit
                p.last() in ".:؟!" -> content.add(PolicyBlock.Text(p))
                else -> notes.add(PolicyBlock.Note(p))
            }
        }
        return content + notes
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

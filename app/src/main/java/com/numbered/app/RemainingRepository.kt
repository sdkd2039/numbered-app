package com.sutstudio.numberedapp

import android.content.Context
import com.sutstudio.numberedapp.data.Gviz
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class RemainingItem(
    val name: String,
    val hijriDate: String,
    val gregorianDate: String,
    val gregorianMillis: Long
)

/**
 * مواعيد «المتبقي».
 *
 * المصدر الأول: ورقة «المتبقي» في جوجل شيت (آخر نسخة محفوظة على الجهاز)،
 * فيكفي تعديل التاريخ في الشيت يدويًا ليتغيّر في التطبيق والويدجت.
 * الاحتياط: ملف المواعيد المضمّن داخل التطبيق.
 *
 * أعمدة الورقة: A الاسم، B التاريخ الهجري، C التاريخ الميلادي.
 * التاريخ الميلادي يُكتب نصًا مثل «8 فبراير 2027 م»، أو كتاريخ عادي في الشيت (2027/02/08).
 */
object RemainingRepository {

    private const val CSV_PATH = "data/معدودات - المتبقي.csv"

    /** اسم ملف النسخة المحفوظة من ورقة «المتبقي» داخل مجلد content-cache. */
    const val CACHE_FILE = "remaining.txt"

    private val timeZone = TimeZone.getTimeZone("Asia/Riyadh")

    private val arabicMonths = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    fun load(context: Context): List<RemainingItem> =
        loadCached(context).ifEmpty { loadBundled(context) }

    /** المواعيد من آخر نسخة محفوظة من الشيت (فارغة إن لم تُحفظ بعد). */
    fun loadCached(context: Context): List<RemainingItem> = try {
        val file = File(File(context.filesDir, "content-cache"), CACHE_FILE)
        if (file.exists()) fromGviz(file.readText(Charsets.UTF_8)) else emptyList()
    } catch (_: Exception) {
        emptyList()
    }

    fun loadBundled(context: Context): List<RemainingItem> = try {
        context.assets.open(CSV_PATH).use { input ->
            val rows = input.bufferedReader(StandardCharsets.UTF_8).readLines()
                .map { it.removePrefix("﻿").trim() }
                .filter { it.isNotBlank() }
                .map { parseCsvLine(it) }
            fromRows(rows)
        }
    } catch (_: Exception) {
        emptyList()
    }

    /** قراءة ردّ ورقة «المتبقي» (gviz). */
    fun fromGviz(raw: String): List<RemainingItem> = fromRows(Gviz.rows(raw))

    fun fromRows(rows: List<List<String>>): List<RemainingItem> =
        rows.mapNotNull { r ->
            val name = r.getOrNull(0)?.trim().orEmpty()
            val hijri = r.getOrNull(1)?.trim().orEmpty()
            val greg = r.getOrNull(2)?.trim().orEmpty()
            if (name.isBlank() || greg.isBlank()) return@mapNotNull null
            // سطر العناوين
            if (name.contains("الاسم") || hijri.contains("الهجري") || greg.contains("الميلادي")) return@mapNotNull null
            val millis = parseDate(greg) ?: return@mapNotNull null
            RemainingItem(
                name = name,
                hijriDate = hijri,
                gregorianDate = if (greg.any { it in 'ء'..'ي' }) greg else arabicDate(millis),
                gregorianMillis = millis
            )
        }.sortedBy { it.gregorianMillis }.let(::currentYearOnly)

    /**
     * مناسبات السنة الهجرية الحالية فقط: سنة أقرب مناسبة قادمة (الآن 1448 هـ / 2027 م).
     * فلا تظهر مواعيد السنوات التالية حتى لو كانت في الشيت.
     */
    private fun currentYearOnly(items: List<RemainingItem>): List<RemainingItem> {
        val now = System.currentTimeMillis()
        val year = items.firstOrNull { it.gregorianMillis > now }?.let { hijriYear(it.hijriDate) } ?: return items
        return items.filter { hijriYear(it.hijriDate).let { y -> y == null || y == year } }
    }

    private fun hijriYear(hijri: String): Int? {
        val digits = hijri
            .replace(Regex("[٠-٩]")) { (it.value[0] - '٠').toString() }
            .replace(Regex("[۰-۹]")) { (it.value[0] - '۰').toString() }
        return Regex("""\d{4}""").find(digits)?.value?.toIntOrNull()
    }

    fun nextUpcoming(context: Context, nowMillis: Long): RemainingItem? =
        load(context).filter { it.gregorianMillis > nowMillis }.minByOrNull { it.gregorianMillis }

    fun previousEvent(context: Context, nextEvent: RemainingItem): RemainingItem? =
        load(context).filter { it.gregorianMillis < nextEvent.gregorianMillis }.maxByOrNull { it.gregorianMillis }

    /** «8 فبراير 2027 م» من الوقت. */
    private fun arabicDate(millis: Long): String {
        val c = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return "${c.get(Calendar.DAY_OF_MONTH)} ${arabicMonths[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)} م"
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> { current.append('"'); i++ }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> { result.add(current.toString()); current.setLength(0) }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    private fun midnight(year: Int, month0: Int, day: Int): Long? {
        if (month0 !in 0..11 || day !in 1..31 || year < 2000) return null
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month0, day, 0, 0, 0)
        }.timeInMillis
    }

    /**
     * يقبل: «8 فبراير 2027 م»، أو تاريخ خلية جوجل شيت Date(2027,1,8)،
     * أو 2027-02-08 / 2027/02/08، أو 8/2/2027.
     */
    fun parseDate(value: String): Long? {
        var text = value.trim()
            .replace(Regex("[٠-٩]")) { (it.value[0] - '٠').toString() }
            .replace(Regex("[۰-۹]")) { (it.value[0] - '۰').toString() }

        // خلية تاريخ من جوجل شيت: Date(سنة, شهر يبدأ من 0, يوم, ...)
        Regex("""Date\((\d+),\s*(\d+),\s*(\d+)""").find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return midnight(y.toInt(), mo.toInt(), d.toInt())
        }
        // سنة-شهر-يوم
        Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})""").find(text)?.let { m ->
            val (y, mo, d) = m.destructured
            return midnight(y.toInt(), mo.toInt() - 1, d.toInt())
        }
        // يوم/شهر/سنة
        Regex("""^(\d{1,2})[-/.](\d{1,2})[-/.](\d{4})""").find(text)?.let { m ->
            val (d, mo, y) = m.destructured
            return midnight(y.toInt(), mo.toInt() - 1, d.toInt())
        }

        // نحذف «م» الختامية فقط (رمز الميلادي)، لا الحرف داخل «مارس» و«مايو»
        text = text.replace(Regex("\\s*م\\s*$"), "").trim()
        val english = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val aliases = mapOf("ابريل" to 3, "إبريل" to 3, "اغسطس" to 7, "اكتوبر" to 9)
        arabicMonths.forEachIndexed { i, m -> text = text.replace(m, english[i]) }
        aliases.forEach { (k, i) -> text = text.replace(k, english[i]) }

        for (format in listOf("d MMMM yyyy", "d MMM yyyy")) {
            val formatter = SimpleDateFormat(format, Locale.ENGLISH).apply {
                timeZone = this@RemainingRepository.timeZone
                isLenient = false
            }
            val pos = ParsePosition(0)
            val date = formatter.parse(text, pos)
            if (date != null && pos.index == text.length) {
                val c = Calendar.getInstance(timeZone).apply { time = date }
                return midnight(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
            }
        }
        return null
    }
}

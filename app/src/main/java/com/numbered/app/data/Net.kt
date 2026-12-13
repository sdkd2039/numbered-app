package com.sutstudio.numberedapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** طلبات الشبكة البسيطة (بدون مكتبات إضافية). */
object Http {

    @Throws(IOException::class)
    fun get(url: String, headers: Map<String, String> = emptyMap()): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 20_000
        conn.instanceFollowRedirects = true
        conn.useCaches = false
        conn.setRequestProperty("User-Agent", "NumberedApp-Android")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

/** حفظ آخر نسخة من كل مصدر على الجهاز حتى يفتح التطبيق فورًا وبدون إنترنت. */
class DiskCache(context: Context) {

    private val dir = File(context.filesDir, "content-cache").apply { mkdirs() }

    fun read(name: String): String? = try {
        File(dir, name).takeIf { it.exists() }?.readText(Charsets.UTF_8)
    } catch (_: Exception) {
        null
    }

    fun write(name: String, text: String) {
        try {
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(text, Charsets.UTF_8)
            tmp.renameTo(File(dir, name))
        } catch (_: Exception) {
        }
    }
}

/** قراءة ردّ Google Sheets (gviz) إلى صفوف نصية. */
object Gviz {

    fun rows(raw: String): List<List<String>> {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) throw IOException("bad gviz response")
        val table = JSONObject(raw.substring(start, end + 1)).optJSONObject("table")
            ?: return emptyList()
        val rows = table.optJSONArray("rows") ?: return emptyList()
        val result = ArrayList<List<String>>(rows.length())
        for (i in 0 until rows.length()) {
            val cells = rows.optJSONObject(i)?.optJSONArray("c") ?: continue
            result.add(cellsOf(cells))
        }
        return result
    }

    private fun cellsOf(cells: JSONArray): List<String> {
        val out = ArrayList<String>(cells.length())
        for (j in 0 until cells.length()) {
            val v = cells.optJSONObject(j)?.opt("v")
            out.add(
                when (v) {
                    null, JSONObject.NULL -> ""
                    is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
                    is Float -> if (v % 1f == 0f) v.toLong().toString() else v.toString()
                    else -> v.toString()
                }.trim()
            )
        }
        return out
    }
}

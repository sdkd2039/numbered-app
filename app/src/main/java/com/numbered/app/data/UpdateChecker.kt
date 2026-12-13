package com.sutstudio.numberedapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** معلومات آخر إصدار منشور (من ملف app-version.json في موقع معدودات). */
data class AppUpdate(
    val versionCode: Int,
    val versionName: String,
    val notes: List<String>,
    val url: String,
    val required: Boolean
)

/**
 * يتحقق من وجود إصدار أحدث ويعرض إشعار «تحديث جديد» مثل التطبيقات الكبيرة.
 * مثال على الملف:
 * { "versionCode": 201, "versionName": "2.0.1", "url": "https://...", "required": false,
 *   "notes": ["تحسينات في قسم الذكر", "إصلاح مشغّل التلاوات"] }
 */
class UpdateChecker(context: Context) {

    private val prefs = context.getSharedPreferences("numbered_updates", Context.MODE_PRIVATE)

    suspend fun check(currentVersionCode: Int): AppUpdate? = withContext(Dispatchers.IO) {
        try {
            val o = JSONObject(Http.get(Config.VERSION_URL + "?_t=" + System.currentTimeMillis()))
            val notesJson = o.optJSONArray("notes")
            val notes = buildList {
                if (notesJson != null) for (i in 0 until notesJson.length()) {
                    notesJson.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
            val update = AppUpdate(
                versionCode = o.optInt("versionCode", 0),
                versionName = o.optString("versionName"),
                notes = notes,
                url = o.optString("url").ifBlank { Config.SITE_URL },
                required = o.optBoolean("required", false)
            )
            when {
                update.versionCode <= currentVersionCode -> null
                !update.required && prefs.getInt(KEY_SKIPPED, 0) >= update.versionCode -> null
                else -> update
            }
        } catch (_: Exception) {
            null
        }
    }

    /** «لاحقًا»: لا نعيد السؤال عن نفس الإصدار. */
    fun skip(versionCode: Int) {
        prefs.edit().putInt(KEY_SKIPPED, versionCode).apply()
    }

    private companion object {
        const val KEY_SKIPPED = "skipped_version"
    }
}

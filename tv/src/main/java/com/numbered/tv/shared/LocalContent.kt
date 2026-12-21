@file:Suppress("PackageDirectoryMismatch")

package com.sutstudio.numberedapp

import android.content.Context
import com.sutstudio.numberedtv.channels.ChannelData

/*
 * طبقة البيانات المشتركة مع الجوال (app/.../data) تقرأ النسخة المضمّنة من الأذكار والمواعيد
 * عبر هذين الاسمين. هنا نوفّرهما للتلفزيون بنفس قارئ CSV الذي تستخدمه بطاقات الشاشة الرئيسية.
 */

data class DhikrItem(val category: String, val text: String, val count: Int, val id: String)

data class RemainingItem(
    val name: String,
    val hijriDate: String,
    val gregorianDate: String,
    val gregorianMillis: Long
)

private fun readAsset(context: Context, path: String): String =
    try {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (_: Exception) {
        ""
    }

object DhikrRepository {
    fun load(context: Context): List<DhikrItem> =
        ChannelData.parseDhikr(readAsset(context, ChannelData.DHIKR_CSV_PATH))
            .map { DhikrItem(it.category, it.text, it.repeat, it.id) }
}

object RemainingRepository {
    fun load(context: Context): List<RemainingItem> =
        ChannelData.parseUpcoming(readAsset(context, ChannelData.REMAINING_CSV_PATH))
            .map { RemainingItem(it.name, it.hijriDate, it.gregorianText, it.startMillis) }
}

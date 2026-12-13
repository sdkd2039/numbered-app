package com.sutstudio.numberedapp.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * عدّادات الأذكار، تُحفظ على الجهاز وتبدأ من الصفر كل يوم جديد (مثل الموقع).
 */
class DhikrCounter(context: Context) {

    private val prefs = context.getSharedPreferences("numbered_dhikr_counts", Context.MODE_PRIVATE)
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    init {
        resetIfNewDay()
    }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** يُستدعى عند فتح التطبيق وعند الرجوع إليه. */
    fun resetIfNewDay() {
        val day = today()
        if (prefs.getString(KEY_DAY, null) != day) {
            prefs.edit().clear().putString(KEY_DAY, day).apply()
        }
        _counts.value = prefs.all
            .filterKeys { it.startsWith(PREFIX) }
            .mapNotNull { (k, v) -> (v as? Int)?.let { k.removePrefix(PREFIX) to it } }
            .toMap()
    }

    fun count(id: String): Int = _counts.value[id] ?: 0

    /** يزيد العداد بواحد ولا يتجاوز العدد المطلوب. يرجّع العدد الجديد. */
    fun increment(id: String, target: Int): Int {
        resetIfNewDay()
        val current = count(id)
        if (current >= target) return current
        val next = current + 1
        prefs.edit().putInt(PREFIX + id, next).apply()
        _counts.value = _counts.value + (id to next)
        return next
    }

    fun reset(id: String) {
        prefs.edit().remove(PREFIX + id).apply()
        _counts.value = _counts.value - id
    }

    private companion object {
        const val KEY_DAY = "day"
        const val PREFIX = "c_"
    }
}

package com.sutstudio.numberedtv

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** إعدادات التلفزيون، محفوظة على الجهاز. تُهيّأ مرة في NumberedTvApplication. */
object TvSettings {

    private var prefs: SharedPreferences? = null

    /** عرض مقدمة الشعار عند فتح التطبيق (مفعّلة افتراضيًا). */
    var intro by mutableStateOf(true)
        private set

    /** تشغيل التلاوة التالية تلقائيًا (متوقف افتراضيًا). */
    var autoNext by mutableStateOf(false)
        private set

    /** الانتقال للذكر التالي بعد اكتمال العدد. */
    var dhikrAutoAdvance by mutableStateOf(true)
        private set

    /** استمرار الإذاعة بعد زر Home. */
    var radioInBackground by mutableStateOf(true)
        private set

    /** حجم نص الأذكار: 0 عادي، 1 كبير، 2 كبير جدًا. */
    var dhikrTextSize by mutableStateOf(0)
        private set

    val dhikrTextScale: Float get() = 1f + 0.2f * dhikrTextSize

    fun init(context: Context) {
        val p = context.getSharedPreferences("tv_settings", Context.MODE_PRIVATE)
        prefs = p
        intro = p.getInt("intro", 1) == 1
        autoNext = p.getInt("auto_next", 0) == 1
        dhikrAutoAdvance = p.getInt("dhikr_auto_advance", 1) == 1
        radioInBackground = p.getInt("radio_background", 1) == 1
        dhikrTextSize = p.getInt("dhikr_text_size", 0).coerceIn(0, 2)
    }

    fun toggleIntro() {
        intro = !intro
        save("intro", if (intro) 1 else 0)
    }

    fun toggleAutoNext() {
        autoNext = !autoNext
        save("auto_next", if (autoNext) 1 else 0)
    }

    fun toggleDhikrAutoAdvance() {
        dhikrAutoAdvance = !dhikrAutoAdvance
        save("dhikr_auto_advance", if (dhikrAutoAdvance) 1 else 0)
    }

    fun toggleRadioInBackground() {
        radioInBackground = !radioInBackground
        save("radio_background", if (radioInBackground) 1 else 0)
    }

    fun cycleDhikrTextSize() {
        dhikrTextSize = (dhikrTextSize + 1) % 3
        save("dhikr_text_size", dhikrTextSize)
    }

    private fun save(key: String, value: Int) {
        prefs?.edit()?.putInt(key, value)?.apply()
    }
}

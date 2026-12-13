package com.sutstudio.numberedapp.data

/** تلاوة واحدة من شيت «التلاوات». */
data class Telawa(
    val title: String,
    val reader: String,
    val url: String
) {
    val id: String get() = "telawa:$url"
}

/** ذكر واحد من شيت «الأذكار» (أو من نسخة الأذكار المضمّنة في التطبيق). */
data class Dhikr(
    val category: String,
    val text: String,
    val target: Int,
    val id: String
)

/** منشور من «نبض العدة». */
data class PulsePost(
    val number: Int,
    val title: String,
    val text: String,
    val image: String?
)

/** موعد في قسم «المتبقي». */
data class Occasion(
    val name: String,
    val hijriDate: String,
    val gregorianDate: String,
    val millis: Long
)

/** إذاعة مباشرة. */
data class RadioStation(
    val name: String,
    val logo: String,
    val url: String
)

/**
 * قناة يوتيوب مباشرة.
 * pageUrl: صفحة «مباشر» للقناة (يُقرأ منها رقم البث الحالي تلقائيًا)، وتكون فارغة إذا كان الرابط لفيديو ثابت.
 */
data class LiveChannel(
    val name: String,
    val channelId: String,
    val videoId: String,
    val image: String? = null,
    val pageUrl: String? = null
)

/** محتوى قسم البث المباشر كما في ورقة «بث مباشر». */
data class LiveLineup(
    val radios: List<RadioStation>,
    val channels: List<LiveChannel>
)

/** حالة تحميل أي قسم: البيانات الحالية (ولو من الذاكرة)، وهل يجري التحديث، ورسالة خطأ إن وجدت. */
data class Section<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val fromCache: Boolean = false
)

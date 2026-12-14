package com.sutstudio.numberedapp.data

import java.net.URLEncoder

/** كل الروابط والإعدادات الثابتة في مكان واحد (نفس مصادر موقع معدودات). */
object Config {

    const val SITE_URL = "https://numbered.casacam.net/"

    /** ملف رقم الإصدار الأحدث، يُرفع في مستودع Numbered. */
    const val VERSION_URL = "https://numbered.casacam.net/app-version.json"

    private const val SPREADSHEET_ID = "1BN23aKIJllQ_qKqilgbeugD2qOlf8exUPa4oftKVZrQ"

    const val PULSE_URL =
        "https://script.google.com/macros/s/AKfycbwB3ugQ0exxhlLn2O9Sh8iedqX99bzh4s4vzW7TnuP4MtI9qkftr7uKj7VkJ8WnuSw/exec"

    const val SHEET_TELAWAT = "التلاوات"
    const val SHEET_DHIKR = "الأذكار"

    /** مواعيد «المتبقي»: A الاسم، B التاريخ الهجري، C التاريخ الميلادي (تُعدّل يدويًا من الشيت). */
    const val SHEET_REMAINING = "المتبقي"

    /** اختياري: شيت «البث» لتثبيت رابط بث معيّن يدويًا (العمود A اسم القناة، العمود B رابط أو رقم الفيديو). */
    const val SHEET_LIVE = "بث مباشر"

    fun sheetUrl(sheet: String): String =
        "https://docs.google.com/spreadsheets/d/$SPREADSHEET_ID/gviz/tq?tqx=out:json&sheet=" +
            URLEncoder.encode(sheet, "UTF-8")

    fun pulsePostUrl(number: Int): String = "${SITE_URL}#post-$number"

    val radios = listOf(
        RadioStation(
            name = "إذاعة القرآن الكريم",
            logo = "https://file.garden/aoLQp-Z9knG33grX/%D8%B4%D8%B9%D8%A7%D8%B1%D8%A7%D8%AA%20%D8%A7%D9%84%D8%B5%D9%88%D8%B1/fullhd_ef572438fffe8669b91c090d495bee55e7a4808c.png",
            url = "https://live.kwikmotion.com/sbrksaquranradiolive/srpksaquranradio/playlist.m3u8"
        ),
        RadioStation(
            name = "إذاعة نداء الإسلام",
            logo = "https://file.garden/aoLQp-Z9knG33grX/%D8%B4%D8%B9%D8%A7%D8%B1%D8%A7%D8%AA%20%D8%A7%D9%84%D8%B5%D9%88%D8%B1/fullhd_7c2508c1f1532dcd20f6e4145c7b6707fef9ad84.png",
            url = "https://live.kwikmotion.com/sbrksanedaradiolive/ksanedaradio/chunks.m3u8"
        )
    )

    /** احتياط فقط: المحتوى الفعلي يأتي من ورقة «بث مباشر» في جوجل شيت. */
    val channels = listOf(
        LiveChannel(
            "قناة القرآن الكريم", "UCos52azQNBgW63_9uDJoPDA", "IsJTAdC3-Jw",
            pageUrl = "https://www.youtube.com/channel/UCos52azQNBgW63_9uDJoPDA/live"
        ),
        LiveChannel(
            "قناة السنة النبوية", "UCROKYPep-UuODNwyipe6JMw", "N49rpEA5DiQ",
            pageUrl = "https://www.youtube.com/channel/UCROKYPep-UuODNwyipe6JMw/live"
        )
    )

    val defaultLineup = LiveLineup(radios, channels)

    val dhikrCategories = listOf("الصباح", "المساء", "منوعة")
}

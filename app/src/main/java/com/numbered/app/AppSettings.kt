package com.sutstudio.numberedapp

import android.content.Context

/** إعدادات التطبيق البسيطة (تُحفظ على الجهاز). */
object AppSettings {
    private const val PREFS = "app_settings"
    private fun p(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** عرض المقدمة المتحركة عند فتح التطبيق. */
    fun showIntro(context: Context) = p(context).getBoolean("show_intro", true)
    fun setShowIntro(context: Context, value: Boolean) = p(context).edit().putBoolean("show_intro", value).apply()

    /** اهتزاز المسبحة الإلكترونية. */
    fun tasbeehVibration(context: Context) = p(context).getBoolean("tasbeeh_vibration", true)
    fun setTasbeehVibration(context: Context, value: Boolean) = p(context).edit().putBoolean("tasbeeh_vibration", value).apply()

    const val CONTACT_EMAIL = "contact@numbered.com"
    const val X_HANDLE = "Num1bered"
}

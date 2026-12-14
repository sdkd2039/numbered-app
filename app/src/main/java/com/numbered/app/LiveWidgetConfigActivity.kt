package com.sutstudio.numberedapp

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle

/**
 * عند إضافة مربع «البث المباشر»: قائمة لاختيار الإذاعة أو القناة.
 * (ويمكن تغييرها لاحقًا بالضغط المطوّل على الويدجت ثم «إعادة الضبط» في أندرويد 12+.)
 */
class LiveWidgetConfigActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        val stations = LiveWidgets.stations(this)
        val labels = stations.map { (if (it.radio) "📻  " else "📺  ") + it.name }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("اختر الإذاعة أو القناة")
            .setItems(labels) { _, which ->
                LiveWidgets.choose(this, id, stations[which].key)
                LiveWidgets.update(this, true, id)
                // نجلب صورة البث والشعار مباشرة
                sendBroadcast(Intent(this, LiveWidget::class.java).setAction(LiveWidgets.ACTION_SYNC))
                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                finish()
            }
            .setOnCancelListener { finish() }
            .show()
    }
}

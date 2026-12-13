package com.sutstudio.numberedapp

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.onesignal.OneSignal
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedapp.ui.MainViewModel
import com.sutstudio.numberedapp.ui.NumberedApp
import com.sutstudio.numberedapp.ui.NumberedTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * الشاشة الرئيسية للتطبيق الأصلي (بدون صفحة ويب).
 * كل الأقسام مبنية بـ Jetpack Compose في الحزمة ui.
 */
class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    /** تحميل ينتظر إذن التخزين (أندرويد 9 وأقدم فقط). */
    private var pendingDownload: Telawa? = null

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val t = pendingDownload
            pendingDownload = null
            if (granted && t != null) enqueueDownload(t)
            else if (t != null) Toast.makeText(this, "يلزم إذن التخزين لحفظ التلاوة", Toast.LENGTH_SHORT).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)

        setContent {
            NumberedTheme {
                NumberedApp(vm = vm, onDownload = ::download)
            }
        }

        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    private fun download(t: Telawa) {
        val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingDownload = t
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            enqueueDownload(t)
        }
    }

    /** تحميل التلاوة إلى مجلد التنزيلات/معدودات مع إشعار تقدم من النظام. */
    private fun enqueueDownload(t: Telawa) {
        try {
            val ext = Uri.parse(t.url).lastPathSegment
                ?.substringAfterLast('.', "")
                ?.takeIf { it.length in 2..4 }
                ?: "mp4"
            val safeName = listOf(t.title, t.reader)
                .filter { it.isNotBlank() }
                .joinToString(" - ")
                .replace(Regex("[\\\\/:*?\"<>|]"), " ")
                .trim()
                .ifBlank { "تلاوة" }
            val fileName = "$safeName.$ext"
            val request = DownloadManager.Request(Uri.parse(t.url))
                .setTitle(fileName)
                .setDescription("معدودات — تحميل تلاوة")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "معدودات/$fileName")
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, "بدأ تحميل: ${t.title}", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر بدء التحميل", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * أندرويد 13+ يطلب إذن الإشعارات. OneSignal يعرض نافذة النظام،
     * ومن رفض لا نوجهه للإعدادات، ويقدر يفعّلها لاحقًا متى ما أراد.
     */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        try {
            if (OneSignal.Notifications.permission) return
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    OneSignal.Notifications.requestPermission(false)
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }
}

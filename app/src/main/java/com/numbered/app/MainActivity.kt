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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import com.onesignal.OneSignal
import com.sutstudio.numberedapp.data.Telawa
import com.sutstudio.numberedapp.ui.FullscreenController
import com.sutstudio.numberedapp.ui.LocalFullscreen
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
    private val fullscreen by lazy { FullscreenController(this) }

    /** تحميل ينتظر إذن التخزين (أندرويد 9 وأقدم فقط). */
    private var pendingDownload: (() -> Unit)? = null

    private val storagePermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingDownload
            pendingDownload = null
            if (granted) action?.invoke()
            else if (action != null) Toast.makeText(this, "يلزم إذن التخزين لحفظ الملف", Toast.LENGTH_SHORT).show()
        }

    companion object {
        /** يُرسل من الويدجت لفتح قسم معيّن: remaining / dhikr / live. */
        const val EXTRA_OPEN_TAB = "open_tab"

        /** تشغيل إذاعة مباشرة من الويدجت. */
        const val EXTRA_RADIO_URL = "radio_url"
        const val EXTRA_RADIO_NAME = "radio_name"
        const val EXTRA_RADIO_LOGO = "radio_logo"
    }

    /** فتح القسم المطلوب من الويدجت. يعيد true إذا كان الفتح من ويدجت. */
    private fun openTabFrom(intent: android.content.Intent?): Boolean {
        val tab = when (intent?.getStringExtra(EXTRA_OPEN_TAB)) {
            "remaining" -> com.sutstudio.numberedapp.ui.Tab.Remaining
            "dhikr" -> com.sutstudio.numberedapp.ui.Tab.Dhikr
            "live" -> com.sutstudio.numberedapp.ui.Tab.Live
            else -> return false
        }
        vm.setTab(tab)
        intent?.getStringExtra(EXTRA_RADIO_URL)?.let { url ->
            val name = intent.getStringExtra(EXTRA_RADIO_NAME).orEmpty()
            val logo = intent.getStringExtra(EXTRA_RADIO_LOGO)?.takeIf { it.isNotBlank() }
            vm.player.playLive(
                com.sutstudio.numberedapp.player.PlayItem("radio:$url", name, "بث مباشر", url, isLive = true, artworkUrl = logo)
            )
            intent.removeExtra(EXTRA_RADIO_URL)
        }
        intent?.removeExtra(EXTRA_OPEN_TAB)
        return true
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openTabFrom(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        // من الويدجت: نفتح القسم مباشرة بدون المقدمة
        val fromWidget = savedInstanceState == null && openTabFrom(intent)

        setContent {
            NumberedTheme {
                CompositionLocalProvider(LocalFullscreen provides fullscreen) {
                    NumberedApp(
                        vm = vm,
                        fullscreen = fullscreen,
                        onDownload = ::download,
                        onDownloadImage = ::downloadImage,
                        showIntroAtStart = !fromWidget
                    )
                }
            }
        }

        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
        // تحديث الويدجت عند فتح التطبيق (يضمن رسمها بالتصميم الحالي بعد أي تحديث)
        try {
            RemainingWidgets.refreshAll(this)
            DhikrWidgets.refreshAll(this)
            LiveWidgets.refreshAll(this)
        } catch (_: Exception) {
        }
    }

    private fun withStoragePermission(action: () -> Unit) {
        val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingDownload = action
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action()
        }
    }

    private fun download(t: Telawa) = withStoragePermission { enqueueDownload(t) }

    /** حفظ صورة منشور في مجلد الصور/معدودات. */
    private fun downloadImage(url: String) = withStoragePermission {
        try {
            val last = Uri.parse(url).lastPathSegment.orEmpty()
            val ext = last.substringAfterLast('.', "").lowercase().takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif") } ?: "jpg"
            val fileName = "معدودات-${System.currentTimeMillis()}.$ext"
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(fileName)
                .setDescription("معدودات — حفظ صورة")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "معدودات/$fileName")
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(this, "جاري حفظ الصورة", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(this, "تعذر حفظ الصورة", Toast.LENGTH_SHORT).show()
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

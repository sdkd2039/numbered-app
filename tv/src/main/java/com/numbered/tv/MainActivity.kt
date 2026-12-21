package com.sutstudio.numberedtv

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.sutstudio.numberedtv.channels.HomeChannels
import com.sutstudio.numberedtv.player.MediaKind
import com.sutstudio.numberedtv.player.TvPlayer
import com.sutstudio.numberedtv.ui.Overlay
import com.sutstudio.numberedtv.ui.TvApp
import com.sutstudio.numberedtv.ui.TvTheme
import com.sutstudio.numberedtv.ui.TvViewModel

/**
 * تطبيق معدودات للتلفزيون: واجهة أصلية بالكامل (بدون صفحة ويب) بنفس أقسام ومحتوى تطبيق الجوال،
 * والتحكم كله بالريموت.
 */
class MainActivity : ComponentActivity() {

    private val vm: TvViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        if (savedInstanceState == null) handleHomeCard(intent)
        setContent {
            TvTheme {
                TvApp(
                    vm = vm,
                    onExit = {
                        // الخروج الصريح بزر الرجوع يوقف الصوت؛ زر Home يبقي الإذاعة تعمل
                        vm.player.stop()
                        finish()
                    },
                    onYouTube = { channels, index ->
                        startActivity(YouTubeActivity.intent(this, channels, index))
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleHomeCard(intent)
    }

    /** بطاقات قناتي «الذكر» و«المتبقي» في الشاشة الرئيسية لـ Android TV. */
    private fun handleHomeCard(intent: Intent?) {
        val type = intent?.getStringExtra(HomeChannels.EXTRA_CONTENT_TYPE) ?: return
        val id = intent.getStringExtra(HomeChannels.EXTRA_CONTENT_ID) ?: return
        vm.openDeepLink(type, id)
    }

    /** الزر الذي تخطى المقدمة؛ نتجاهل بقية ضغطته حتى لا تفتح شيئًا في القائمة. */
    private var introKey = 0

    /** أثناء حركة الشعار: موافق (أو رجوع أو أي سهم) يوقفها فورًا من لحظة الضغط. */
    private fun skipIntro(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (introKey != 0 && event.keyCode == introKey && !(down && event.repeatCount == 0)) {
            if (!down) introKey = 0
            return true
        }
        if (!vm.showIntro) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> Unit
            else -> return false
        }
        if (down) {
            introKey = event.keyCode
            vm.introDone()
        }
        return true
    }

    /** أزرار الوسائط في الريموت تعمل من أي شاشة داخل التطبيق. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (skipIntro(event)) return true
        val player = vm.player
        val action: (() -> Unit)? = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> player::toggle
            KeyEvent.KEYCODE_MEDIA_PLAY -> {
                { player.play() }
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> player::pause
            KeyEvent.KEYCODE_MEDIA_NEXT -> player::next
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> player::previous
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD -> {
                { player.seekBy(TvPlayer.SEEK_STEP_MS) }
            }
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD -> {
                { player.seekBy(-TvPlayer.SEEK_STEP_MS) }
            }
            KeyEvent.KEYCODE_MEDIA_STOP -> {
                {
                    player.stop()
                    if (vm.overlay == Overlay.Player) vm.closeOverlay()
                }
            }
            else -> null
        }
        if (action == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) action()
        return true
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    /** المرئي يتوقف عند مغادرة التطبيق، والإذاعة تكمل في الخلفية (حسب الإعدادات). */
    override fun onStop() {
        super.onStop()
        if (isChangingConfigurations) return
        val radio = vm.player.state.value.kind == MediaKind.Radio
        if (!radio || !TvSettings.radioInBackground) vm.player.pause()
    }
}

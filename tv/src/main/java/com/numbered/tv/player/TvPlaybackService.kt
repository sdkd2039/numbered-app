package com.sutstudio.numberedtv.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sutstudio.numberedtv.MainActivity
import com.sutstudio.numberedtv.TvSettings

/** يحمل المشغّل خارج الشاشة: الإذاعة تكمل بعد زر Home، وأزرار الوسائط في الريموت تتحكم بها. */
class TvPlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(TvPlayer.SEEK_STEP_MS)
            .setSeekForwardIncrementMs(TvPlayer.SEEK_STEP_MS)
            .build()

        // «تشغيل التلاوة التالية تلقائيًا» من الإعدادات؛ التكرار المختار من المشغّل له الأولوية
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                val pause = !TvSettings.autoNext && player.repeatMode == Player.REPEAT_MODE_OFF
                if (player.pauseAtEndOfMediaItems != pause) player.pauseAtEndOfMediaItems = pause
            }
        })

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, player).setSessionActivity(openApp).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}

package com.sutstudio.numberedtv

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.sutstudio.numberedtv.channels.HomeChannels

/**
 * نقطة بدء قنوات الشاشة الرئيسية دون تعديل MainActivity:
 * عند أول إنشاء لـ MainActivity (وليس عند استعادتها بعد تدوير) نجهّز القناتين ونجدول التحديث.
 */
class NumberedTvApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        TvSettings.init(this)
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (activity is MainActivity && savedInstanceState == null) {
                    HomeChannels.onAppStarted(activity)
                }
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** محمّل الصور للتطبيق كله، مع دعم GIF للمقدمة وبعض منشورات نبض العدة. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .crossfade(true)
            .build()
}

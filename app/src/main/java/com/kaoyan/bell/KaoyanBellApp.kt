package com.kaoyan.bell

import android.app.Application
import com.kaoyan.bell.core.audio.HeadphoneMonitor
import com.kaoyan.bell.util.NotificationChannels
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class KaoyanBellApp : Application() {

    @Inject
    lateinit var headphoneMonitor: HeadphoneMonitor

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
        // Start observing headphone state for the whole process lifetime.
        headphoneMonitor.start()
    }
}

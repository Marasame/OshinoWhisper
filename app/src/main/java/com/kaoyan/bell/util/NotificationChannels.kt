package com.kaoyan.bell.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.kaoyan.bell.R

object NotificationChannels {
    const val CHANNEL_ALARM = "alarm_ringing"
    const val CHANNEL_SERVICE = "guard_service"

    fun create(context: Context) {
        val alarm = NotificationChannel(
            CHANNEL_ALARM,
            context.getString(R.string.notification_channel_alarm),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "铃声响起时的提醒（支持全屏、锁屏显示）"
            enableVibration(true)
        }

        val service = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.notification_channel_service),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "常驻后台服务通知，保证闹钟准时响铃"
            setShowBadge(false)
        }

        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(alarm, service))
    }
}

package com.daybudget.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat

class TimerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(TimerForegroundService.EXTRA_TASK_TITLE) ?: "جلسة تركيز"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channelId = "daybudget_alarm_done"
        val channel = NotificationChannel(
            channelId,
            "تنبيه انتهاء المهمة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            enableVibration(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), null)
        }
        nm.createNotificationChannel(channel)

        val doneNotif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("انتهى وقت المهمة!")
            .setContentText(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        nm.notify(1002, doneNotif)

        val stopIntent = Intent(context, TimerForegroundService::class.java).apply {
            action = TimerForegroundService.ACTION_COMPLETE
        }
        runCatching { context.startService(stopIntent) }
    }
}

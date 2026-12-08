package com.daybudget.app.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.daybudget.app.MainActivity
import java.util.Locale

class TimerForegroundService : Service() {

    companion object {
        // قناة جديدة بأولوية متوسطة صامتة لضمان ظهور العد التنازلي في شريط التنبيهات فوق كل التطبيقات
        const val CHANNEL_TIMER = "daybudget_live_timer_v2"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "ACTION_START"
        const val ACTION_TOGGLE_PAUSE = "ACTION_TOGGLE_PAUSE"
        const val ACTION_COMPLETE = "ACTION_COMPLETE"
        const val ACTION_ADD_15M = "ACTION_ADD_15M"

        const val EXTRA_TASK_ID = "EXTRA_TASK_ID"
        const val EXTRA_DATE_KEY = "EXTRA_DATE_KEY"
        const val EXTRA_TASK_TITLE = "EXTRA_TASK_TITLE"
        const val EXTRA_DURATION_MILLIS = "EXTRA_DURATION_MILLIS"
    }

    private lateinit var notificationManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getStringExtra(EXTRA_TASK_ID) ?: return START_NOT_STICKY
                val dateKey = intent.getStringExtra(EXTRA_DATE_KEY) ?: ""
                val title = intent.getStringExtra(EXTRA_TASK_TITLE) ?: "جلسة تركيز"
                val duration = intent.getLongExtra(EXTRA_DURATION_MILLIS, 15 * 60_000L)
                startNewTimer(id, dateKey, title, duration)
            }
            ACTION_TOGGLE_PAUSE -> togglePause()
            ACTION_COMPLETE -> completeCurrentTask()
            ACTION_ADD_15M -> addExtraTime(15 * 60_000L)
        }
        return START_STICKY
    }

    private fun startNewTimer(taskId: String, dateKey: String, title: String, durationMillis: Long) {
        val now = System.currentTimeMillis()
        val endEpoch = now + durationMillis

        // لا نجبر المستخدم على وضع ملء الشاشة ليتمكن من الخروج ومراقبة العد من الإشعار مباشرة
        TimerController.updateState {
            it.copy(
                taskId = taskId,
                dateKey = dateKey,
                taskTitle = title,
                totalPlannedMillis = durationMillis,
                remainingMillis = durationMillis,
                elapsedMillis = 0L,
                endTimeEpochMillis = endEpoch,
                isRunning = true,
                isPaused = false,
                isFullScreen = false
            )
        }

        scheduleExactAlarm(endEpoch, title)
        val notification = buildNotification(title, endEpoch, isPaused = false, remainingMillis = durationMillis)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun togglePause() {
        val current = TimerController.state.value
        if (!current.isRunning && !current.isPaused) return

        val now = System.currentTimeMillis()
        if (current.isRunning) {
            val remaining = (current.endTimeEpochMillis - now).coerceAtLeast(0L)
            val elapsedInRun = (current.remainingMillis - remaining).coerceAtLeast(0L)
            cancelExactAlarm()

            TimerController.updateState {
                it.copy(
                    remainingMillis = remaining,
                    elapsedMillis = it.elapsedMillis + elapsedInRun,
                    isRunning = false,
                    isPaused = true
                )
            }
            notificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(current.taskTitle, 0L, isPaused = true, remainingMillis = remaining)
            )
        } else {
            val newEnd = now + current.remainingMillis
            scheduleExactAlarm(newEnd, current.taskTitle)

            TimerController.updateState {
                it.copy(
                    endTimeEpochMillis = newEnd,
                    isRunning = true,
                    isPaused = false
                )
            }
            notificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(current.taskTitle, newEnd, isPaused = false, remainingMillis = current.remainingMillis)
            )
        }
    }

    private fun addExtraTime(extraMillis: Long) {
        val current = TimerController.state.value
        if (!current.isRunning && !current.isPaused) return

        if (current.isRunning) {
            val newEnd = current.endTimeEpochMillis + extraMillis
            val newRemaining = (newEnd - System.currentTimeMillis()).coerceAtLeast(0L)
            scheduleExactAlarm(newEnd, current.taskTitle)
            TimerController.updateState {
                it.copy(
                    totalPlannedMillis = it.totalPlannedMillis + extraMillis,
                    remainingMillis = newRemaining,
                    endTimeEpochMillis = newEnd
                )
            }
            notificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(current.taskTitle, newEnd, isPaused = false, remainingMillis = newRemaining)
            )
        } else {
            val newRemaining = current.remainingMillis + extraMillis
            TimerController.updateState {
                it.copy(
                    totalPlannedMillis = it.totalPlannedMillis + extraMillis,
                    remainingMillis = newRemaining
                )
            }
            notificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(current.taskTitle, 0L, isPaused = true, remainingMillis = newRemaining)
            )
        }
    }

    private fun completeCurrentTask() {
        val current = TimerController.state.value
        cancelExactAlarm()

        val finalElapsed = if (current.isRunning) {
            val remaining = (current.endTimeEpochMillis - System.currentTimeMillis()).coerceAtLeast(0L)
            current.elapsedMillis + (current.remainingMillis - remaining).coerceAtLeast(0L)
        } else {
            current.elapsedMillis
        }

        if (current.taskId.isNotEmpty()) {
            TimerController.emitCompletion(current.taskId, current.dateKey, finalElapsed)
        }
        TimerController.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(
        title: String,
        endEpochMillis: Long,
        isPaused: Boolean,
        remainingMillis: Long
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val pauseIntent = PendingIntent.getService(
            this, 1,
            Intent(this, TimerForegroundService::class.java).apply { action = ACTION_TOGGLE_PAUSE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val completeIntent = PendingIntent.getService(
            this, 2,
            Intent(this, TimerForegroundService::class.java).apply { action = ACTION_COMPLETE },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent)
            .addAction(0, if (isPaused) "استئناف" else "إيقاف مؤقت", pauseIntent)
            .addAction(0, "أنجزتها ✓", completeIntent)

        if (!isPaused) {
            builder
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(endEpochMillis)
                .setContentText("العد التنازلي جارٍ الآن")
        } else {
            builder
                .setUsesChronometer(false)
                .setContentText("متوقف مؤقتاً — المتبقي: ${formatMillis(remainingMillis)}")
        }

        return builder.build()
    }

    private fun scheduleExactAlarm(triggerAtMillis: Long, title: String) {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, TimerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TASK_TITLE, title)
        }
        val pi = PendingIntent.getBroadcast(
            this, 2001, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }
    }

    private fun cancelExactAlarm() {
        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(this, TimerAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            this, 2001, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        alarmManager.cancel(pi)
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_TIMER,
            "العد التنازلي في شريط التنبيهات",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun formatMillis(ms: Long): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

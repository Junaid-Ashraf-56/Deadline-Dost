package com.deadlinedost.app.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.deadlinedost.app.MainActivity
import com.deadlinedost.app.domain.Task

object Notifier {
    private const val ALARM_CHANNEL_ID = "deadline_alarm"
    private const val QUIET_CHANNEL_ID = "deadline_updates"
    private const val EXACT_ALARM_WARNING_ID = 9001

    fun showTaskReminder(context: Context, task: Task, offsetIndex: Int?) {
        val notificationId = if (offsetIndex == null) {
            (task.id * 10 + 9).toInt()
        } else {
            (task.id * 10 + offsetIndex).toInt()
        }
        val timing = when (offsetIndex) {
            0 -> "Due in 24 hours"
            1 -> "Due in 3 hours"
            2 -> "Due in 2 hours"
            3 -> "Due in 1 hour"
            else -> if (task.dueAt > System.currentTimeMillis()) "Due soon" else "Due now"
        }
        val title = if (task.confirmed) timing else "$timing · Unconfirmed"
        notify(
            context,
            ALARM_CHANNEL_ID,
            notificationId,
            NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(task.title)
                .setContentIntent(appPendingIntent(context))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .build()
                .apply {
                    if (offsetIndex == 3) flags = flags or Notification.FLAG_INSISTENT
                }
        )
    }

    fun showQuietTaskChange(context: Context, action: String, task: Task) {
        notify(
            context,
            QUIET_CHANNEL_ID,
            (task.id * 10 + 8).toInt(),
            NotificationCompat.Builder(context, QUIET_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Deadline ${action.lowercase()}")
                .setContentText(task.title)
                .setContentIntent(appPendingIntent(context))
                .setAutoCancel(true)
                .build()
        )
    }

    fun cancelTaskReminders(context: Context, taskId: Long) {
        val manager = context.getSystemService(NotificationManager::class.java)
        (AlarmScheduler.OFFSETS_MILLIS.indices + 9).forEach { reminderIndex ->
            manager.cancel((taskId * 10 + reminderIndex).toInt())
        }
    }

    fun showExactAlarmWarning(context: Context) {
        notify(
            context,
            QUIET_CHANNEL_ID,
            EXACT_ALARM_WARNING_ID,
            NotificationCompat.Builder(context, QUIET_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Exact alarms are unavailable")
                .setContentText("Reminders may be delayed. Allow exact alarms in app settings.")
                .setContentIntent(appPendingIntent(context))
                .setAutoCancel(true)
                .build()
        )
    }

    fun showTestAlarm(context: Context) {
        notify(
            context,
            ALARM_CHANNEL_ID,
            Int.MAX_VALUE,
            NotificationCompat.Builder(context, ALARM_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Test alarm")
                .setContentText("Deadline Dost alarm is working.")
                .setContentIntent(appPendingIntent(context))
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .build()
        )
    }

    private fun notify(
        context: Context,
        channelId: String,
        notificationId: Int,
        notification: Notification
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        createChannels(context)
        context.getSystemService(NotificationManager::class.java)
            .notify(notificationId, notification)
    }

    private fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            "Deadline alarms",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Reminders for upcoming assignment, quiz, and exam deadlines"
            enableVibration(true)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), audioAttributes)
        }
        val quietChannel = NotificationChannel(
            QUIET_CHANNEL_ID,
            "Task updates",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quiet updates when tasks are created, changed, or cancelled"
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(alarmChannel)
        manager.createNotificationChannel(quietChannel)
    }

    private fun appPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

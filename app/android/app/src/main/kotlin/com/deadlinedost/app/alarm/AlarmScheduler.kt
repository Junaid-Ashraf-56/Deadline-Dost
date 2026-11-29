package com.deadlinedost.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.deadlinedost.app.domain.Task

object AlarmScheduler {
    val OFFSETS_MILLIS = listOf(
        24L * 60 * 60 * 1000,
        3L * 60 * 60 * 1000,
        2L * 60 * 60 * 1000,
        1L * 60 * 60 * 1000
    )

    fun reschedule(
        context: Context,
        task: Task,
        clearExistingReminderNotifications: Boolean = true
    ) {
        cancel(context, task.id)
        if (clearExistingReminderNotifications) {
            Notifier.cancelTaskReminders(context, task.id)
        }
        if (task.status != "ACTIVE") return

        val now = System.currentTimeMillis()
        var scheduled = false
        OFFSETS_MILLIS.forEachIndexed { index, offset ->
            val triggerAt = task.dueAt - offset
            if (triggerAt > now) {
                setAlarm(context, task.id, task.dueAt, index, triggerAt)
                scheduled = true
            }
        }

        if (!scheduled) {
            Notifier.showTaskReminder(context, task, null)
        }
    }

    fun cancel(context: Context, taskId: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        OFFSETS_MILLIS.indices.forEach { index ->
            val pendingIntent = taskPendingIntent(context, taskId, 0L, index)
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun scheduleTestAlarm(context: Context, seconds: Int) {
        require(seconds > 0) { "seconds must be greater than zero" }
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_TEST)
            .setData(Uri.parse("deadline-dost://alarm/test"))
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            Int.MAX_VALUE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val triggerAt = System.currentTimeMillis() + seconds * 1000L
        setAlarm(context, pendingIntent, triggerAt)
    }

    private fun setAlarm(
        context: Context,
        taskId: Long,
        dueAt: Long,
        offsetIndex: Int,
        triggerAt: Long
    ) {
        setAlarm(context, taskPendingIntent(context, taskId, dueAt, offsetIndex), triggerAt)
    }

    private fun setAlarm(context: Context, pendingIntent: PendingIntent, triggerAt: Long) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !alarmManager.canScheduleExactAlarms()
        ) {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
            Notifier.showExactAlarmWarning(context)
        } else {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                pendingIntent
            )
        }
    }

    private fun taskPendingIntent(
        context: Context,
        taskId: Long,
        dueAt: Long,
        offsetIndex: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmReceiver.ACTION_REMINDER)
            .setData(Uri.parse("deadline-dost://alarm/$taskId/$offsetIndex"))
            .putExtra(AlarmReceiver.EXTRA_TASK_ID, taskId)
            .putExtra(AlarmReceiver.EXTRA_DUE_AT, dueAt)
            .putExtra(AlarmReceiver.EXTRA_OFFSET_INDEX, offsetIndex)
        return PendingIntent.getBroadcast(
            context,
            (taskId * 10 + offsetIndex).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

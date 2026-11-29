package com.deadlinedost.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.deadlinedost.app.data.Repository

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_TEST) {
            Notifier.showTestAlarm(context)
            return
        }
        if (intent.action != ACTION_REMINDER) return

        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        val expectedDueAt = intent.getLongExtra(EXTRA_DUE_AT, -1L)
        val offsetIndex = intent.getIntExtra(EXTRA_OFFSET_INDEX, -1)
        if (taskId < 0 || expectedDueAt < 0) return

        val task = Repository(context).getTask(taskId) ?: return
        if (task.status != "ACTIVE" || task.dueAt != expectedDueAt) return
        Notifier.showTaskReminder(context, task, offsetIndex)
    }

    companion object {
        const val ACTION_REMINDER = "com.deadlinedost.app.action.REMINDER"
        const val ACTION_TEST = "com.deadlinedost.app.action.TEST_ALARM"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_DUE_AT = "due_at"
        const val EXTRA_OFFSET_INDEX = "offset_index"
    }
}

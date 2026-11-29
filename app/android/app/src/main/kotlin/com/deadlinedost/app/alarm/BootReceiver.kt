package com.deadlinedost.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.deadlinedost.app.data.Repository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            intent.action != Intent.ACTION_TIME_CHANGED &&
            intent.action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }
        Repository(context).listActiveTasks().forEach { task ->
            AlarmScheduler.reschedule(
                context,
                task,
                clearExistingReminderNotifications = false
            )
        }
    }
}

package com.deadlinedost.app.bridge

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.deadlinedost.app.data.Repository
import com.deadlinedost.app.data.Settings as AppSettings
import com.deadlinedost.app.alarm.AlarmScheduler
import com.deadlinedost.app.work.InboxWorker
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel

object Channels {
    private var eventSink: EventChannel.EventSink? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun configure(activity: Activity, messenger: BinaryMessenger) {
        val repository = Repository(activity.applicationContext)
        val settings = AppSettings(activity.applicationContext)
        
        val methodChannel = MethodChannel(messenger, "deadline_dost/core")
        val eventChannel = EventChannel(messenger, "deadline_dost/events")

        eventChannel.setStreamHandler(object : EventChannel.StreamHandler {
            override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
                eventSink = events
            }
            override fun onCancel(arguments: Any?) {
                eventSink = null
            }
        })

        methodChannel.setMethodCallHandler { call, result ->
            try {
                when (call.method) {
                    "getStatus" -> {
                        val enabledPackages = NotificationManagerCompat
                            .getEnabledListenerPackages(activity)
                        val listenerEnabled = enabledPackages.contains(activity.packageName)
                        
                        val notificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                                    android.content.pm.PackageManager.PERMISSION_GRANTED
                        } else {
                            true
                        }
                        
                        val settingsConfigured = settings.apiUrl != null && settings.accessCode != null
                        
                        // Check exact alarm permission
                        val exactAlarm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val alarmManager = activity.getSystemService(android.content.Context.ALARM_SERVICE) 
                                as android.app.AlarmManager
                            alarmManager.canScheduleExactAlarms()
                        } else {
                            true
                        }
                        
                        result.success(mapOf(
                            "listenerEnabled" to listenerEnabled,
                            "notificationPermission" to notificationPermission,
                            "settingsConfigured" to settingsConfigured,
                            "exactAlarmPermission" to exactAlarm,
                            "workerError" to (settings.workerError ?: "")
                        ))
                    }
                    
                    "openNotificationAccess" -> {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        activity.startActivity(intent)
                        result.success(null)
                    }
                    
                    "openExactAlarmSettings" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val intent = Intent(
                                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                            )
                            activity.startActivity(intent)
                        }
                        result.success(null)
                    }
                    
                    "requestNotificationPermission" -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            activity.requestPermissions(
                                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                                1001
                            )
                        }
                        result.success(true)
                    }
                    
                    "saveSettings" -> {
                        val args = call.arguments as Map<*, *>
                        settings.apiUrl = args["apiUrl"] as? String
                        settings.accessCode = args["accessCode"] as? String
                        settings.workerError = null
                        // Start worker after settings are saved
                        InboxWorker.enqueue(activity.applicationContext)
                        result.success(null)
                    }
                    
                    "listGroups" -> {
                        val groups = repository.listGroups()
                        result.success(groups.map { g ->
                            mapOf(
                                "groupKey" to g.groupKey,
                                "name" to g.name,
                                "enabled" to g.enabled
                            )
                        })
                    }
                    
                    "setGroupEnabled" -> {
                        val args = call.arguments as Map<*, *>
                        val key = args["key"] as String
                        val enabled = args["enabled"] as Boolean
                        repository.setGroupEnabled(key, enabled)
                        notifyChange()
                        result.success(null)
                    }
                    
                    "listMessages" -> {
                        val messages = repository.listMessages()
                        result.success(messages.map { m ->
                            mapOf(
                                "id" to m.id,
                                "dedupeKey" to m.dedupeKey,
                                "groupKey" to m.groupKey,
                                "sender" to m.sender,
                                "text" to m.text,
                                "sentAt" to m.sentAt,
                                "status" to m.status
                            )
                        })
                    }
                    
                    "listTasks" -> {
                        val tasks = repository.listTasks()
                        result.success(tasks.map { t ->
                            mapOf(
                                "id" to t.id,
                                "groupKey" to t.groupKey,
                                "type" to t.type,
                                "course" to t.course,
                                "title" to t.title,
                                "dueAt" to t.dueAt,
                                "status" to t.status,
                                "confirmed" to t.confirmed,
                                "updatedAt" to t.updatedAt
                            )
                        })
                    }
                    
                    "getTaskHistory" -> {
                        val args = call.arguments as Map<*, *>
                        val taskId = (args["id"] as Number).toLong()
                        val events = repository.getTaskEvents(taskId)
                        result.success(events.map { e ->
                            mapOf(
                                "id" to e.id,
                                "taskId" to e.taskId,
                                "messageId" to e.messageId,
                                "action" to e.action,
                                "oldDueAt" to e.oldDueAt,
                                "newDueAt" to e.newDueAt,
                                "createdAt" to e.createdAt
                            )
                        })
                    }
                    
                    "confirmTask" -> {
                        val args = call.arguments as Map<*, *>
                        val taskId = (args["id"] as Number).toLong()
                        val dueAt = (args["dueAt"] as Number).toLong()
                        val task = repository.getTask(taskId)
                        if (task != null) {
                            val updatedTask = task.copy(
                                dueAt = dueAt,
                                confirmed = true,
                                updatedAt = System.currentTimeMillis()
                            )
                            repository.updateTask(updatedTask)
                            AlarmScheduler.reschedule(activity.applicationContext, updatedTask)
                            notifyChange()
                            result.success(null)
                        } else {
                            result.error("NOT_FOUND", "Task not found", null)
                        }
                    }
                    
                    "completeTask" -> {
                        val args = call.arguments as Map<*, *>
                        val taskId = (args["id"] as Number).toLong()
                        val task = repository.getTask(taskId)
                        if (task != null) {
                            val updatedTask = task.copy(
                                status = "DONE",
                                updatedAt = System.currentTimeMillis()
                            )
                            repository.updateTask(updatedTask)
                            AlarmScheduler.reschedule(activity.applicationContext, updatedTask)
                            notifyChange()
                            result.success(null)
                        } else {
                            result.error("NOT_FOUND", "Task not found", null)
                        }
                    }
                    
                    "listReviews" -> {
                        val messages = repository.listReviewMessages()
                        result.success(messages.map { m ->
                            mapOf(
                                "id" to m.id,
                                "dedupeKey" to m.dedupeKey,
                                "groupKey" to m.groupKey,
                                "sender" to m.sender,
                                "text" to m.text,
                                "sentAt" to m.sentAt,
                                "status" to m.status,
                                "extractionJson" to m.extractionJson
                            )
                        })
                    }
                    
                    "resolveReview" -> {
                        val args = call.arguments as Map<*, *>
                        val messageId = (args["messageId"] as Number).toLong()
                        val decision = args["decision"] as String
                        val taskId = args["taskId"] as? Long
                        
                        // For now, just update the message status
                        // Full implementation would handle CREATE/UPDATE decisions
                        when (decision) {
                            "IGNORE" -> {
                                repository.updateMessageStatus(messageId, "IGNORED")
                            }
                            "CREATE" -> {
                                // TODO: Create task from extraction JSON
                                repository.updateMessageStatus(messageId, "DONE")
                            }
                            "UPDATE" -> {
                                if (taskId != null) {
                                    // TODO: Update task
                                    repository.updateMessageStatus(messageId, "DONE")
                                } else {
                                    result.error("INVALID", "taskId required for UPDATE", null)
                                    return@setMethodCallHandler
                                }
                            }
                        }
                        notifyChange()
                        result.success(null)
                    }
                    
                    "submitPastedMessage" -> {
                        val args = call.arguments as Map<*, *>
                        val text = args["text"] as String
                        if (text.isBlank()) {
                            result.error("INVALID", "Text is empty", null)
                            return@setMethodCallHandler
                        }
                        
                        val normalisedText = com.deadlinedost.app.capture.MessageParser.normaliseText(text)
                        val timestamp = System.currentTimeMillis()
                        val dedupeKey = com.deadlinedost.app.capture.MessageParser.dedupeKey(
                            "manual", "user", timestamp, normalisedText
                        )
                        
                        repository.insertMessage(dedupeKey, "manual", "user", text, timestamp)
                        
                        // Start the worker to process the pasted message
                        InboxWorker.enqueue(activity.applicationContext)
                        
                        notifyChange()
                        result.success(null)
                    }
                    
                    "scheduleTestAlarm" -> {
                        val args = call.arguments as Map<*, *>
                        val seconds = (args["seconds"] as Number).toInt()
                        if (seconds <= 0) {
                            result.error("INVALID", "seconds must be greater than zero", null)
                            return@setMethodCallHandler
                        }
                        AlarmScheduler.scheduleTestAlarm(activity.applicationContext, seconds)
                        result.success(null)
                    }
                    
                    else -> result.notImplemented()
                }
            } catch (e: Exception) {
                result.error("ERROR", e.message, e.stackTraceToString())
            }
        }
    }

    fun notifyChange() {
        mainHandler.post {
            eventSink?.success("change")
        }
    }
}

package com.deadlinedost.app.bridge

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.deadlinedost.app.alarm.AlarmScheduler
import com.deadlinedost.app.alarm.Notifier
import com.deadlinedost.app.data.Repository
import com.deadlinedost.app.data.Settings as AppSettings
import com.deadlinedost.app.domain.Extraction
import com.deadlinedost.app.domain.Task
import com.deadlinedost.app.domain.TaskEvent
import com.deadlinedost.app.work.InboxWorker
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodChannel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object Channels {
    private const val TAG = "ManualPaste"
    private val KARACHI_ZONE = ZoneId.of("Asia/Karachi")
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
                        
                        val apiConfigured = !settings.apiBaseUrl.isNullOrBlank()
                        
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
                            "apiConfigured" to apiConfigured,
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
                        result.success(null)
                    }
                    
                    "configureApiBaseUrl" -> {
                        val args = call.arguments as Map<*, *>
                        val baseUrl = (args["baseUrl"] as? String)?.trim()?.trimEnd('/')
                        if (!baseUrl.isNullOrEmpty()) {
                            val parsed = java.net.URI(baseUrl)
                            require(
                                parsed.scheme in setOf("http", "https") &&
                                    !parsed.host.isNullOrBlank() &&
                                    parsed.rawQuery == null &&
                                    parsed.rawFragment == null
                            ) { "Invalid backend configuration" }
                        }
                        val normalizedBaseUrl = baseUrl?.takeIf { it.isNotEmpty() }
                        val changed = settings.apiBaseUrl != normalizedBaseUrl
                        settings.apiBaseUrl = normalizedBaseUrl
                        settings.clearLegacyApiSettings()
                        if (changed) settings.workerError = null
                        if (normalizedBaseUrl != null) {
                            InboxWorker.enqueue(
                                activity.applicationContext,
                                replaceExisting = changed
                            )
                        }
                        result.success(normalizedBaseUrl != null)
                    }

                    "retryPendingMessages" -> {
                        InboxWorker.enqueue(
                            activity.applicationContext,
                            replaceExisting = true
                        )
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
                                "createdAt" to e.createdAt,
                                "sourceText" to e.sourceText,
                                "sourceSender" to e.sourceSender,
                                "sourceSentAt" to e.sourceSentAt
                            )
                        })
                    }
                    
                    "confirmTask" -> {
                        val args = call.arguments as Map<*, *>
                        val taskId = (args["id"] as Number).toLong()
                        val dueAt = (args["dueAt"] as Number).toLong()
                        val task = repository.getTask(taskId)
                        if (task != null) {
                            if (task.status != "ACTIVE") {
                                result.error("INVALID", "Only active tasks can be confirmed", null)
                                return@setMethodCallHandler
                            }
                            val now = System.currentTimeMillis()
                            val updatedTask = task.copy(
                                dueAt = dueAt,
                                confirmed = true,
                                updatedAt = now
                            )
                            val db = repository.getWritableDb()
                            db.beginTransaction()
                            try {
                                repository.updateTask(updatedTask)
                                repository.insertTaskEvent(
                                    TaskEvent(
                                        taskId = taskId,
                                        messageId = 0,
                                        action = "CONFIRM",
                                        oldDueAt = task.dueAt,
                                        newDueAt = dueAt,
                                        createdAt = now
                                    )
                                )
                                db.setTransactionSuccessful()
                            } finally {
                                db.endTransaction()
                            }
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
                            if (task.status != "ACTIVE") {
                                result.error("INVALID", "Only active tasks can be completed", null)
                                return@setMethodCallHandler
                            }
                            val now = System.currentTimeMillis()
                            val updatedTask = task.copy(
                                status = "DONE",
                                updatedAt = now
                            )
                            val db = repository.getWritableDb()
                            db.beginTransaction()
                            try {
                                repository.updateTask(updatedTask)
                                repository.insertTaskEvent(
                                    TaskEvent(
                                        taskId = taskId,
                                        messageId = 0,
                                        action = "DONE",
                                        oldDueAt = task.dueAt,
                                        createdAt = now
                                    )
                                )
                                db.setTransactionSuccessful()
                            } finally {
                                db.endTransaction()
                            }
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
                        val taskId = (args["taskId"] as? Number)?.toLong()
                        val dueAtMillis = (args["dueAtMillis"] as? Number)?.toLong()
                        val dueAtMillisList = (args["dueAtMillisList"] as? List<*>)
                            ?.map { (it as? Number)?.toLong() }
                        val confirmed = args["confirmed"] as? Boolean
                        resolveReview(
                            activity.applicationContext,
                            repository,
                            messageId,
                            taskId,
                            decision,
                            dueAtMillis,
                            dueAtMillisList,
                            confirmed
                        )
                        result.success(null)
                    }
                    
                    "submitPastedMessage" -> {
                        val args = call.arguments as Map<*, *>
                        val text = args["text"] as String
                        if (text.isBlank()) {
                            Log.w(TAG, "Manual paste rejected: empty text")
                            result.error("INVALID", "Text is empty", null)
                            return@setMethodCallHandler
                        }
                        
                        val normalisedText = com.deadlinedost.app.capture.MessageParser.normaliseText(text)
                        val timestamp = System.currentTimeMillis()
                        val dedupeKey = com.deadlinedost.app.capture.MessageParser.dedupeKey(
                            "manual", "user", timestamp, normalisedText
                        )
                        
                        val inserted = repository.insertMessage(
                            dedupeKey, "manual", "user", text, timestamp
                        )
                        if (!inserted) {
                            Log.e(TAG, "Manual paste could not be queued")
                            result.error("QUEUE_FAILED", "Message could not be queued", null)
                            return@setMethodCallHandler
                        }
                        Log.i(TAG, "Manual paste queued: characters=${text.length}")
                        
                        // Start the worker to process the pasted message
                        InboxWorker.enqueue(activity.applicationContext)
                        Log.i(TAG, "Manual paste sent to background worker")
                        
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

    private fun resolveReview(
        context: android.content.Context,
        repository: Repository,
        messageId: Long,
        taskId: Long?,
        decision: String,
        dueAtMillis: Long?,
        dueAtMillisList: List<Long?>?,
        requestedConfirmation: Boolean?
    ) {
        val message = repository.getMessage(messageId)
            ?: throw IllegalArgumentException("Review message not found")
        if (message.status != "REVIEW") {
            throw IllegalArgumentException("Message is no longer in review")
        }
        val extraction = message.extractionJson?.let(Extraction::fromJson)
            ?: throw IllegalArgumentException("Review extraction is unavailable")

        if (decision == "IGNORE") {
            val db = repository.getWritableDb()
            db.beginTransaction()
            try {
                repository.updateMessageStatus(messageId, "IGNORED")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            notifyChange()
            return
        }

        val db = repository.getWritableDb()
        val changedTasks = mutableListOf<Pair<String, Task>>()
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            when (decision) {
                "CREATE" -> {
                    val tasksToCreate = extraction.tasks
                        .filter { it.action == "CREATE" }
                        .ifEmpty { listOf(extraction) }
                    tasksToCreate.forEachIndexed { index, item ->
                        val selectedDueAt = dueAtMillisList?.getOrNull(index)
                        val singleTaskDueAt = dueAtMillis.takeIf { tasksToCreate.size == 1 }
                        val dueAt = selectedDueAt
                            ?: singleTaskDueAt
                            ?: item.dueDate?.let { createDueAt(it, item.dueTime) }
                            ?: throw IllegalArgumentException(
                                "Choose a due date before creating this task"
                            )
                        val confirmed = requestedConfirmation
                            ?: if (selectedDueAt != null ||
                                (tasksToCreate.size == 1 && dueAtMillis != null)
                            ) {
                                true
                            } else {
                                !item.needsConfirmation && item.dueTime != null
                            }
                        val type = item.type ?: "OTHER"
                        val title = item.title?.takeIf { it.isNotBlank() }
                            ?: listOfNotNull(item.course, type.lowercase())
                                .joinToString(" ").ifBlank { "Deadline" }
                        val task = Task(
                            id = 0,
                            groupKey = message.groupKey,
                            type = type,
                            course = item.course,
                            title = title,
                            dueAt = dueAt,
                            status = "ACTIVE",
                            confirmed = confirmed,
                            updatedAt = now
                        )
                        val createdTask = task.copy(id = repository.insertTask(task))
                        repository.insertTaskEvent(
                            TaskEvent(
                                taskId = createdTask.id,
                                messageId = messageId,
                                action = "CREATE",
                                newDueAt = dueAt,
                                createdAt = now
                            )
                        )
                        changedTasks.add("created" to createdTask)
                    }
                }

                "UPDATE" -> {
                    val selectedTaskId = taskId
                        ?: throw IllegalArgumentException("Choose a task to update")
                    val task = repository.getTask(selectedTaskId)
                        ?: throw IllegalArgumentException("Task not found")
                    if (task.groupKey != message.groupKey || task.status != "ACTIVE") {
                        throw IllegalArgumentException("Choose an active task from this group")
                    }
                    val dueAt = dueAtMillis ?: updateDueAt(task, extraction)
                    val confirmed = requestedConfirmation ?: when {
                        dueAtMillis != null -> true
                        extraction.dueTime != null -> !extraction.needsConfirmation
                        extraction.needsConfirmation -> false
                        else -> task.confirmed
                    }
                    val updatedTask = task.copy(
                        dueAt = dueAt,
                        confirmed = confirmed,
                        updatedAt = now
                    )
                    repository.updateTask(updatedTask)
                    repository.insertTaskEvent(
                        TaskEvent(
                            taskId = task.id,
                            messageId = messageId,
                            action = "UPDATE",
                            oldDueAt = task.dueAt,
                            newDueAt = dueAt,
                            createdAt = now
                        )
                    )
                    changedTasks.add("updated" to updatedTask)
                }

                else -> throw IllegalArgumentException("Unsupported review decision")
            }
            repository.updateMessageStatus(messageId, "DONE")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }

        changedTasks.forEach { (action, task) ->
            AlarmScheduler.reschedule(context, task)
            Notifier.showQuietTaskChange(context, action, task)
        }
        notifyChange()
    }

    private fun createDueAt(date: String, time: String?): Long {
        val dueDate = LocalDate.parse(date)
        val dueTime = time?.let { LocalTime.parse(it) } ?: LocalTime.of(23, 59)
        return ZonedDateTime.of(dueDate, dueTime, KARACHI_ZONE)
            .toInstant()
            .toEpochMilli()
    }

    private fun updateDueAt(task: Task, extraction: Extraction): Long {
        if (extraction.dueDate == null && extraction.dueTime == null) {
            throw IllegalArgumentException("Choose a new due date or time")
        }
        val oldDue = Instant.ofEpochMilli(task.dueAt).atZone(KARACHI_ZONE)
        val date = extraction.dueDate?.let { LocalDate.parse(it) } ?: oldDue.toLocalDate()
        val time = extraction.dueTime?.let { LocalTime.parse(it) } ?: oldDue.toLocalTime()
        return ZonedDateTime.of(date, time, KARACHI_ZONE).toInstant().toEpochMilli()
    }

    fun notifyChange() {
        mainHandler.post {
            eventSink?.success("change")
        }
    }
}

package com.deadlinedost.app.work

import android.content.Context
import androidx.work.*
import com.deadlinedost.app.alarm.AlarmScheduler
import com.deadlinedost.app.alarm.Notifier
import com.deadlinedost.app.bridge.Channels
import com.deadlinedost.app.data.Repository
import com.deadlinedost.app.data.Settings
import com.deadlinedost.app.domain.Extraction
import com.deadlinedost.app.domain.TaskEvent
import com.deadlinedost.app.domain.TaskReducer
import com.deadlinedost.app.net.ExtractClient
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Worker that processes pending messages through the extraction pipeline.
 * - Unique work, network constraint, ordered processing
 * - Backoff retry for temporary failures
 * - Marks FAILED after 5 attempts
 * - Processes oldest messages first
 * - Applies TaskReducer changes in a transaction
 */
class InboxWorker(
    context: Context,
    workerParams: WorkerParameters
) : Worker(context, workerParams) {

    companion object {
        const val WORK_NAME = "inbox_processing"
        
        /**
         * Enqueues the worker to process pending messages.
         * Uses unique work to ensure only one runs at a time.
         */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<InboxWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(
                    BackoffPolicy.LINEAR,
                    android.app.job.JobInfo.DEFAULT_INITIAL_BACKOFF_MILLIS,
                    java.util.concurrent.TimeUnit.MILLISECONDS
                )
                .build()
            
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }

    override fun doWork(): Result {
        val settings = Settings(applicationContext)
        val apiUrl = settings.apiUrl
        val accessCode = settings.accessCode
        
        if (apiUrl.isNullOrBlank() || accessCode.isNullOrBlank()) {
            settings.workerError = "API settings are missing"
            return Result.failure()
        }
        
        val repository = Repository(applicationContext)
        val client = ExtractClient(apiUrl, accessCode)
        
        // Get pending messages (oldest first)
        val pendingMessages = repository.listPendingMessages()
        
        for (message in pendingMessages) {
            // Format sentAt as ISO-8601
            val sentAt = formatSentAt(message.sentAt)
            
            when (val result = client.extract(message.text, sentAt)) {
                is ExtractClient.Result.Success -> {
                    // Get active tasks for this group
                    val activeTasks = repository.listActiveTasksForGroup(message.groupKey)
                    
                    // Reduce
                    val changes = TaskReducer.reduce(result.extraction, message, activeTasks)
                    
                    // Apply changes in a transaction
                    applyChanges(repository, message.id, changes, result.extraction)
                }
                
                is ExtractClient.Result.BadRequest -> {
                    // Mark FAILED, continue
                    repository.updateMessageStatus(message.id, "FAILED")
                }
                
                is ExtractClient.Result.Unauthorized -> {
                    settings.workerError = "The access code was rejected"
                    return Result.failure()
                }
                
                is ExtractClient.Result.TempError -> {
                    if (runAttemptCount >= 4) {
                        repository.updateMessageStatus(message.id, "FAILED")
                    } else {
                        return Result.retry()
                    }
                }
                
                is ExtractClient.Result.Failed -> {
                    // Mark FAILED
                    repository.updateMessageStatus(message.id, "FAILED")
                }
            }
        }
        
        return Result.success()
    }

    private fun formatSentAt(epochMillis: Long): String {
        val instant = Instant.ofEpochMilli(epochMillis)
        val zonedDateTime = ZonedDateTime.ofInstant(instant, ZoneId.of("Asia/Karachi"))
        return zonedDateTime.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
    }

    private fun applyChanges(
        repository: Repository,
        messageId: Long,
        changes: List<TaskReducer.TaskChange>,
        extraction: Extraction
    ) {
        val db = repository.getWritableDb()
        var finalStatus = "DONE"
        val extractionJson = extraction.toJson()
        val changedTasks = mutableListOf<Pair<String, com.deadlinedost.app.domain.Task>>()
        db.beginTransaction()
        try {
            for (change in changes) {
                when (change) {
                    is TaskReducer.TaskChange.Create -> {
                        val now = System.currentTimeMillis()
                        val task = com.deadlinedost.app.domain.Task(
                            id = 0,
                            groupKey = change.groupKey,
                            type = change.type,
                            course = change.course,
                            title = change.title,
                            dueAt = change.dueAt,
                            status = "ACTIVE",
                            confirmed = change.confirmed,
                            updatedAt = now
                        )
                        val taskId = repository.insertTask(task)
                        changedTasks.add("created" to task.copy(id = taskId))
                        repository.insertTaskEvent(TaskEvent(
                            taskId = taskId,
                            messageId = messageId,
                            action = "CREATE",
                            oldDueAt = null,
                            newDueAt = change.dueAt,
                            createdAt = now
                        ))
                    }
                    
                    is TaskReducer.TaskChange.Update -> {
                        val task = repository.getTask(change.taskId)
                        if (task != null) {
                            val now = System.currentTimeMillis()
                            val oldDueAt = task.dueAt
                            val updatedTask = task.copy(
                                dueAt = change.newDueAt,
                                confirmed = change.confirmed,
                                updatedAt = now
                            )
                            repository.updateTask(updatedTask)
                            changedTasks.add("updated" to updatedTask)
                            repository.insertTaskEvent(TaskEvent(
                                taskId = change.taskId,
                                messageId = messageId,
                                action = "UPDATE",
                                oldDueAt = oldDueAt,
                                newDueAt = change.newDueAt,
                                createdAt = now
                            ))
                        }
                    }
                    
                    is TaskReducer.TaskChange.Cancel -> {
                        val task = repository.getTask(change.taskId)
                        if (task != null) {
                            val now = System.currentTimeMillis()
                            val updatedTask = task.copy(
                                status = "CANCELLED",
                                updatedAt = now
                            )
                            repository.updateTask(updatedTask)
                            changedTasks.add("cancelled" to updatedTask)
                            repository.insertTaskEvent(TaskEvent(
                                taskId = change.taskId,
                                messageId = messageId,
                                action = "CANCEL",
                                oldDueAt = task.dueAt,
                                newDueAt = null,
                                createdAt = now
                            ))
                        }
                    }
                    
                    is TaskReducer.TaskChange.Review -> {
                        finalStatus = "REVIEW"
                    }
                    
                    is TaskReducer.TaskChange.Ignore -> {
                        finalStatus = "IGNORED"
                    }
                }
            }

            repository.updateMessageStatus(messageId, finalStatus, extractionJson)
            
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changedTasks.forEach { (action, task) ->
            AlarmScheduler.reschedule(applicationContext, task)
            Notifier.showQuietTaskChange(applicationContext, action, task)
        }
        if (changedTasks.isNotEmpty()) Channels.notifyChange()
    }
}

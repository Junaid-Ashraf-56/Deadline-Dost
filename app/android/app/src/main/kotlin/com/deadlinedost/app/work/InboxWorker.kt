package com.deadlinedost.app.work

import android.content.Context
import android.util.Log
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
        private const val TAG = "InboxWorker"
        const val WORK_NAME = "inbox_processing"
        
        /**
         * Enqueues the worker to process pending messages.
         * Uses unique work to ensure only one runs at a time.
         */
        fun enqueue(context: Context, replaceExisting: Boolean = false) {
            Log.d(
                TAG,
                "Enqueueing inbox processing work" +
                    if (replaceExisting) " and replacing existing work" else ""
            )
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
                .enqueueUniqueWork(
                    WORK_NAME,
                    if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                    request
                )
        }
    }

    override fun doWork(): Result {
        Log.i(TAG, "Inbox processing started; attempt=$runAttemptCount")
        val settings = Settings(applicationContext)
        val apiBaseUrl = settings.apiBaseUrl
        
        if (apiBaseUrl.isNullOrBlank()) {
            settings.workerError = "Couldn't connect right now. Please try again later."
            Log.e(TAG, "Inbox processing stopped: backend URL is not configured in this build")
            return Result.failure()
        }
        
        val repository = Repository(applicationContext)
        val client = ExtractClient(apiBaseUrl)
        
        // Get pending messages (oldest first)
        val pendingMessages = repository.listPendingMessages()
        Log.i(TAG, "Found ${pendingMessages.size} pending message(s)")
        
        for (message in pendingMessages) {
            val source = if (message.groupKey == "manual") "manual-paste" else "whatsapp"
            Log.d(TAG, "Processing $source message id=${message.id}")
            // Format sentAt as ISO-8601
            val sentAt = formatSentAt(message.sentAt)
            
            when (val result = client.extract(message.text, sentAt)) {
                is ExtractClient.Result.Success -> {
                    // Get active tasks for this group
                    val activeTasks = repository.listActiveTasksForGroup(message.groupKey)
                    
                    // Reduce
                    val taskExtractions =
                        result.extraction.tasks.ifEmpty { listOf(result.extraction) }
                    val reducedChanges = taskExtractions.flatMap { extraction ->
                        if (extraction.needsConfirmation) {
                            listOf(TaskReducer.TaskChange.Review(message.id))
                        } else {
                            TaskReducer.reduce(extraction, message, activeTasks)
                        }
                    }
                    val changes = if (
                        reducedChanges.any { it is TaskReducer.TaskChange.Review }
                    ) {
                        listOf(TaskReducer.TaskChange.Review(message.id))
                    } else {
                        reducedChanges
                    }
                    
                    // Apply changes in a transaction
                    val finalStatus =
                        applyChanges(repository, message.id, changes, result.extraction)
                    Log.i(
                        TAG,
                        "$source message id=${message.id} processed: " +
                            "action=${result.extraction.action}, " +
                            "status=$finalStatus, changes=${changes.size}"
                    )
                    settings.workerError = null
                }
                
                is ExtractClient.Result.BadRequest -> {
                    // Mark FAILED, continue
                    repository.updateMessageStatus(message.id, "FAILED")
                    settings.workerError = result.message
                    Log.w(TAG, "$source message id=${message.id} was rejected as invalid")
                }
                
                is ExtractClient.Result.TempError -> {
                    settings.workerError = result.message
                    if (!InboxRetryPolicy.shouldRetry(runAttemptCount)) {
                        Log.e(
                            TAG,
                            "$source message id=${message.id} could not reach extraction " +
                                "after retries: ${result.diagnostic}; leaving message pending"
                        )
                        return Result.success()
                    } else {
                        Log.w(
                            TAG,
                            "Temporary extraction failure for $source message id=${message.id}: " +
                                "${result.diagnostic}; retrying"
                        )
                        return Result.retry()
                    }
                }
            }
        }
        
        Log.i(TAG, "Inbox processing finished")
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
    ): String {
        val db = repository.getWritableDb()
        val finalStatus = when {
            changes.any { it is TaskReducer.TaskChange.Review } -> "REVIEW"
            changes.isNotEmpty() && changes.all { it is TaskReducer.TaskChange.Ignore } -> "IGNORED"
            else -> "DONE"
        }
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
                    
                    is TaskReducer.TaskChange.Review -> {}

                    is TaskReducer.TaskChange.Ignore -> {}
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
        Channels.notifyChange()
        return finalStatus
    }
}

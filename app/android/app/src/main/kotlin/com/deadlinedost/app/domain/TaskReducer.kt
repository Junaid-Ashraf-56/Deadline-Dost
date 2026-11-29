package com.deadlinedost.app.domain

import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Pure Kotlin object for reducing extractions into task changes.
 * No Android imports, I/O or system clock.
 */
object TaskReducer {

    /**
     * Sealed type representing possible changes to tasks.
     */
    sealed class TaskChange {
        data class Create(
            val groupKey: String,
            val type: String,
            val course: String?,
            val title: String,
            val dueAt: Long,
            val confirmed: Boolean
        ) : TaskChange()

        data class Update(
            val taskId: Long,
            val type: String?,
            val course: String?,
            val title: String?,
            val dueDate: String?,
            val dueTime: String?,
            val confirmed: Boolean
        ) : TaskChange()

        data class Cancel(val taskId: Long) : TaskChange()

        data class Review(val messageId: Long) : TaskChange()

        data class Ignore(val messageId: Long) : TaskChange()
    }

    /**
     * Reduces an extraction and message into a list of task changes.
     * 
     * @param extraction The extraction result from the LLM
     * @param message The source message
     * @param activeTasks List of active tasks for the same group
     * @return List of TaskChange objects representing the result
     */
    fun reduce(
        extraction: Extraction,
        message: RawMessage,
        activeTasks: List<Task>
    ): List<TaskChange> {
        TODO("Junaid implements this")
    }
}

package com.deadlinedost.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Pure Kotlin object for reducing extractions into task changes.
 * No Android imports, I/O or system clock.
 */
object TaskReducer {

    private val KARACHI_ZONE = ZoneId.of("Asia/Karachi")
    private const val MILLIS_PER_HOUR = 60 * 60 * 1000L
    private const val HOURS_24 = 24 * MILLIS_PER_HOUR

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
            val newDueAt: Long,
            val confirmed: Boolean
        ) : TaskChange()

        data class Cancel(val taskId: Long) : TaskChange()

        data class Review(val messageId: Long) : TaskChange()

        data class Ignore(val messageId: Long) : TaskChange()
    }

    /**
     * Reduces an extraction and message into a list of task changes.
     * Follows the table in context.md section 9.
     */
    fun reduce(
        extraction: Extraction,
        message: RawMessage,
        activeTasks: List<Task>
    ): List<TaskChange> {
        // Row 1: NONE -> Ignore
        if (extraction.action == "NONE") {
            return listOf(TaskChange.Ignore(message.id))
        }

        // CREATE actions
        if (extraction.action == "CREATE") {
            return handleCreate(extraction, message, activeTasks)
        }

        // UPDATE actions
        if (extraction.action == "UPDATE") {
            return handleUpdate(extraction, message, activeTasks)
        }

        // CANCEL actions
        if (extraction.action == "CANCEL") {
            return handleCancel(extraction, message, activeTasks)
        }

        // Unknown action -> Ignore
        return listOf(TaskChange.Ignore(message.id))
    }

    private fun handleCreate(
        extraction: Extraction,
        message: RawMessage,
        activeTasks: List<Task>
    ): List<TaskChange> {
        // Row 2: CREATE with no dueDate -> REVIEW
        if (extraction.dueDate == null) {
            return listOf(TaskChange.Review(message.id))
        }

        val newDueAt = resolveDueAt(extraction)
        
        // Find matching candidates (same group, ACTIVE, within 24h window)
        val candidates = findCandidates(extraction, activeTasks, message.sentAt)
        
        // Row 3: Same type, same course, same due instant -> Ignore as repeat
        // "A null course matches only a null course" for CREATE repeat rule
        val duplicate = candidates.find { task ->
            val typeMatch = task.type == extraction.type
            val courseMatch = when {
                task.course == null && extraction.course == null -> true
                task.course == null || extraction.course == null -> false
                else -> task.course.equals(extraction.course, ignoreCase = true)
            }
            val dueMatch = task.dueAt == newDueAt
            typeMatch && courseMatch && dueMatch
        }
        
        if (duplicate != null) {
            return listOf(TaskChange.Ignore(message.id))
        }
        
        // Row 4: Same type and non-null course, different due instant -> REVIEW
        if (extraction.course != null) {
            val sameTypeAndCourse = candidates.any { task ->
                val typeMatch = task.type == extraction.type
                val courseMatch = task.course?.equals(extraction.course, ignoreCase = true) == true
                typeMatch && courseMatch
            }
            if (sameTypeAndCourse) {
                return listOf(TaskChange.Review(message.id))
            }
        }
        
        // Row 5: Otherwise -> New task
        // Missing time defaults to 23:59, unconfirmed
        val confirmed = !extraction.needsConfirmation && extraction.dueTime != null
        
        return listOf(TaskChange.Create(
            groupKey = message.groupKey,
            type = extraction.type ?: "OTHER",
            course = extraction.course,
            title = extraction.title ?: "",
            dueAt = newDueAt,
            confirmed = confirmed
        ))
    }

    private fun handleUpdate(
        extraction: Extraction,
        message: RawMessage,
        activeTasks: List<Task>
    ): List<TaskChange> {
        val candidates = findCandidates(extraction, activeTasks, message.sentAt)
        
        // Row 7: 0 or 2+ candidates -> REVIEW
        if (candidates.size != 1) {
            return listOf(TaskChange.Review(message.id))
        }
        
        val task = candidates[0]
        
        // Check if there's anything to change
        val hasDate = extraction.dueDate != null
        val hasTime = extraction.dueTime != null
        
        // Neither date nor time -> REVIEW
        if (!hasDate && !hasTime) {
            return listOf(TaskChange.Review(message.id))
        }
        
        // Compute new due instant, keeping old values when missing
        val newDueAt = computeNewDueAt(task, extraction)
        
        // If result equals old due instant -> REVIEW
        if (newDueAt == task.dueAt) {
            return listOf(TaskChange.Review(message.id))
        }
        
        // Row 6: Exactly 1 candidate, has date or time -> Update
        val confirmed = when {
            extraction.dueTime != null -> !extraction.needsConfirmation && true
            extraction.needsConfirmation -> false
            else -> task.confirmed // Keep old confirmation when no new time and date is clear
        }
        
        return listOf(TaskChange.Update(
            taskId = task.id,
            newDueAt = newDueAt,
            confirmed = confirmed
        ))
    }

    private fun handleCancel(
        extraction: Extraction,
        message: RawMessage,
        activeTasks: List<Task>
    ): List<TaskChange> {
        val candidates = findCandidates(extraction, activeTasks, message.sentAt)
        
        // Row 9: 0 or 2+ candidates -> REVIEW
        if (candidates.size != 1) {
            return listOf(TaskChange.Review(message.id))
        }
        
        // Row 8: Exactly 1 candidate -> Cancel
        return listOf(TaskChange.Cancel(candidates[0].id))
    }

    /**
     * Finds matching candidate tasks for UPDATE/CANCEL operations.
     * 
     * Matching rules (from context.md section 9):
     * - ACTIVE status
     * - Same group
     * - dueAt >= message.sentAt - 24h (due no earlier than 24 hours ago)
     * - Filter by type when extraction.type is not null and not OTHER
     * - Filter by course when extraction.course is not null (case-insensitive)
     */
    private fun findCandidates(
        extraction: Extraction,
        activeTasks: List<Task>,
        sentAt: Long
    ): List<Task> {
        val cutoffTime = sentAt - HOURS_24
        
        return activeTasks.filter { task ->
            // Must be ACTIVE
            if (task.status != "ACTIVE") return@filter false
            
            // Must be same group as the message's group (extraction doesn't have groupKey)
            // Note: activeTasks should already be filtered by group before calling reduce
            
            // Must be due no earlier than 24 hours ago
            if (task.dueAt < cutoffTime) return@filter false
            
            // Filter by type when extraction.type is not null and not OTHER
            if (extraction.type != null && extraction.type != "OTHER") {
                if (task.type != extraction.type) return@filter false
            }
            
            // Filter by course when extraction.course is not null (case-insensitive)
            if (extraction.course != null) {
                if (task.course == null) return@filter false
                if (!task.course.equals(extraction.course, ignoreCase = true)) return@filter false
            }
            
            true
        }
    }

    /**
     * Computes the new due instant for an UPDATE, keeping old values when missing.
     */
    private fun computeNewDueAt(task: Task, extraction: Extraction): Long {
        // Parse existing task due time in Karachi timezone
        val existingDateTime = ZonedDateTime.ofInstant(
            java.time.Instant.ofEpochMilli(task.dueAt),
            KARACHI_ZONE
        )
        
        // Use new date or keep old
        val newDate = if (extraction.dueDate != null) {
            val parts = extraction.dueDate.split("-")
            LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
        } else {
            existingDateTime.toLocalDate()
        }
        
        // Use new time or keep old
        val newTime = if (extraction.dueTime != null) {
            val parts = extraction.dueTime.split(":")
            LocalTime.of(parts[0].toInt(), parts[1].toInt(), 0)
        } else {
            existingDateTime.toLocalTime()
        }
        
        return ZonedDateTime.of(newDate, newTime, KARACHI_ZONE)
            .toInstant()
            .toEpochMilli()
    }

    /**
     * Resolves the dueAt timestamp from extraction fields.
     * Missing time defaults to 23:59.
     */
    private fun resolveDueAt(extraction: Extraction): Long {
        val dateStr = extraction.dueDate 
            ?: throw IllegalArgumentException("dueDate is required for CREATE")
        
        val parts = dateStr.split("-")
        val year = parts[0].toInt()
        val month = parts[1].toInt()
        val day = parts[2].toInt()
        
        val (hour, minute) = if (extraction.dueTime != null) {
            val timeParts = extraction.dueTime.split(":")
            timeParts[0].toInt() to timeParts[1].toInt()
        } else {
            23 to 59
        }
        
        val localDate = LocalDate.of(year, month, day)
        val localTime = LocalTime.of(hour, minute, 0)
        
        return ZonedDateTime.of(localDate, localTime, KARACHI_ZONE)
            .toInstant()
            .toEpochMilli()
    }
}

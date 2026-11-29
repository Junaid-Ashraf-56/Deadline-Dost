package com.deadlinedost.app

import com.deadlinedost.app.domain.Extraction
import com.deadlinedost.app.domain.RawMessage
import com.deadlinedost.app.domain.Task
import com.deadlinedost.app.domain.TaskReducer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
import kotlin.test.assertNull

/**
 * Tests for TaskReducer - covering all 9 reducer table rows, confirmation rules, and edge cases.
 * All messages use sentAt = 2026-11-28T21:00:00+05:00 (Saturday) in Asia/Karachi timezone.
 */
class TaskReducerTest {
    
    companion object {
        // Reference timestamp: 2026-11-28T21:00:00+05:00 = 1732826400000
        private val SENT_AT = 1732826400000L
        
        // 24 hours ago from sentAt = 2026-11-28T21:00:00 - 24h = 2026-11-27T21:00:00
        private val HOUR_24_AGO = 1732732800000L
        
        // Group key for all tests
        private const val GROUP_KEY = "test-group"
        
        // Helper to create a RawMessage
        private fun createMessage(
            id: Long,
            text: String,
            status: String = "PENDING"
        ) = RawMessage(
            id = id,
            dedupeKey = "key_$id",
            groupKey = GROUP_KEY,
            sender = "sender",
            text = text,
            sentAt = SENT_AT,
            status = status
        )
        
        // Helper to create an active Task
        private fun createTask(
            id: Long,
            type: String,
            course: String?,
            title: String,
            dueAt: Long,
            confirmed: Boolean = false
        ) = Task(
            id = id,
            groupKey = GROUP_KEY,
            type = type,
            course = course,
            title = title,
            dueAt = dueAt,
            status = "ACTIVE",
            confirmed = confirmed,
            updatedAt = SENT_AT
        )
    }

    // ============================================================================
    // Test: NONE action -> IGNORE (Reducer Table Row 1)
    // ============================================================================
    
    @Test
    fun `none action results in ignore`() {
        val extraction = Extraction(
            action = "NONE",
            type = null,
            course = null,
            title = null,
            dueDate = null,
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Some message")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Ignore)
    }

    // ============================================================================
    // Test: CREATE with no dueDate -> REVIEW (Reducer Table Row 2)
    // ============================================================================
    
    @Test
    fun `create with no dueDate results in review`() {
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "Assignment",
            dueDate = null,  // No date
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "DB assignment")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    // ============================================================================
    // Test: CREATE with same type, same course, same due instant -> IGNORE (Reducer Table Row 3)
    // ============================================================================
    
    @Test
    fun `create with duplicate task is ignored`() {
        // Task due at 2026-11-29T17:00:00+05:00 = 1732891800000
        val existingDueAt = 1732891800000L
        
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "DB assignment",
            dueDate = "2026-11-29",
            dueTime = "17:00",
            needsConfirmation = true,
            reasons = listOf("AMPM_ASSUMED")
        )
        val message = createMessage(2, "DB assignment kal 5 baje tak")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Ignore)
    }

    // ============================================================================
    // Test: CREATE with same type and course but different due instant -> REVIEW (Reducer Table Row 4)
    // ============================================================================
    
    @Test
    fun `create with same type and course but different due instant results in review`() {
        val existingDueAt = 1732891800000L // 2026-11-29T17:00:00
        
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "DB assignment",
            dueDate = "2026-11-30",  // Different date
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(2, "DB assignment next week")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    // ============================================================================
    // Test: CREATE with no matching candidate -> New task with missing time=23:59, unconfirmed (Reducer Table Row 5)
    // ============================================================================
    
    @Test
    fun `create with no matching candidate creates new task with defaults`() {
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "New assignment",
            dueDate = "2026-11-29",
            dueTime = null,  // No time - should default to 23:59
            needsConfirmation = true,  // Not confirmed
            reasons = listOf("AMPM_ASSUMED")
        )
        val message = createMessage(1, "New DB assignment")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        val create = result[0] as TaskReducer.TaskChange.Create
        assertEquals(GROUP_KEY, create.groupKey)
        assertEquals("ASSIGNMENT", create.type)
        assertEquals("DB", create.course)
        assertEquals("New assignment", create.title)
        // Due at 2026-11-29T23:59:00+05:00 = 1732927740000
        assertEquals(1732927740000L, create.dueAt)
        assertFalse(create.confirmed)  // Unconfirmed because needsConfirmation=true
    }

    @Test
    fun `create with time present and no needsConfirmation is confirmed`() {
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "OOP",
            title = "OOP assignment",
            dueDate = "2026-12-05",
            dueTime = "23:59",  // Time present
            needsConfirmation = false,  // No confirmation needed
            reasons = emptyList()
        )
        val message = createMessage(1, "OOP assignment submit by 5 December 11:59 pm")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        val create = result[0] as TaskReducer.TaskChange.Create
        assertTrue(create.confirmed)  // Confirmed: !needsConfirmation && time present
    }

    // ============================================================================
    // Test: UPDATE with exactly 1 candidate, has date or time -> Update it (Reducer Table Row 6)
    // ============================================================================
    
    @Test
    fun `update with single candidate updates task`() {
        val existingDueAt = 1732891800000L // 2026-11-29T17:00:00
        
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",  // New date
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(2, "Deadline ab Monday hai")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt, confirmed = true)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val update = result[0] as TaskReducer.TaskChange.Update
        assertEquals(1L, update.taskId)
    }

    @Test
    fun `update with only date updates date keeping old time`() {
        val existingDueAt = 1732891800000L // 2026-11-29T17:00:00
        
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",  // New date only
            dueTime = null,          // No time - keep old
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(2, "Deadline ab Monday hai")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt, confirmed = true)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val update = result[0] as TaskReducer.TaskChange.Update
        assertEquals("2026-11-30", update.dueDate)
        assertNull(update.dueTime)  // null means keep old
        // UPDATE keeps old confirmed flag when new date is clear and no new time
        assertTrue(update.confirmed)
    }

    @Test
    fun `update with only time updates time keeping old date`() {
        val existingDueAt = 1732891800000L // 2026-11-29T17:00:00
        
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = null,           // No date - keep old
            dueTime = "18:00",        // New time only
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(2, "Deadline ab 6 baje")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt, confirmed = true)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val update = result[0] as TaskReducer.TaskChange.Update
        assertNull(update.dueDate)  // null means keep old
        assertEquals("18:00", update.dueTime)
        // UPDATE with new time uses formula: !needsConfirmation && time present
        assertTrue(update.confirmed)
    }

    // ============================================================================
    // Test: UPDATE with 0 or 2+ candidates -> REVIEW (Reducer Table Row 7)
    // ============================================================================
    
    @Test
    fun `update with no candidates results in review`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `update with multiple candidates results in review`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L),
            createTask(2, "ASSIGNMENT", "OOP", "OOP assignment", 1732891800000L)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    // ============================================================================
    // Test: CANCEL with exactly 1 candidate -> Mark CANCELLED (Reducer Table Row 8)
    // ============================================================================
    
    @Test
    fun `cancel with single candidate cancels task`() {
        val extraction = Extraction(
            action = "CANCEL",
            type = null,
            course = null,
            title = null,
            dueDate = null,
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "DB assignment cancel ho gaya")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val cancel = result[0] as TaskReducer.TaskChange.Cancel
        assertEquals(1L, cancel.taskId)
    }

    // ============================================================================
    // Test: CANCEL with 0 or 2+ candidates -> REVIEW (Reducer Table Row 9)
    // ============================================================================
    
    @Test
    fun `cancel with no candidates results in review`() {
        val extraction = Extraction(
            action = "CANCEL",
            type = null,
            course = null,
            title = null,
            dueDate = null,
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Assignment cancel")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `cancel with multiple candidates results in review`() {
        val extraction = Extraction(
            action = "CANCEL",
            type = null,
            course = null,
            title = null,
            dueDate = null,
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Assignment cancel")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L),
            createTask(2, "ASSIGNMENT", "OOP", "OOP assignment", 1732891800000L)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    // ============================================================================
    // Edge Cases
    // ============================================================================
    
    @Test
    fun `wrong group is not matched`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            Task(
                id = 1,
                groupKey = "other-group",  // Different group
                type = "ASSIGNMENT",
                course = "DB",
                title = "DB assignment",
                dueAt = 1732891800000L,
                status = "ACTIVE",
                confirmed = true,
                updatedAt = SENT_AT
            )
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should be REVIEW because no candidates in the same group
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `inactive task is not matched`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            Task(
                id = 1,
                groupKey = GROUP_KEY,
                type = "ASSIGNMENT",
                course = "DB",
                title = "DB assignment",
                dueAt = 1732891800000L,
                status = "CANCELLED",  // Not ACTIVE
                confirmed = true,
                updatedAt = SENT_AT
            )
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should be REVIEW because no ACTIVE tasks
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `task overdue by more than 24h is not matched`() {
        // Task due 48 hours ago (more than 24h)
        val overdueDueAt = SENT_AT - (48 * 60 * 60 * 1000) // 48 hours ago
        
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", overdueDueAt)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should be REVIEW because candidate is more than 24h overdue
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `task due weeks ahead still matches`() {
        // Task due 2 weeks ahead
        val futureDueAt = SENT_AT + (14 * 24 * 60 * 60 * 1000L) // 2 weeks ahead
        
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-12-12",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", futureDueAt)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should update because task is within 24h window (in the future)
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Update)
    }

    @Test
    fun `course matching is case insensitive`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = "db",  // lowercase
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L)  // uppercase
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should match because course is case-insensitive
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Update)
    }

    @Test
    fun `null course only matches null course`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,  // null course in extraction
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L)  // non-null course
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should be REVIEW because null course doesn't match non-null
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `type OTHER matches anything when type is OTHER`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = "OTHER",
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline badal gayi")
        
        val activeTasks = listOf(
            createTask(1, "QUIZ", "DB", "DB quiz", 1732891800000L)  // different type
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Should match because type=OTHER doesn't filter by type
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Update)
    }

    // ============================================================================
    // Acceptance Messages Tests (1-8 from context.md)
    // ============================================================================
    
    // Acceptance Message 1: "DB assignment kal 5 baje tak" -> New task 29 Nov 17:00, unconfirmed
    @Test
    fun `acceptance message 1 - new assignment kal 5 baje`() {
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "DB assignment",
            dueDate = "2026-11-29",
            dueTime = "17:00",
            needsConfirmation = true,
            reasons = listOf("AMPM_ASSUMED")
        )
        val message = createMessage(1, "DB assignment kal 5 baje tak")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        val create = result[0] as TaskReducer.TaskChange.Create
        assertEquals("ASSIGNMENT", create.type)
        assertEquals("DB", create.course)
        assertEquals(1732891800000L, create.dueAt)  // 29 Nov 17:00 PKT
        assertFalse(create.confirmed)  // needsConfirmation=true
    }

    // Acceptance Message 2: "Deadline ab Monday hai" (after 1) -> Same task moves to 30 Nov 17:00
    @Test
    fun `acceptance message 2 - update to monday`() {
        val existingDueAt = 1732891800000L  // 29 Nov 17:00
        
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(2, "Deadline ab Monday hai")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt, confirmed = false)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val update = result[0] as TaskReducer.TaskChange.Update
        assertEquals(1L, update.taskId)
        assertEquals("2026-11-30", update.dueDate)
        // UPDATE keeps old confirmed flag when new date is clear and no new time
        assertFalse(update.confirmed)  // was false, stays false
    }

    // Acceptance Message 3: "DB assignment cancel ho gaya" (after 2) -> Cancelled
    @Test
    fun `acceptance message 3 - cancel assignment`() {
        val extraction = Extraction(
            action = "CANCEL",
            type = null,
            course = null,
            title = null,
            dueDate = null,
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(3, "DB assignment cancel ho gaya")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732978200000L)  // 30 Nov 17:00
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val cancel = result[0] as TaskReducer.TaskChange.Cancel
        assertEquals(1L, cancel.taskId)
    }

    // Acceptance Message 4: "Assignment kab due hai?" -> No task
    @Test
    fun `acceptance message 4 - question ignored`() {
        val extraction = Extraction(
            action = "NONE",
            type = null,
            course = null,
            title = null,
            dueDate = null,
            dueTime = null,
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(4, "Assignment kab due hai?")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Ignore)
    }

    // Acceptance Message 5: "OOP assignment submit by 5 December 11:59 pm" -> 5 Dec 23:59, confirmed
    @Test
    fun `acceptance message 5 - confirmed assignment with time`() {
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "OOP",
            title = "OOP assignment",
            dueDate = "2026-12-05",
            dueTime = "23:59",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(5, "OOP assignment submit by 5 December 11:59 pm")
        
        val result = TaskReducer.reduce(extraction, message, emptyList())
        
        assertEquals(1, result.size)
        val create = result[0] as TaskReducer.TaskChange.Create
        assertEquals("OOP", create.course)
        // 5 Dec 2026 23:59 PKT = 1733437740000
        assertEquals(1733437740000L, create.dueAt)
        assertTrue(create.confirmed)  // !needsConfirmation && time present
    }

    // Acceptance Message 6: Same notification posted twice -> One message, one task (dedupe in service, not reducer)
    @Test
    fun `acceptance message 6 - duplicate handled by service`() {
        // This is handled by dedupeKey in the capture service, not reducer
        // We test that reducer doesn't create duplicate for same content
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "DB assignment",
            dueDate = "2026-11-29",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "DB assignment kal 5 baje tak")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Same type, course, and due instant -> Ignore as repeat
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Ignore)
    }

    // Acceptance Message 7: Two active assignments, "Deadline ab Monday hai" -> Review item
    @Test
    fun `acceptance message 7 - multiple candidates review`() {
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(7, "Deadline ab Monday hai")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L),
            createTask(2, "ASSIGNMENT", "OOP", "OOP assignment", 1732891800000L)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // 2+ candidates -> REVIEW
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    // Acceptance Message 8: Same reminder forwarded again -> No second task
    @Test
    fun `acceptance message 8 - duplicate reminder ignored`() {
        val extraction = Extraction(
            action = "CREATE",
            type = "ASSIGNMENT",
            course = "DB",
            title = "DB assignment",
            dueDate = "2026-11-29",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(8, "Reminder: DB assignment")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", 1732891800000L)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Same type, course, and due instant -> Ignore as repeat
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Ignore)
    }

    // ============================================================================
    // Additional Edge Cases
    // ============================================================================
    
    @Test
    fun `update with nothing to change results in review`() {
        val existingDueAt = 1732891800000L
        
        // Extraction has same date and time as existing task
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-29",
            dueTime = "17:00",
            needsConfirmation = false,
            reasons = emptyList()
        )
        val message = createMessage(1, "Deadline confirm")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        // Nothing to change -> REVIEW
        assertEquals(1, result.size)
        assertTrue(result[0] is TaskReducer.TaskChange.Review)
    }

    @Test
    fun `update with unclear date clears confirmation`() {
        val existingDueAt = 1732891800000L  // 29 Nov 17:00
        
        // needsConfirmation=true means unclear date
        val extraction = Extraction(
            action = "UPDATE",
            type = null,
            course = null,
            title = null,
            dueDate = "2026-11-30",  // Clear date
            dueTime = "17:00",
            needsConfirmation = true,  // Unclear
            reasons = listOf("AMPM_ASSUMED")
        )
        val message = createMessage(1, "Deadline badal ke Monday ho gayi")
        
        val activeTasks = listOf(
            createTask(1, "ASSIGNMENT", "DB", "DB assignment", existingDueAt, confirmed = true)
        )
        
        val result = TaskReducer.reduce(extraction, message, activeTasks)
        
        assertEquals(1, result.size)
        val update = result[0] as TaskReducer.TaskChange.Update
        // UPDATE with unclear date clears confirmed
        assertFalse(update.confirmed)
    }
}

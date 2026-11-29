package com.deadlinedost.app.data

import android.content.ContentValues
import android.content.Context
import com.deadlinedost.app.domain.*

class Repository(context: Context) {
    private val db = Db(context)

    // ---- Groups ----

    fun insertGroupIfNew(groupKey: String, name: String) {
        val values = ContentValues().apply {
            put("group_key", groupKey)
            put("name", name)
            put("enabled", 0)
        }
        db.writableDatabase.insertWithOnConflict(
            "groups", null, values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    fun setGroupEnabled(key: String, enabled: Boolean) {
        // Cannot disable the manual group
        if (key == "manual" && !enabled) return
        val values = ContentValues().apply {
            put("enabled", if (enabled) 1 else 0)
        }
        db.writableDatabase.update("groups", values, "group_key = ?", arrayOf(key))
    }

    fun listGroups(): List<WhatsAppGroup> {
        val groups = mutableListOf<WhatsAppGroup>()
        db.readableDatabase.rawQuery(
            "SELECT group_key, name, enabled FROM groups ORDER BY name", null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                groups.add(
                    WhatsAppGroup(
                        groupKey = cursor.getString(0),
                        name = cursor.getString(1),
                        enabled = cursor.getInt(2) == 1
                    )
                )
            }
        }
        return groups
    }

    fun listEnabledGroupKeys(): Set<String> {
        val keys = mutableSetOf<String>()
        db.readableDatabase.rawQuery(
            "SELECT group_key FROM groups WHERE enabled = 1", null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                keys.add(cursor.getString(0))
            }
        }
        return keys
    }

    fun isGroupEnabled(groupKey: String): Boolean {
        db.readableDatabase.rawQuery(
            "SELECT enabled FROM groups WHERE group_key = ?", arrayOf(groupKey)
        ).use { cursor ->
            return cursor.moveToFirst() && cursor.getInt(0) == 1
        }
    }

    // ---- Messages ----

    fun insertMessage(dedupeKey: String, groupKey: String, sender: String, text: String, sentAt: Long): Boolean {
        val values = ContentValues().apply {
            put("dedupe_key", dedupeKey)
            put("group_key", groupKey)
            put("sender", sender)
            put("text", text)
            put("sent_at", sentAt)
            put("status", "PENDING")
        }
        val id = db.writableDatabase.insertWithOnConflict(
            "messages", null, values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
        )
        return id != -1L
    }

    fun listMessages(limit: Int = 50): List<RawMessage> {
        val messages = mutableListOf<RawMessage>()
        db.readableDatabase.rawQuery(
            "SELECT id, dedupe_key, group_key, sender, text, sent_at, status, extraction_json FROM messages ORDER BY sent_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                messages.add(cursorToMessage(cursor))
            }
        }
        return messages
    }

    fun listPendingMessages(): List<RawMessage> {
        val messages = mutableListOf<RawMessage>()
        db.readableDatabase.rawQuery(
            "SELECT id, dedupe_key, group_key, sender, text, sent_at, status, extraction_json FROM messages WHERE status = 'PENDING' ORDER BY sent_at ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                messages.add(cursorToMessage(cursor))
            }
        }
        return messages
    }

    fun updateMessageStatus(id: Long, status: String, extractionJson: String? = null) {
        val values = ContentValues().apply {
            put("status", status)
            if (extractionJson != null) put("extraction_json", extractionJson)
        }
        db.writableDatabase.update("messages", values, "id = ?", arrayOf(id.toString()))
    }

    fun listReviewMessages(): List<RawMessage> {
        val messages = mutableListOf<RawMessage>()
        db.readableDatabase.rawQuery(
            "SELECT id, dedupe_key, group_key, sender, text, sent_at, status, extraction_json FROM messages WHERE status = 'REVIEW' ORDER BY sent_at DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                messages.add(cursorToMessage(cursor))
            }
        }
        return messages
    }

    fun getMessage(id: Long): RawMessage? {
        db.readableDatabase.rawQuery(
            "SELECT id, dedupe_key, group_key, sender, text, sent_at, status, extraction_json FROM messages WHERE id = ?",
            arrayOf(id.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursorToMessage(cursor) else null
        }
    }

    // ---- Tasks ----

    fun listTasks(): List<Task> {
        val tasks = mutableListOf<Task>()
        db.readableDatabase.rawQuery(
            "SELECT id, group_key, type, course, title, due_at, status, confirmed, updated_at FROM tasks ORDER BY due_at ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tasks.add(cursorToTask(cursor))
            }
        }
        return tasks
    }

    fun listActiveTasks(): List<Task> {
        val tasks = mutableListOf<Task>()
        db.readableDatabase.rawQuery(
            "SELECT id, group_key, type, course, title, due_at, status, confirmed, updated_at FROM tasks WHERE status = 'ACTIVE' ORDER BY due_at ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tasks.add(cursorToTask(cursor))
            }
        }
        return tasks
    }

    fun listActiveTasksForGroup(groupKey: String): List<Task> {
        val tasks = mutableListOf<Task>()
        db.readableDatabase.rawQuery(
            "SELECT id, group_key, type, course, title, due_at, status, confirmed, updated_at FROM tasks WHERE status = 'ACTIVE' AND group_key = ? ORDER BY due_at ASC",
            arrayOf(groupKey)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                tasks.add(cursorToTask(cursor))
            }
        }
        return tasks
    }

    fun getTask(id: Long): Task? {
        db.readableDatabase.rawQuery(
            "SELECT id, group_key, type, course, title, due_at, status, confirmed, updated_at FROM tasks WHERE id = ?",
            arrayOf(id.toString())
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursorToTask(cursor) else null
        }
    }

    fun insertTask(task: Task): Long {
        val values = ContentValues().apply {
            put("group_key", task.groupKey)
            put("type", task.type)
            put("course", task.course)
            put("title", task.title)
            put("due_at", task.dueAt)
            put("status", task.status)
            put("confirmed", if (task.confirmed) 1 else 0)
            put("updated_at", task.updatedAt)
        }
        return db.writableDatabase.insert("tasks", null, values)
    }

    fun updateTask(task: Task) {
        val values = ContentValues().apply {
            put("group_key", task.groupKey)
            put("type", task.type)
            put("course", task.course)
            put("title", task.title)
            put("due_at", task.dueAt)
            put("status", task.status)
            put("confirmed", if (task.confirmed) 1 else 0)
            put("updated_at", task.updatedAt)
        }
        db.writableDatabase.update("tasks", values, "id = ?", arrayOf(task.id.toString()))
    }

    fun insertTaskEvent(event: TaskEvent) {
        val values = ContentValues().apply {
            put("task_id", event.taskId)
            put("message_id", event.messageId)
            put("action", event.action)
            if (event.oldDueAt != null) put("old_due_at", event.oldDueAt)
            if (event.newDueAt != null) put("new_due_at", event.newDueAt)
            put("created_at", event.createdAt)
        }
        db.writableDatabase.insert("task_events", null, values)
    }

    fun getTaskEvents(taskId: Long): List<TaskEvent> {
        val events = mutableListOf<TaskEvent>()
        db.readableDatabase.rawQuery(
            """SELECT e.id, e.task_id, e.message_id, e.action, e.old_due_at,
                      e.new_due_at, e.created_at, m.text, m.sender, m.sent_at
               FROM task_events e
               LEFT JOIN messages m ON m.id = e.message_id
               WHERE e.task_id = ?
               ORDER BY e.created_at ASC""",
            arrayOf(taskId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                events.add(
                    TaskEvent(
                        id = cursor.getLong(0),
                        taskId = cursor.getLong(1),
                        messageId = cursor.getLong(2),
                        action = cursor.getString(3),
                        oldDueAt = if (cursor.isNull(4)) null else cursor.getLong(4),
                        newDueAt = if (cursor.isNull(5)) null else cursor.getLong(5),
                        createdAt = cursor.getLong(6),
                        sourceText = if (cursor.isNull(7)) null else cursor.getString(7),
                        sourceSender = if (cursor.isNull(8)) null else cursor.getString(8),
                        sourceSentAt = if (cursor.isNull(9)) null else cursor.getLong(9)
                    )
                )
            }
        }
        return events
    }

    // Get the writable database for transaction use
    fun getWritableDb() = db.writableDatabase

    // ---- Helpers ----

    private fun cursorToMessage(cursor: android.database.Cursor): RawMessage {
        return RawMessage(
            id = cursor.getLong(0),
            dedupeKey = cursor.getString(1),
            groupKey = cursor.getString(2),
            sender = cursor.getString(3),
            text = cursor.getString(4),
            sentAt = cursor.getLong(5),
            status = cursor.getString(6),
            extractionJson = if (cursor.isNull(7)) null else cursor.getString(7)
        )
    }

    private fun cursorToTask(cursor: android.database.Cursor): Task {
        return Task(
            id = cursor.getLong(0),
            groupKey = cursor.getString(1),
            type = cursor.getString(2),
            course = if (cursor.isNull(3)) null else cursor.getString(3),
            title = cursor.getString(4),
            dueAt = cursor.getLong(5),
            status = cursor.getString(6),
            confirmed = cursor.getInt(7) == 1,
            updatedAt = cursor.getLong(8)
        )
    }
}

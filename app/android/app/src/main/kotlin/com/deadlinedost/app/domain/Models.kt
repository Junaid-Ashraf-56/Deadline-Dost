package com.deadlinedost.app.domain

import org.json.JSONArray
import org.json.JSONObject

data class WhatsAppGroup(
    val groupKey: String,
    val name: String,
    val enabled: Boolean
)

data class RawMessage(
    val id: Long,
    val dedupeKey: String,
    val groupKey: String,
    val sender: String,
    val text: String,
    val sentAt: Long,
    val status: String,
    val extractionJson: String? = null
)

data class Task(
    val id: Long,
    val groupKey: String,
    val type: String,
    val course: String?,
    val title: String,
    val dueAt: Long,
    val status: String,
    val confirmed: Boolean,
    val updatedAt: Long
)

data class TaskEvent(
    val id: Long = 0,
    val taskId: Long,
    val messageId: Long,
    val action: String,
    val oldDueAt: Long? = null,
    val newDueAt: Long? = null,
    val createdAt: Long,
    val sourceText: String? = null,
    val sourceSender: String? = null,
    val sourceSentAt: Long? = null
)

data class Extraction(
    val action: String,
    val type: String?,
    val course: String?,
    val title: String?,
    val dueDate: String?,
    val dueTime: String?,
    val needsConfirmation: Boolean,
    val reasons: List<String>,
    val tasks: List<Extraction> = emptyList()
) {
    fun toJson(): String {
        return JSONObject().apply {
            put("action", action)
            put("type", type)
            put("course", course)
            put("title", title)
            put("dueDate", dueDate)
            put("dueTime", dueTime)
            put("needsConfirmation", needsConfirmation)
            put("reasons", JSONArray(reasons))
            put("tasks", JSONArray().apply {
                tasks.forEach { put(JSONObject(it.toJson())) }
            })
        }.toString()
    }

    companion object {
        fun fromJson(json: String): Extraction {
            val obj = JSONObject(json)
            val reasonsArr = obj.optJSONArray("reasons") ?: JSONArray()
            val reasons = mutableListOf<String>()
            for (i in 0 until reasonsArr.length()) {
                reasons.add(reasonsArr.getString(i))
            }
            
            // Helper function to get nullable string from JSON
            fun getNullableString(key: String): String? {
                return if (obj.isNull(key)) null else obj.optString(key)
            }
            
            val tasksArray = obj.optJSONArray("tasks") ?: JSONArray()
            val tasks = mutableListOf<Extraction>()
            for (i in 0 until tasksArray.length()) {
                tasks.add(fromJson(tasksArray.getJSONObject(i).toString()))
            }

            return Extraction(
                action = obj.getString("action"),
                type = getNullableString("type"),
                course = getNullableString("course"),
                title = getNullableString("title"),
                dueDate = getNullableString("dueDate"),
                dueTime = getNullableString("dueTime"),
                needsConfirmation = obj.optBoolean("needsConfirmation", false),
                reasons = reasons,
                tasks = tasks
            )
        }
    }
}

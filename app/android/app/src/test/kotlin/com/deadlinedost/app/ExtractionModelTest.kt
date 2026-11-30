package com.deadlinedost.app

import com.deadlinedost.app.domain.Extraction
import org.junit.Assert.assertEquals
import org.junit.Test

class ExtractionModelTest {
    @Test
    fun `multiple extracted tasks survive persistence serialization`() {
        val extraction = Extraction.fromJson(
            """{
                "action":"CREATE",
                "type":"QUIZ",
                "title":"Database quiz",
                "dueDate":"2026-11-29",
                "dueTime":null,
                "needsConfirmation":false,
                "reasons":[],
                "tasks":[
                    {"action":"CREATE","type":"QUIZ","title":"Database quiz","dueDate":"2026-11-29","dueTime":null,"needsConfirmation":false,"reasons":[]},
                    {"action":"CREATE","type":"ASSIGNMENT","title":"Networks assignment","dueDate":"2026-12-04","dueTime":null,"needsConfirmation":false,"reasons":[]}
                ]
            }"""
        )

        val restored = Extraction.fromJson(extraction.toJson())

        assertEquals(2, restored.tasks.size)
        assertEquals("Database quiz", restored.tasks[0].title)
        assertEquals("2026-12-04", restored.tasks[1].dueDate)
    }
}

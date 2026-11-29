package com.deadlinedost.app

import com.deadlinedost.app.domain.Extraction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExtractionTest {

    @Test
    fun `fromJson handles null values as Kotlin null not string null`() {
        // JSON with explicit null values
        val json = """
        {
            "action": "CREATE",
            "type": null,
            "course": null,
            "title": null,
            "dueDate": null,
            "dueTime": null,
            "needsConfirmation": true,
            "reasons": ["AMPM_ASSUMED"]
        }
        """.trimIndent()
        
        val extraction = Extraction.fromJson(json)
        
        assertEquals("CREATE", extraction.action)
        assertNull(extraction.type)      // Should be Kotlin null, not "null"
        assertNull(extraction.course)    // Should be Kotlin null, not "null"
        assertNull(extraction.title)     // Should be Kotlin null, not "null"
        assertNull(extraction.dueDate)   // Should be Kotlin null, not "null"
        assertNull(extraction.dueTime)   // Should be Kotlin null, not "null"
        assertEquals(true, extraction.needsConfirmation)
        assertEquals(listOf("AMPM_ASSUMED"), extraction.reasons)
    }

    @Test
    fun `fromJson handles present values correctly`() {
        val json = """
        {
            "action": "UPDATE",
            "type": "ASSIGNMENT",
            "course": "DB",
            "title": "Test assignment",
            "dueDate": "2026-11-29",
            "dueTime": "17:00",
            "needsConfirmation": false,
            "reasons": []
        }
        """.trimIndent()
        
        val extraction = Extraction.fromJson(json)
        
        assertEquals("UPDATE", extraction.action)
        assertEquals("ASSIGNMENT", extraction.type)
        assertEquals("DB", extraction.course)
        assertEquals("Test assignment", extraction.title)
        assertEquals("2026-11-29", extraction.dueDate)
        assertEquals("17:00", extraction.dueTime)
        assertEquals(false, extraction.needsConfirmation)
        assertEquals(emptyList(), extraction.reasons)
    }

    @Test
    fun `fromJson handles missing fields with defaults`() {
        val json = """
        {
            "action": "NONE"
        }
        """.trimIndent()
        
        val extraction = Extraction.fromJson(json)
        
        assertEquals("NONE", extraction.action)
        assertNull(extraction.type)
        assertNull(extraction.course)
        assertNull(extraction.title)
        assertNull(extraction.dueDate)
        assertNull(extraction.dueTime)
        assertEquals(false, extraction.needsConfirmation)
        assertEquals(emptyList(), extraction.reasons)
    }
}

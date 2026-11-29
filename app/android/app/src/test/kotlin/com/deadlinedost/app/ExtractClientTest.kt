package com.deadlinedost.app

import com.deadlinedost.app.net.ExtractClient
import kotlin.test.Test
import kotlin.test.assertEquals

class ExtractClientTest {
    
    private val client = ExtractClient("http://test", "test")
    
    @Test
    fun `sanitizeText replaces phone numbers`() {
        val input = "Call +92-300-1234567 or 03001234567; other 123456789012"
        val result = client.sanitizeText(input)
        assertEquals("Call [number] or [number]; other [number]", result)
    }
}

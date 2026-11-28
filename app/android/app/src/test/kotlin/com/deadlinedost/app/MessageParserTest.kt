package com.deadlinedost.app.capture

import org.junit.Assert.*
import org.junit.Test

class MessageParserTest {

    // ---- cleanGroupName tests ----

    @Test
    fun `cleanGroupName removes trailing message count`() {
        assertEquals("CS101 Group", MessageParser.cleanGroupName("CS101 Group (5 messages)"))
    }

    @Test
    fun `cleanGroupName removes trailing new message count`() {
        assertEquals("DB Lab", MessageParser.cleanGroupName("DB Lab (3 new messages)"))
    }

    @Test
    fun `cleanGroupName case insensitive message suffix`() {
        assertEquals("OOP", MessageParser.cleanGroupName("OOP (1 Message)"))
    }

    @Test
    fun `cleanGroupName trims whitespace`() {
        assertEquals("CS101 Group", MessageParser.cleanGroupName("  CS101 Group  "))
    }

    @Test
    fun `cleanGroupName no suffix unchanged`() {
        assertEquals("My Group", MessageParser.cleanGroupName("My Group"))
    }

    @Test
    fun `cleanGroupName removes singular message`() {
        assertEquals("Test", MessageParser.cleanGroupName("Test (1 message)"))
    }

    @Test
    fun `cleanGroupName large count`() {
        assertEquals("Group", MessageParser.cleanGroupName("Group (999 new messages)"))
    }

    // ---- groupKey tests ----

    @Test
    fun `groupKey is lowercased and trimmed`() {
        assertEquals("cs101 group", MessageParser.groupKey("CS101 Group"))
    }

    @Test
    fun `groupKey trims spaces`() {
        assertEquals("my group", MessageParser.groupKey("  My Group  "))
    }

    // ---- normaliseText tests ----

    @Test
    fun `normaliseText collapses whitespace`() {
        assertEquals("hello world test", MessageParser.normaliseText("  Hello   World   Test  "))
    }

    @Test
    fun `normaliseText lowercases`() {
        assertEquals("assignment kal", MessageParser.normaliseText("Assignment KAL"))
    }

    @Test
    fun `normaliseText tabs and newlines`() {
        assertEquals("a b c", MessageParser.normaliseText("A\tB\nC"))
    }

    // ---- dedupeKey tests ----

    @Test
    fun `dedupeKey is consistent SHA-256 hex`() {
        val key1 = MessageParser.dedupeKey("group1", "sender1", 1000L, "hello")
        val key2 = MessageParser.dedupeKey("group1", "sender1", 1000L, "hello")
        assertEquals(key1, key2)
        assertEquals(64, key1.length) // SHA-256 is 64 hex chars
        assertTrue(key1.matches(Regex("[0-9a-f]+")))
    }

    @Test
    fun `dedupeKey differs for different input`() {
        val key1 = MessageParser.dedupeKey("group1", "sender1", 1000L, "hello")
        val key2 = MessageParser.dedupeKey("group1", "sender1", 1000L, "world")
        assertNotEquals(key1, key2)
    }

    @Test
    fun `dedupeKey differs for different timestamp`() {
        val key1 = MessageParser.dedupeKey("group1", "sender1", 1000L, "hello")
        val key2 = MessageParser.dedupeKey("group1", "sender1", 2000L, "hello")
        assertNotEquals(key1, key2)
    }

    @Test
    fun `dedupeKey differs for different sender`() {
        val key1 = MessageParser.dedupeKey("group1", "sender1", 1000L, "hello")
        val key2 = MessageParser.dedupeKey("group1", "sender2", 1000L, "hello")
        assertNotEquals(key1, key2)
    }

    @Test
    fun `dedupeKey differs for different group`() {
        val key1 = MessageParser.dedupeKey("group1", "sender1", 1000L, "hello")
        val key2 = MessageParser.dedupeKey("group2", "sender1", 1000L, "hello")
        assertNotEquals(key1, key2)
    }
}

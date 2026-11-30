package com.deadlinedost.app.capture

import org.junit.Assert.*
import org.junit.Test

class KeywordFilterTest {

    // ---- Positive matches ----

    @Test
    fun `matches assignment keyword`() {
        assertTrue(KeywordFilter.matches("DB assignment kal 5 baje tak"))
    }

    @Test
    fun `matches quiz keyword`() {
        assertTrue(KeywordFilter.matches("Quiz tomorrow at 10"))
    }

    @Test
    fun `matches exam keyword`() {
        assertTrue(KeywordFilter.matches("Final exam on Monday"))
    }

    @Test
    fun `matches test announced with weekday only`() {
        assertTrue(KeywordFilter.matches("Data Structures test Monday"))
    }

    @Test
    fun `matches assessment announced with tomorrow only`() {
        assertTrue(KeywordFilter.matches("Biology assessment tomorrow"))
    }

    @Test
    fun `matches deadline keyword`() {
        assertTrue(KeywordFilter.matches("Deadline is extended"))
    }

    @Test
    fun `matches submit keyword`() {
        assertTrue(KeywordFilter.matches("Submit by Friday"))
    }

    @Test
    fun `matches submission keyword`() {
        assertTrue(KeywordFilter.matches("Last date for submission"))
    }

    @Test
    fun `matches cancel keyword`() {
        assertTrue(KeywordFilter.matches("Class cancel ho gayi"))
    }

    @Test
    fun `matches kal keyword`() {
        assertTrue(KeywordFilter.matches("kal karein ge"))
    }

    @Test
    fun `matches aaj keyword`() {
        assertTrue(KeywordFilter.matches("Aaj submit karna hai"))
    }

    @Test
    fun `matches parson keyword`() {
        assertTrue(KeywordFilter.matches("Parson tak karna hai"))
    }

    @Test
    fun `matches tak keyword`() {
        assertTrue(KeywordFilter.matches("5 baje tak"))
    }

    @Test
    fun `matches jama keyword`() {
        assertTrue(KeywordFilter.matches("Jama karna hai"))
    }

    @Test
    fun `matches postpone keyword`() {
        assertTrue(KeywordFilter.matches("Quiz postpone ho gaya"))
    }

    @Test
    fun `matches extend keyword`() {
        assertTrue(KeywordFilter.matches("Deadline extend ho gayi"))
    }

    @Test
    fun `matches case insensitive`() {
        assertTrue(KeywordFilter.matches("ASSIGNMENT KAL HAI"))
    }

    @Test
    fun `matches with punctuation`() {
        assertTrue(KeywordFilter.matches("Assignment! Submit today."))
    }

    @Test
    fun `matches viva keyword`() {
        assertTrue(KeywordFilter.matches("Viva next week"))
    }

    @Test
    fun `matches lab keyword`() {
        assertTrue(KeywordFilter.matches("Lab report submit karo"))
    }

    @Test
    fun `matches project keyword`() {
        assertTrue(KeywordFilter.matches("Project deadline extended"))
    }

    @Test
    fun `matches presentation keyword`() {
        assertTrue(KeywordFilter.matches("Presentation kal hai"))
    }

    @Test
    fun `matches due keyword`() {
        assertTrue(KeywordFilter.matches("When is it due?"))
    }

    @Test
    fun `matches paper keyword`() {
        assertTrue(KeywordFilter.matches("Paper submit karna hai"))
    }

    @Test
    fun `matches shift keyword`() {
        assertTrue(KeywordFilter.matches("Date shift ho gayi"))
    }

    @Test
    fun `matches delay keyword`() {
        assertTrue(KeywordFilter.matches("There is a delay"))
    }

    // ---- Negative matches ----

    @Test
    fun `rejects ordinary chat`() {
        assertFalse(KeywordFilter.matches("Hey how are you doing"))
    }

    @Test
    fun `rejects greeting`() {
        assertFalse(KeywordFilter.matches("Good morning everyone"))
    }

    @Test
    fun `tak must not match take`() {
        assertFalse(KeywordFilter.matches("Can you take notes?"))
    }

    @Test
    fun `tak must not match talk`() {
        assertFalse(KeywordFilter.matches("Let's talk about it"))
    }

    @Test
    fun `tak must not match talking`() {
        assertFalse(KeywordFilter.matches("We are talking now"))
    }

    @Test
    fun `rejects random numbers`() {
        assertFalse(KeywordFilter.matches("1234567890"))
    }

    @Test
    fun `rejects empty string`() {
        assertFalse(KeywordFilter.matches(""))
    }

    @Test
    fun `rejects unrelated urdu`() {
        assertFalse(KeywordFilter.matches("Chai peene chalein?"))
    }
}

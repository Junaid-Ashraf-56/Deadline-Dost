package com.deadlinedost.app.work

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxRetryPolicyTest {
    @Test
    fun `temporary failures retry until the final configured attempt`() {
        assertTrue(InboxRetryPolicy.shouldRetry(0))
        assertTrue(InboxRetryPolicy.shouldRetry(InboxRetryPolicy.MAX_RETRIES - 1))
        assertFalse(InboxRetryPolicy.shouldRetry(InboxRetryPolicy.MAX_RETRIES))
    }
}

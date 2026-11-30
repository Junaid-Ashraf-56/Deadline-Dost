package com.deadlinedost.app.work

internal object InboxRetryPolicy {
    const val MAX_RETRIES = 4

    fun shouldRetry(runAttemptCount: Int): Boolean = runAttemptCount < MAX_RETRIES
}

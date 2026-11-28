package com.deadlinedost.app.capture

import java.security.MessageDigest

object MessageParser {

    private val trailingPattern = Regex("""\s*\(\d+\s+(?:new\s+)?messages?\)\s*$""", RegexOption.IGNORE_CASE)

    /**
     * Clean group name: trim and remove trailing " (N messages)" or " (N new messages)".
     */
    fun cleanGroupName(title: String): String {
        return title.trim().replace(trailingPattern, "")
    }

    /**
     * Group key: cleaned name lower-cased and trimmed.
     */
    fun groupKey(cleanedName: String): String {
        return cleanedName.trim().lowercase()
    }

    /**
     * Normalise text: trim, lower-case, collapse internal whitespace to single space.
     */
    fun normaliseText(text: String): String {
        return text.trim().lowercase().replace(Regex("""\s+"""), " ")
    }

    /**
     * Dedupe key: SHA-256 of "groupKey|sender|messageTimestamp|normalisedText" as lowercase hex.
     */
    fun dedupeKey(groupKey: String, sender: String, messageTimestamp: Long, normalisedText: String): String {
        val input = "$groupKey|$sender|$messageTimestamp|$normalisedText"
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(input.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }
    }
}

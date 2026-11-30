package com.deadlinedost.app.capture

object KeywordFilter {

    private val keywords = setOf(
        "assignment", "quiz", "exam", "paper", "test", "midterm", "final",
        "assessment", "homework", "coursework", "practical", "viva", "lab",
        "project", "presentation", "deadline", "due", "submit", "submission",
        "cancel", "extend", "postpone", "shift", "delay", "kal", "aaj",
        "parson", "tak", "jama"
    )

    /**
     * Returns true if the text contains at least one deadline-related keyword.
     * Matching is case-insensitive and whole-word only.
     * A word is a run of letters or digits.
     * "submission" also matches keyword "submit" (special case).
     */
    fun matches(text: String): Boolean {
        // Split into words: runs of alphanumeric characters
        val words = text.lowercase().split(Regex("[^a-zA-Z0-9]+")).filter { it.isNotEmpty() }
        for (word in words) {
            if (word in keywords) return true
            // "submission" matches "submit"
            if (word == "submission") return true  // already in keywords, but explicit
        }
        return false
    }
}

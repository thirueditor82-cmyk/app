package com.studybuddy.app.ai

/** Gemini sometimes wraps JSON in ```json fences; this strips them. */
object JsonText {
    fun clean(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            s = s.substringAfter('\n', s).substringBeforeLast("```").trim()
        }
        val start = s.indexOfFirst { it == '{' || it == '[' }
        val end = s.indexOfLast { it == '}' || it == ']' }
        return if (start >= 0 && end > start) s.substring(start, end + 1) else s
    }
}

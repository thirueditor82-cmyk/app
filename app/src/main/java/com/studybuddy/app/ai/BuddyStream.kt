package com.studybuddy.app.ai

import org.json.JSONObject

/**
 * Reads the ask-buddy function's stream. Each line is one of:
 *   data: {"text":"..."}   data: {"error":"busy|limit|blocked|..."}   data: [DONE]
 */
object BuddyStream {
    sealed interface Event {
        data class Text(val text: String) : Event
        data class Error(val code: String) : Event
        data object Done : Event
    }

    fun parse(line: String): Event? {
        val l = line.trim()
        if (!l.startsWith("data:")) return null
        val payload = l.removePrefix("data:").trim()
        if (payload == "[DONE]") return Event.Done
        val j = runCatching { JSONObject(payload) }.getOrNull() ?: return null
        return when {
            j.has("error") -> Event.Error(j.optString("error").ifBlank { "generic" })
            j.has("text") -> Event.Text(j.optString("text")).takeIf { it.text.isNotEmpty() }
            else -> null
        }
    }
}

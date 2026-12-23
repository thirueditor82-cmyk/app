package com.studybuddy.app.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure helpers for talking to the Gemini API directly (AI test mode). They mirror the ask-buddy
 * server function, so Buddy behaves the same in test mode. Unit-tested.
 */
object GeminiDirect {
    private val BLOCKED = setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII")

    /** One turn: role "user" or "model", and its parts (text or inlineData objects). */
    data class Turn(val role: String, val parts: List<JSONObject>)

    /** Merges repeated roles and drops a leading Buddy turn, like Gemini needs. */
    fun clean(turns: List<Turn>): List<Turn> {
        val out = mutableListOf<Turn>()
        for (t in turns) {
            if (t.parts.isEmpty()) continue
            val last = out.lastOrNull()
            if (last != null && last.role == t.role) out[out.lastIndex] = last.copy(parts = last.parts + t.parts)
            else out += t
        }
        while (out.isNotEmpty() && out.first().role != "user") out.removeAt(0)
        return out
    }

    fun requestBody(systemText: String, turns: List<Turn>, json: Boolean): String {
        val contents = JSONArray()
        clean(turns).forEach { t ->
            contents.put(JSONObject().put("role", t.role).put("parts", JSONArray().apply { t.parts.forEach { put(it) } }))
        }
        val config = JSONObject().put("temperature", if (json) 0.4 else 0.7)
        if (json) config.put("responseMimeType", "application/json")
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemText))))
            .put("contents", contents)
            .put("generationConfig", config)
            .toString()
    }

    /** Reads one SSE line from Gemini: text to show, an error code, or nothing. */
    fun parseLine(line: String): BuddyStream.Event? {
        if (!line.startsWith("data:")) return null
        val raw = line.removePrefix("data:").trim()
        if (raw.isEmpty()) return null
        val j = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (j.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty().isNotEmpty()) return BuddyStream.Event.Error("blocked")
        val cand = j.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        if (cand.optString("finishReason") in BLOCKED) return BuddyStream.Event.Error("blocked")
        val parts = cand.optJSONObject("content")?.optJSONArray("parts") ?: return null
        val text = buildString {
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (!p.optBoolean("thought") && p.has("text")) append(p.optString("text"))
            }
        }
        return if (text.isEmpty()) null else BuddyStream.Event.Text(text)
    }

    /** Gemini HTTP error → the short code the app shows a friendly message for. */
    fun errorCode(status: Int, body: String): String = when {
        status == 400 && ("API_KEY_INVALID" in body || "API key not valid" in body) -> "bad_key"
        status == 401 || status == 403 -> "bad_key"
        status == 404 -> "bad_model"
        status == 400 && ("not supported" in body || "is not found" in body) -> "bad_model"
        status == 429 -> "busy"
        status >= 500 -> "busy"
        else -> "generic"
    }
}

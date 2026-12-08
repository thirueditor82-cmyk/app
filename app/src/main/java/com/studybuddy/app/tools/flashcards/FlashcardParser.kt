package com.studybuddy.app.tools.flashcards

import com.studybuddy.app.ai.JsonText
import org.json.JSONArray
import org.json.JSONObject

data class ParsedDeck(val title: String, val cards: List<Pair<String, String>>)

object FlashcardParser {
    fun parse(raw: String, fallbackTitle: String): ParsedDeck {
        val clean = JsonText.clean(raw)
        val obj = if (clean.trimStart().startsWith("[")) JSONObject().put("cards", JSONArray(clean)) else JSONObject(clean)
        val arr = obj.optJSONArray("cards") ?: JSONArray()
        val cards = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val f = o.optString("front").trim()
            val b = o.optString("back").trim()
            if (f.isEmpty() || b.isEmpty()) null else f to b
        }
        val title = obj.optString("title").trim().ifEmpty { fallbackTitle }
        return ParsedDeck(title.take(60), cards)
    }

    fun prompt(source: String, fromNotes: Boolean, count: Int = 12): String {
        val what = if (fromNotes) "these notes:\n\"\"\"\n$source\n\"\"\"" else "the topic \"$source\""
        return "Make $count study flashcards from $what\n" +
            "Each card has a short question or term on the front and a clear, short answer (max 2 sentences) on the back. " +
            "Use the same language as the source. Return ONLY JSON: " +
            "{\"title\":\"short deck title\",\"cards\":[{\"front\":\"...\",\"back\":\"...\"}]}"
    }
}

package com.studybuddy.app.tools.quiz

import com.studybuddy.app.ai.JsonText
import org.json.JSONArray
import org.json.JSONObject

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String,
)

/** Parses Gemini's quiz JSON; skips any malformed question rather than failing the whole quiz. */
object QuizParser {
    fun parse(raw: String): List<QuizQuestion> {
        val clean = JsonText.clean(raw)
        val array: JSONArray = if (clean.trimStart().startsWith("[")) JSONArray(clean)
        else JSONObject(clean).optJSONArray("questions") ?: JSONArray()
        val out = mutableListOf<QuizQuestion>()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val q = o.optString("question").trim()
            val optsJson = o.optJSONArray("options") ?: continue
            val opts = (0 until optsJson.length()).map { optsJson.optString(it).trim() }.filter { it.isNotEmpty() }
            val answer = o.optInt("answerIndex", -1)
            if (q.isEmpty() || opts.size < 2 || answer !in opts.indices) continue
            out += QuizQuestion(q, opts, answer, o.optString("explanation").trim())
        }
        return out
    }

    fun prompt(topic: String, level: String, count: Int) =
        "Create a multiple-choice quiz with exactly $count questions about \"$topic\" for a learner at $level difficulty. " +
            "Each question has 4 options and exactly one correct answer. Vary the questions (facts, understanding, application). " +
            "Write the quiz in the same language as the topic text. " +
            "Return ONLY JSON in this shape: {\"questions\":[{\"question\":\"...\",\"options\":[\"...\",\"...\",\"...\",\"...\"]," +
            "\"answerIndex\":0,\"explanation\":\"one or two friendly sentences explaining the right answer\"}]}"
}

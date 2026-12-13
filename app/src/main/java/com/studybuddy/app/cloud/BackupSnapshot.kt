package com.studybuddy.app.cloud

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * The cloud backup, in the same JSON format as the Windows app (desktop/src/shared/backup.mjs),
 * so a backup from a phone can be restored on a computer and the other way round.
 *
 * In: profile, settings, chats, flashcards, exams, study plan, quiz count.
 * Never in: app-usage data, Focus Guard settings and limits, study time, the PIN, attachments.
 */
data class BackupData(
    val name: String = "",
    val level: String = "",
    val language: String = "en",
    val theme: String = "system",
    val dailyGoalMinutes: Int = 60,
    val conversations: List<Conversation> = emptyList(),
    val decks: List<Deck> = emptyList(),
    val exams: List<Exam> = emptyList(),
    val plan: List<PlanItem> = emptyList(),
    val quizzesDone: Int = 0,
) {
    data class Message(val fromUser: Boolean, val text: String)
    data class Conversation(val title: String, val updatedAt: Long, val messages: List<Message>)
    data class Card(val front: String, val back: String, val known: Boolean)
    data class Deck(val title: String, val cards: List<Card>)
    data class Exam(val subject: String, val date: String)
    data class PlanItem(val date: String, val subject: String, val task: String, val minutes: Int, val done: Boolean)
}

object BackupSnapshot {
    const val VERSION = 1
    private const val MAX_TEXT = 60_000
    private val DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val LANGUAGES = setOf("en", "es", "hi", "ta")
    private val THEMES = setOf("light", "dark", "system")

    private fun String.clip(max: Int = MAX_TEXT) = take(max)

    fun toJson(d: BackupData, app: String = "android", now: Instant = Instant.now()): JSONObject = JSONObject().apply {
        put("version", VERSION)
        put("app", app)
        put("savedAt", now.toString())
        put("profile", JSONObject().put("name", d.name.clip(40)).put("level", d.level.clip(40)))
        put("settings", JSONObject().put("language", d.language).put("theme", d.theme).put("dailyGoalMin", d.dailyGoalMinutes.coerceIn(5, 600)))
        put("conversations", JSONArray().apply {
            d.conversations.filter { c -> c.messages.any { it.text.isNotBlank() } }.forEach { c ->
                put(JSONObject().put("title", c.title.clip(200)).put("updatedAt", c.updatedAt).put("messages", JSONArray().apply {
                    c.messages.filter { it.text.isNotBlank() }.forEach { put(JSONObject().put("user", it.fromUser).put("text", it.text.clip())) }
                }))
            }
        })
        put("decks", JSONArray().apply {
            d.decks.forEach { k ->
                put(JSONObject().put("title", k.title.clip(200)).put("cards", JSONArray().apply {
                    k.cards.forEach { put(JSONObject().put("front", it.front.clip(2000)).put("back", it.back.clip(4000)).put("known", it.known)) }
                }))
            }
        })
        put("exams", JSONArray().apply { d.exams.filter { DATE.matches(it.date) }.forEach { put(JSONObject().put("subject", it.subject.clip(100)).put("date", it.date)) } })
        put("plan", JSONArray().apply {
            d.plan.filter { DATE.matches(it.date) }.forEach {
                put(JSONObject().put("date", it.date).put("subject", it.subject.clip(100)).put("task", it.task.clip(500))
                    .put("minutes", it.minutes.coerceIn(1, 1440)).put("done", it.done))
            }
        })
        put("quizzesDone", d.quizzesDone.coerceAtLeast(0))
    }

    /** Reads (and cleans) a backup. Throws IllegalArgumentException for an unknown format. */
    fun fromJson(j: JSONObject): BackupData {
        require(j.optInt("version") == VERSION) { "bad_backup" }
        val profile = j.optJSONObject("profile") ?: JSONObject()
        val settings = j.optJSONObject("settings") ?: JSONObject()
        fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
        return BackupData(
            name = profile.optString("name").clip(40),
            level = profile.optString("level").clip(40),
            language = settings.optString("language").takeIf { it in LANGUAGES } ?: "en",
            theme = settings.optString("theme").takeIf { it in THEMES } ?: "system",
            dailyGoalMinutes = settings.optInt("dailyGoalMin", 60).coerceIn(5, 600),
            conversations = j.optJSONArray("conversations").objects().map { c ->
                BackupData.Conversation(
                    c.optString("title").clip(200), c.optLong("updatedAt", System.currentTimeMillis()),
                    c.optJSONArray("messages").objects().map { BackupData.Message(it.optBoolean("user"), it.optString("text").clip()) }.filter { it.text.isNotBlank() },
                )
            }.filter { it.messages.isNotEmpty() },
            decks = j.optJSONArray("decks").objects().map { k ->
                BackupData.Deck(k.optString("title").clip(200), k.optJSONArray("cards").objects().map {
                    BackupData.Card(it.optString("front").clip(2000), it.optString("back").clip(4000), it.optBoolean("known"))
                })
            },
            exams = j.optJSONArray("exams").objects().map { BackupData.Exam(it.optString("subject").clip(100), it.optString("date")) }.filter { DATE.matches(it.date) },
            plan = j.optJSONArray("plan").objects().map {
                BackupData.PlanItem(it.optString("date"), it.optString("subject").clip(100), it.optString("task").clip(500), it.optInt("minutes", 30).coerceIn(1, 1440), it.optBoolean("done"))
            }.filter { DATE.matches(it.date) },
            quizzesDone = j.optInt("quizzesDone").coerceAtLeast(0),
        )
    }
}

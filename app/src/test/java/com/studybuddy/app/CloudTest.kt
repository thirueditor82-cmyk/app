package com.studybuddy.app

import com.studybuddy.app.ai.BuddyStream
import com.studybuddy.app.cloud.BackupData
import com.studybuddy.app.cloud.BackupSnapshot
import com.studybuddy.app.cloud.CloudAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CloudTest {
    private val sample = BackupData(
        name = "Asha", level = "Creator", language = "ta", theme = "dark", dailyGoalMinutes = 90,
        conversations = listOf(
            BackupData.Conversation("Cells", 5, listOf(BackupData.Message(true, "What is a cell?"), BackupData.Message(false, "The smallest unit of life."))),
            BackupData.Conversation("Empty", 6, listOf(BackupData.Message(true, "   "))),
        ),
        decks = listOf(BackupData.Deck("Biology", listOf(BackupData.Card("Nucleus", "Control centre", true)))),
        exams = listOf(BackupData.Exam("Maths", "2027-01-10"), BackupData.Exam("Bad", "tomorrow")),
        plan = listOf(BackupData.PlanItem("2027-01-01", "Maths", "Revise", 40, false)),
        quizzesDone = 3,
    )

    @Test fun snapshotRoundTripsAndDropsBadRows() {
        val json = BackupSnapshot.toJson(sample, now = Instant.parse("2026-12-13T10:00:00Z"))
        assertEquals(1, json.getInt("version"))
        assertEquals("android", json.getString("app"))
        val back = BackupSnapshot.fromJson(JSONObject(json.toString()))
        assertEquals(1, back.conversations.size)
        assertEquals(listOf(true, false), back.conversations[0].messages.map { it.fromUser })
        assertEquals(listOf("2027-01-10"), back.exams.map { it.date })
        assertTrue(back.decks[0].cards[0].known)
        assertEquals("ta", back.language)
        assertEquals(90, back.dailyGoalMinutes)
    }

    @Test fun snapshotHasNoUsageData() {
        val text = BackupSnapshot.toJson(sample).toString()
        for (banned in listOf("usage", "limit", "studySeconds", "pin", "focus", "packageName")) {
            assertFalse(banned, text.contains(banned, ignoreCase = true))
        }
    }

    /** A backup written by the Windows app (desktop/src/shared/backup.mjs) must restore on Android. */
    @Test fun readsWindowsBackup() {
        val windows = """{"version":1,"app":"windows","savedAt":"2026-12-13T10:00:00.000Z",
            "profile":{"name":"Ravi","level":"Class 8"},"settings":{"language":"xx","theme":"light","dailyGoalMin":60},
            "conversations":[{"title":"Hi","updatedAt":1765620000000,"messages":[{"user":true,"text":"hello"},{"user":false,"text":"Hi!"}]}],
            "decks":[],"exams":[{"subject":"Science","date":"2027-02-01"}],
            "plan":[{"date":"2027-01-02","subject":"Science","task":"Read","minutes":30,"done":true}],"quizzesDone":2}"""
        val b = BackupSnapshot.fromJson(JSONObject(windows))
        assertEquals("Ravi", b.name)
        assertEquals("en", b.language) // unknown language falls back to English
        assertEquals("light", b.theme)
        assertTrue(b.plan[0].done)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnknownVersion() { BackupSnapshot.fromJson(JSONObject("""{"version":2}""")) }

    @Test fun parsesBuddyStream() {
        assertEquals(BuddyStream.Event.Text("Hi "), BuddyStream.parse("""data: {"text":"Hi "}"""))
        assertEquals(BuddyStream.Event.Error("limit"), BuddyStream.parse("""data: {"error":"limit"}"""))
        assertEquals(BuddyStream.Event.Done, BuddyStream.parse("data: [DONE]"))
        assertNull(BuddyStream.parse(""))
        assertNull(BuddyStream.parse(": keep-alive"))
    }

    @Test fun emailCheck() {
        assertTrue(CloudAuth.validEmail("asha@example.com"))
        assertFalse(CloudAuth.validEmail("asha@example"))
        assertFalse(CloudAuth.validEmail("a b@example.com"))
    }
}

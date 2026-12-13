package com.studybuddy.app.cloud

import android.content.Context
import com.studybuddy.app.core.data.db.ExamEntity
import com.studybuddy.app.core.di.ApplicationScope
import com.studybuddy.app.core.data.db.FlashcardDao
import com.studybuddy.app.core.data.db.PlannerDao
import com.studybuddy.app.tools.planner.PlanGenerator
import com.studybuddy.app.tools.planner.PlanTasks
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Claude on the phone: Study Buddy as a "custom connector" in Claude (claude.ai and the Claude
 * apps), through the claude-connector function on Supabase.
 * • Connecting makes a private link for this account; the learner adds it in Claude.
 * • Claude reads the account's latest backup (never the chats with Buddy).
 * • Changes Claude makes wait on the server; [sync] adds them here when the app is opened.
 */
@Singleton
class ClaudeConnector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: CloudAuth,
    private val backups: BackupRepository,
    private val planner: PlannerDao,
    private val flashcards: FlashcardDao,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val prefs = context.getSharedPreferences("claude_connector", Context.MODE_PRIVATE)
    private val _link = MutableStateFlow(prefs.getString("url", null))
    /** The connector link to paste into Claude, or null when not connected on this phone. */
    val link: StateFlow<String?> = _link.asStateFlow()
    private val lock = Mutex()

    private fun setLink(url: String?) {
        if (url == null) prefs.edit().remove("url").apply() else prefs.edit().putString("url", url).apply()
        _link.value = url
    }

    private suspend fun token(): String {
        if (!auth.account.value.signedIn) throw CloudException("signed_out")
        return auth.accessToken(guest = false)
    }

    /** Makes a new private link (an old one stops working) and backs up so Claude has data. */
    suspend fun connect(): String {
        val r = SupabaseHttp.send("/rest/v1/rpc/create_claude_link", "POST", "{}", token())
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        val secret = r.body.trim().removeSurrounding("\"")
        val url = "${SupabaseConfig.url}/functions/v1/claude-connector/$secret"
        setLink(url)
        runCatching { backups.backupNow() }
        return url
    }

    /** Turns the link off for good (Claude can no longer read or change anything). */
    suspend fun disconnect() {
        val r = SupabaseHttp.send("/rest/v1/claude_links?user_id=eq.${auth.userId}", "DELETE", token = token())
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        setLink(null)
    }

    /** Forgets the link on this phone only (sign out, "Delete all my data"). */
    fun forgetLocal() = setLink(null)

    /**
     * Adds Claude's waiting changes to Study Buddy, then backs up so Claude sees the result.
     * Returns how many changes were added. Quiet: failures just wait for the next time.
     */
    suspend fun sync(): Int = lock.withLock {
        if (link.value == null || !auth.account.value.signedIn) return@withLock 0
        val applied = runCatching {
            val token = token()
            val r = SupabaseHttp.send("/rest/v1/claude_inbox?select=id,action,args&order=id", token = token)
            if (!r.ok) return@runCatching 0
            val rows = JSONArray(r.body)
            if (rows.length() == 0) return@runCatching 0
            val ids = mutableListOf<Long>()
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                runCatching { apply(row.getString("action"), row.optJSONObject("args") ?: JSONObject()) }
                ids += row.getLong("id")
            }
            SupabaseHttp.send("/rest/v1/claude_inbox?id=in.(${ids.joinToString(",")})", "DELETE", token = token)
            ids.size
        }.getOrDefault(0)
        if (applied > 0 || System.currentTimeMillis() - backups.prefs.value.lastBackupAt > 10 * 60_000L) {
            runCatching { backups.backupNow() }
        }
        applied
    }

    /** The app went to the background: back up (at most every 2 minutes) so Claude sees today's work. */
    fun onAppHidden() {
        if (link.value == null || !auth.account.value.signedIn) return
        if (System.currentTimeMillis() - backups.prefs.value.lastBackupAt < 2 * 60_000L) return
        scope.launch { runCatching { backups.backupNow() } }
    }

    /** One change from Claude (see supabase/functions/claude-connector/logic.ts). */
    private suspend fun apply(action: String, a: JSONObject) {
        when (action) {
            "add_exam" -> {
                val subject = a.optString("subject").trim().take(60)
                val date = a.optString("date")
                runCatching { LocalDate.parse(date) }.getOrNull() ?: return
                if (subject.isEmpty()) return
                if (planner.examsOnce().none { it.subject.equals(subject, true) && it.date == date }) {
                    planner.insertExam(ExamEntity(subject = subject, date = date))
                }
            }
            "remove_exam" -> planner.deleteExamsBySubject(a.optString("subject").trim(), a.optString("date").ifBlank { null })
            "mark_task_done" -> planner.setDoneBySubject(a.optString("date"), a.optString("subject").trim(), a.optBoolean("done", true))
            "make_timetable" -> {
                val minutes = a.optInt("minutes_per_day", 120).coerceIn(15, 600)
                val exams = planner.examsOnce().mapNotNull { e -> runCatching { PlanGenerator.Exam(e.subject, LocalDate.parse(e.date)) }.getOrNull() }
                planner.replacePlan(PlanGenerator.generate(exams, LocalDate.now(), minutes) { days -> PlanTasks.label(context, days) })
            }
            "create_flashcard_deck" -> {
                val title = a.optString("title").trim().take(60)
                val cards = a.optJSONArray("cards") ?: JSONArray()
                val pairs = (0 until cards.length()).mapNotNull { i ->
                    val c = cards.optJSONObject(i) ?: return@mapNotNull null
                    val front = c.optString("front").trim(); val back = c.optString("back").trim()
                    if (front.isEmpty() || back.isEmpty()) null else front.take(300) to back.take(600)
                }.take(100)
                if (title.isNotEmpty() && pairs.isNotEmpty()) flashcards.createDeck(title, pairs)
            }
        }
    }
}

package com.studybuddy.app.cloud

import android.content.Context
import com.studybuddy.app.core.data.db.BackupDao
import com.studybuddy.app.core.data.db.ConversationEntity
import com.studybuddy.app.core.data.db.ExamEntity
import com.studybuddy.app.core.data.db.FlashcardDeckEntity
import com.studybuddy.app.core.data.db.FlashcardEntity
import com.studybuddy.app.core.data.db.MessageEntity
import com.studybuddy.app.core.data.db.PlanItemEntity
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.settings.Languages
import com.studybuddy.app.ui.theme.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** A backup stored in the account. */
data class CloudBackup(val data: BackupData, val updatedAt: Instant)

/** Backup preferences on this phone. */
data class BackupPrefs(val autoBackup: Boolean = true, val lastBackupAt: Long = 0)

/**
 * Cloud backup: saves a snapshot of the study data to the signed-in account's row in the
 * "backups" table (Supabase PostgREST), restores it, or deletes it. Row-level security on the
 * server makes sure an account can only see its own backup.
 */
@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: CloudAuth,
    private val dao: BackupDao,
    private val settings: SettingsRepository,
) {
    private val store = context.getSharedPreferences("cloud_backup", Context.MODE_PRIVATE)
    private val _prefs = MutableStateFlow(readPrefs())
    val prefs: StateFlow<BackupPrefs> = _prefs.asStateFlow()

    private fun readPrefs() = BackupPrefs(store.getBoolean("auto", true), store.getLong("last", 0))

    fun setAutoBackup(on: Boolean) {
        store.edit().putBoolean("auto", on).apply(); _prefs.value = readPrefs()
        BackupScheduler.sync(context, auth.account.value.signedIn && on)
    }

    private fun setLastBackup(time: Long) { store.edit().putLong("last", time).apply(); _prefs.value = readPrefs() }

    fun forgetLocal() { store.edit().clear().apply(); _prefs.value = readPrefs(); BackupScheduler.sync(context, false) }

    private suspend fun token(): String {
        if (!auth.account.value.signedIn) throw CloudException("signed_out")
        return auth.accessToken(guest = false)
    }

    /** Everything that goes into a backup, read from the database and settings. */
    suspend fun collect(): BackupData = withContext(Dispatchers.IO) {
        val user = settings.userNow()
        val messages = dao.messages().groupBy { it.conversationId }
        val cards = dao.cards().groupBy { it.deckId }
        BackupData(
            name = user.name, level = user.level, language = user.languageTag,
            theme = user.themeMode.name.lowercase(), dailyGoalMinutes = user.dailyGoalMinutes,
            conversations = dao.conversations().map { c ->
                BackupData.Conversation(c.title, c.updatedAt, messages[c.id].orEmpty().map { BackupData.Message(it.role == "user", it.text) })
            },
            decks = dao.decks().map { d -> BackupData.Deck(d.title, cards[d.id].orEmpty().map { BackupData.Card(it.front, it.back, it.known) }) },
            exams = dao.exams().map { BackupData.Exam(it.subject, it.date) },
            plan = dao.plan().map { BackupData.PlanItem(it.date, it.subject, it.task, it.minutes, it.done) },
            quizzesDone = dao.quizCount(),
        )
    }

    suspend fun backupNow() {
        val token = token()
        val row = JSONObject()
            .put("user_id", auth.userId)
            .put("data", BackupSnapshot.toJson(collect()))
            .put("device", "android")
            .put("updated_at", Instant.now().toString())
        val r = SupabaseHttp.send("/rest/v1/backups", "POST", row.toString(), token, mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        setLastBackup(System.currentTimeMillis())
    }

    /** The account's backup, or null when it has none. */
    suspend fun fetch(): CloudBackup? {
        val r = SupabaseHttp.send("/rest/v1/backups?select=data,updated_at", token = token())
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        val rows = JSONArray(r.body)
        if (rows.length() == 0) return null
        val row = rows.getJSONObject(0)
        return CloudBackup(BackupSnapshot.fromJson(row.getJSONObject("data")), runCatching { Instant.parse(row.getString("updated_at")) }
            .getOrElse { java.time.OffsetDateTime.parse(row.getString("updated_at")).toInstant() })
    }

    suspend fun delete() {
        val r = SupabaseHttp.send("/rest/v1/backups?user_id=eq.${auth.userId}", "DELETE", token = token())
        if (!r.ok) throw CloudException("http_${r.status}", r.status)
        setLastBackup(0)
    }

    /** Replaces chats, flashcards, exams and plan with the backup; keeps usage and Focus Guard data. */
    suspend fun restore(b: BackupData) = withContext(Dispatchers.IO) {
        dao.replaceStudyData(
            conversations = b.conversations.map { c ->
                val start = c.updatedAt - c.messages.size
                ConversationEntity(title = c.title.ifBlank { "Chat" }, createdAt = start, updatedAt = c.updatedAt) to
                    c.messages.mapIndexed { i, m -> MessageEntity(conversationId = 0, role = if (m.fromUser) "user" else "model", text = m.text, createdAt = start + i) }
            },
            decks = b.decks.map { d ->
                FlashcardDeckEntity(title = d.title, createdAt = System.currentTimeMillis()) to d.cards.map { FlashcardEntity(deckId = 0, front = it.front, back = it.back, known = it.known) }
            },
            exams = b.exams.map { ExamEntity(subject = it.subject, date = it.date) },
            plan = b.plan.map { PlanItemEntity(date = it.date, subject = it.subject, task = it.task, minutes = it.minutes, done = it.done) },
        )
        if (b.name.isNotBlank()) settings.setProfile(b.name, b.level)
        settings.setDailyGoal(b.dailyGoalMinutes)
        settings.setTheme(ThemeMode.valueOf(b.theme.uppercase()))
        settings.setLanguage(b.language)
        withContext(Dispatchers.Main) { Languages.apply(b.language) }
    }

    /** Daily automatic backup (BackupWorker). */
    suspend fun autoBackupIfDue(): Boolean {
        val p = prefs.value
        if (!SupabaseConfig.isConfigured || !auth.account.value.signedIn || !p.autoBackup) return true
        if (System.currentTimeMillis() - p.lastBackupAt < 20 * 3600_000L) return true
        return runCatching { backupNow() }.isSuccess
    }
}

package com.studybuddy.app.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun conversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    fun conversation(id: Long): Flow<ConversationEntity?>

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY createdAt, id")
    fun messages(id: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY createdAt, id")
    suspend fun messagesOnce(id: Long): List<MessageEntity>

    @Insert
    suspend fun insertConversation(c: ConversationEntity): Long

    @Insert
    suspend fun insertMessage(m: MessageEntity): Long

    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun rename(id: Long, title: String)

    @Query("UPDATE conversations SET updatedAt = :time WHERE id = :id")
    suspend fun touch(id: Long, time: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
abstract class FlashcardDao {
    @Query("SELECT * FROM flashcard_decks ORDER BY createdAt DESC")
    abstract fun decks(): Flow<List<FlashcardDeckEntity>>

    @Query("SELECT * FROM flashcards WHERE deckId = :deckId ORDER BY id")
    abstract fun cards(deckId: Long): Flow<List<FlashcardEntity>>

    @Query("SELECT deckId AS deckId, COUNT(*) AS total, SUM(CASE WHEN known THEN 1 ELSE 0 END) AS known FROM flashcards GROUP BY deckId")
    abstract fun deckCounts(): Flow<List<DeckCount>>

    @Insert
    abstract suspend fun insertDeck(deck: FlashcardDeckEntity): Long

    @Insert
    abstract suspend fun insertCards(cards: List<FlashcardEntity>)

    @Query("UPDATE flashcards SET known = :known WHERE id = :id")
    abstract suspend fun setKnown(id: Long, known: Boolean)

    @Query("UPDATE flashcards SET known = 0 WHERE deckId = :deckId")
    abstract suspend fun resetDeck(deckId: Long)

    @Query("DELETE FROM flashcard_decks WHERE id = :deckId")
    abstract suspend fun deleteDeck(deckId: Long)

    @Transaction
    open suspend fun createDeck(title: String, cards: List<Pair<String, String>>): Long {
        val id = insertDeck(FlashcardDeckEntity(title = title, createdAt = System.currentTimeMillis()))
        insertCards(cards.map { FlashcardEntity(deckId = id, front = it.first, back = it.second) })
        return id
    }
}

data class DeckCount(val deckId: Long, val total: Int, val known: Int)

@Dao
interface QuizDao {
    @Insert
    suspend fun insert(result: QuizResultEntity)

    @Query("SELECT * FROM quiz_results ORDER BY takenAt DESC LIMIT 20")
    fun recent(): Flow<List<QuizResultEntity>>
}

@Dao
abstract class PlannerDao {
    @Query("SELECT * FROM exams ORDER BY date")
    abstract fun exams(): Flow<List<ExamEntity>>

    @Insert
    abstract suspend fun insertExam(exam: ExamEntity)

    @Query("DELETE FROM exams WHERE id = :id")
    abstract suspend fun deleteExam(id: Long)

    @Query("SELECT * FROM exams ORDER BY date")
    abstract suspend fun examsOnce(): List<ExamEntity>

    /** Used for changes from Claude, which knows exams by subject (and maybe date), not by id. */
    @Query("DELETE FROM exams WHERE subject = :subject COLLATE NOCASE AND (:date IS NULL OR date = :date)")
    abstract suspend fun deleteExamsBySubject(subject: String, date: String?)

    @Query("UPDATE plan_items SET done = :done WHERE date = :date AND subject = :subject COLLATE NOCASE")
    abstract suspend fun setDoneBySubject(date: String, subject: String, done: Boolean)

    @Query("SELECT * FROM plan_items ORDER BY date, id")
    abstract fun planItems(): Flow<List<PlanItemEntity>>

    @Query("SELECT * FROM plan_items WHERE date = :date ORDER BY id")
    abstract suspend fun itemsFor(date: String): List<PlanItemEntity>

    @Query("DELETE FROM plan_items")
    abstract suspend fun clearPlan()

    @Insert
    abstract suspend fun insertItems(items: List<PlanItemEntity>)

    @Query("UPDATE plan_items SET done = :done WHERE id = :id")
    abstract suspend fun setDone(id: Long, done: Boolean)

    @Transaction
    open suspend fun replacePlan(items: List<PlanItemEntity>) {
        clearPlan()
        insertItems(items)
    }
}

@Dao
abstract class StudyDao {
    @Query("SELECT * FROM study_days ORDER BY date DESC")
    abstract fun all(): Flow<List<StudyDayEntity>>

    @Query("SELECT * FROM study_days ORDER BY date DESC")
    abstract suspend fun allOnce(): List<StudyDayEntity>

    @Query("SELECT * FROM study_days WHERE date = :date")
    abstract suspend fun day(date: String): StudyDayEntity?

    @Upsert
    abstract suspend fun upsert(day: StudyDayEntity)

    @Transaction
    open suspend fun addMinutes(date: String, minutes: Int) {
        if (minutes <= 0) return
        val current = day(date)?.minutes ?: 0
        upsert(StudyDayEntity(date, current + minutes))
    }
}

@Dao
interface AppLimitDao {
    @Query("SELECT * FROM app_limits ORDER BY label")
    fun limits(): Flow<List<AppLimitEntity>>

    @Query("SELECT * FROM app_limits")
    suspend fun limitsOnce(): List<AppLimitEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(limit: AppLimitEntity)

    @Query("DELETE FROM app_limits WHERE packageName = :pkg")
    suspend fun delete(pkg: String)
}

/** Reads and replaces everything that goes into a cloud backup (see cloud/BackupSnapshot.kt). */
@Dao
abstract class BackupDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC") abstract suspend fun conversations(): List<ConversationEntity>
    @Query("SELECT * FROM messages ORDER BY createdAt, id") abstract suspend fun messages(): List<MessageEntity>
    @Query("SELECT * FROM flashcard_decks ORDER BY createdAt") abstract suspend fun decks(): List<FlashcardDeckEntity>
    @Query("SELECT * FROM flashcards ORDER BY id") abstract suspend fun cards(): List<FlashcardEntity>
    @Query("SELECT * FROM exams ORDER BY date") abstract suspend fun exams(): List<ExamEntity>
    @Query("SELECT * FROM plan_items ORDER BY date, id") abstract suspend fun plan(): List<PlanItemEntity>
    @Query("SELECT COUNT(*) FROM quiz_results") abstract suspend fun quizCount(): Int

    @Query("DELETE FROM messages") abstract suspend fun clearMessages()
    @Query("DELETE FROM conversations") abstract suspend fun clearConversations()
    @Query("DELETE FROM flashcards") abstract suspend fun clearCards()
    @Query("DELETE FROM flashcard_decks") abstract suspend fun clearDecks()
    @Query("DELETE FROM exams") abstract suspend fun clearExams()
    @Query("DELETE FROM plan_items") abstract suspend fun clearPlan()

    @Insert abstract suspend fun insertConversation(c: ConversationEntity): Long
    @Insert abstract suspend fun insertMessages(m: List<MessageEntity>)
    @Insert abstract suspend fun insertDeck(d: FlashcardDeckEntity): Long
    @Insert abstract suspend fun insertCards(c: List<FlashcardEntity>)
    @Insert abstract suspend fun insertExams(e: List<ExamEntity>)
    @Insert abstract suspend fun insertPlan(p: List<PlanItemEntity>)

    /** Replaces chats, flashcards, exams and plan in one go (all or nothing). */
    @Transaction
    open suspend fun replaceStudyData(
        conversations: List<Pair<ConversationEntity, List<MessageEntity>>>,
        decks: List<Pair<FlashcardDeckEntity, List<FlashcardEntity>>>,
        exams: List<ExamEntity>,
        plan: List<PlanItemEntity>,
    ) {
        clearMessages(); clearConversations(); clearCards(); clearDecks(); clearExams(); clearPlan()
        for ((c, msgs) in conversations) {
            val id = insertConversation(c)
            insertMessages(msgs.map { it.copy(conversationId = id) })
        }
        for ((d, cards) in decks) {
            val id = insertDeck(d)
            insertCards(cards.map { it.copy(deckId = id) })
        }
        insertExams(exams)
        insertPlan(plan)
    }
}

package com.studybuddy.app.core.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A chat with Buddy (one row in the history drawer). */
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** A single chat message. role is "user" or "model". */
@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(
        entity = ConversationEntity::class,
        parentColumns = ["id"], childColumns = ["conversationId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("conversationId")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String,
    val text: String,
    val createdAt: Long,
    val attachmentLabel: String? = null,
)

@Entity(tableName = "flashcard_decks")
data class FlashcardDeckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long,
)

@Entity(
    tableName = "flashcards",
    foreignKeys = [ForeignKey(
        entity = FlashcardDeckEntity::class,
        parentColumns = ["id"], childColumns = ["deckId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("deckId")],
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deckId: Long,
    val front: String,
    val back: String,
    val known: Boolean = false,
)

@Entity(tableName = "quiz_results")
data class QuizResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val topic: String,
    val level: String,
    val score: Int,
    val total: Int,
    val takenAt: Long,
)

/** An exam the learner is preparing for (Study Planner input). date = yyyy-MM-dd. */
@Entity(tableName = "exams")
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val date: String,
)

/** One block in the generated timetable. date = yyyy-MM-dd. */
@Entity(tableName = "plan_items", indices = [Index("date")])
data class PlanItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val subject: String,
    val task: String,
    val minutes: Int,
    val done: Boolean = false,
)

/** Minutes studied per day (time in Study Buddy + finished Pomodoro sessions). */
@Entity(tableName = "study_days")
data class StudyDayEntity(
    @PrimaryKey val date: String,
    val minutes: Int,
)

/** A distracting app chosen in Focus Guard, with its daily limit. */
@Entity(tableName = "app_limits")
data class AppLimitEntity(
    @PrimaryKey val packageName: String,
    val label: String,
    val limitMinutes: Int,
)

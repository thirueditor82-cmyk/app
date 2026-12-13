package com.studybuddy.app.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Everything the app stores lives in this on-device database. Only a backup of chats, flashcards,
 * exams and the plan is uploaded, and only when the learner signs in (see cloud/). Usage never is.
 */
@Database(
    entities = [
        ConversationEntity::class, MessageEntity::class,
        FlashcardDeckEntity::class, FlashcardEntity::class,
        QuizResultEntity::class, ExamEntity::class, PlanItemEntity::class,
        StudyDayEntity::class, AppLimitEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun quizDao(): QuizDao
    abstract fun plannerDao(): PlannerDao
    abstract fun studyDao(): StudyDao
    abstract fun appLimitDao(): AppLimitDao
    abstract fun backupDao(): BackupDao
}

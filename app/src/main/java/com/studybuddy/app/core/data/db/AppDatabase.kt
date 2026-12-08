package com.studybuddy.app.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

/** Everything the app stores lives in this on-device database. Nothing is uploaded. */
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
}

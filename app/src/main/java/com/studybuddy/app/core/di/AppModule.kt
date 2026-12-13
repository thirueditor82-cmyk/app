package com.studybuddy.app.core.di

import android.content.Context
import androidx.room.Room
import com.studybuddy.app.ai.AiService
import com.studybuddy.app.ai.SupabaseAiService
import com.studybuddy.app.core.data.db.AppDatabase
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** A scope that lives as long as the app process (Pomodoro ticker, background saves). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "study_buddy.db").build()

    @Provides fun chatDao(db: AppDatabase) = db.chatDao()
    @Provides fun flashcardDao(db: AppDatabase) = db.flashcardDao()
    @Provides fun quizDao(db: AppDatabase) = db.quizDao()
    @Provides fun plannerDao(db: AppDatabase) = db.plannerDao()
    @Provides fun studyDao(db: AppDatabase) = db.studyDao()
    @Provides fun appLimitDao(db: AppDatabase) = db.appLimitDao()
    @Provides fun backupDao(db: AppDatabase) = db.backupDao()

    @Provides @Singleton @ApplicationScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AiModule {
    @Binds @Singleton
    abstract fun aiService(impl: SupabaseAiService): AiService
}

package com.studybuddy.app.ai

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** AI test mode: the learner's own Gemini key and the model to try. */
data class TestMode(val key: String = "", val model: String = TestModeStore.DEFAULT_MODEL) {
    val on: Boolean get() = key.isNotBlank()
}

/**
 * Keeps the test key on this phone only (private app storage; the app has backups turned off).
 * While a key is set, Buddy talks to Google directly with it instead of Study Buddy's server,
 * so any model can be tried before the Supabase backend is set up.
 */
@Singleton
class TestModeStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("ai_test_mode", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        TestMode(prefs.getString("key", "").orEmpty(), prefs.getString("model", null) ?: DEFAULT_MODEL),
    )
    val state: StateFlow<TestMode> = _state.asStateFlow()

    fun setKey(key: String) {
        val k = key.trim()
        prefs.edit().putString("key", k).apply()
        _state.value = _state.value.copy(key = k)
    }

    fun clearKey() {
        prefs.edit().remove("key").apply()
        _state.value = _state.value.copy(key = "")
    }

    fun setModel(model: String) {
        val m = model.trim().removePrefix("models/")
        if (!validModel(m)) return
        prefs.edit().putString("model", m).apply()
        _state.value = _state.value.copy(model = m)
    }

    companion object {
        const val DEFAULT_MODEL = "gemma-4-26b-a4b-it"

        /** Models offered in the picker (any other name can be typed in). */
        val MODELS = listOf(
            "gemma-4-26b-a4b-it" to "Gemma 4 (26B, quick)",
            "gemma-4-31b-it" to "Gemma 4 (31B, larger)",
            "gemini-2.5-flash" to "Gemini 2.5 Flash",
            "gemini-2.5-flash-lite" to "Gemini 2.5 Flash-Lite",
            "gemini-2.5-pro" to "Gemini 2.5 Pro",
        )

        fun validModel(m: String) = Regex("^[a-z0-9][a-z0-9.\\-]{1,63}$").matches(m)

        fun label(model: String) = MODELS.firstOrNull { it.first == model }?.second ?: model
    }
}

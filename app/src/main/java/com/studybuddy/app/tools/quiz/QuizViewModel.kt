package com.studybuddy.app.tools.quiz

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.R
import com.studybuddy.app.ai.AiErrors
import com.studybuddy.app.ai.AiService
import com.studybuddy.app.core.data.db.QuizDao
import com.studybuddy.app.core.data.db.QuizResultEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class QuizPhase { SETUP, LOADING, PLAYING, FINISHED }

data class QuizUiState(
    val phase: QuizPhase = QuizPhase.SETUP,
    val topic: String = "",
    val level: String = "Medium",
    val count: Int = 5,
    val questions: List<QuizQuestion> = emptyList(),
    val index: Int = 0,
    val selected: Int? = null,
    val checked: Boolean = false,
    val score: Int = 0,
    val error: String? = null,
) {
    val current: QuizQuestion? get() = questions.getOrNull(index)
}

@HiltViewModel
class QuizViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ai: AiService,
    private val quizDao: QuizDao,
    handle: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(QuizUiState(topic = handle.get<String>("topic").orEmpty()))
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    fun setTopic(t: String) = _state.update { it.copy(topic = t) }
    fun setLevel(l: String) = _state.update { it.copy(level = l) }
    fun setCount(c: Int) = _state.update { it.copy(count = c) }

    fun start() {
        val s = _state.value
        if (s.topic.isBlank()) return
        _state.update { it.copy(phase = QuizPhase.LOADING, error = null) }
        viewModelScope.launch {
            try {
                val questions = QuizParser.parse(ai.generate(QuizParser.prompt(s.topic, s.level, s.count), json = true))
                if (questions.isEmpty()) {
                    _state.update { it.copy(phase = QuizPhase.SETUP, error = context.getString(R.string.quiz_failed)) }
                } else {
                    _state.update {
                        it.copy(phase = QuizPhase.PLAYING, questions = questions, index = 0, selected = null, checked = false, score = 0)
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(phase = QuizPhase.SETUP, error = AiErrors.message(context, e)) }
            }
        }
    }

    fun select(option: Int) = _state.update { if (it.checked) it else it.copy(selected = option) }

    fun check() = _state.update { s ->
        val q = s.current ?: return@update s
        if (s.selected == null || s.checked) s
        else s.copy(checked = true, score = s.score + if (s.selected == q.answerIndex) 1 else 0)
    }

    fun next() {
        val s = _state.value
        if (s.index + 1 < s.questions.size) {
            _state.update { it.copy(index = it.index + 1, selected = null, checked = false) }
        } else {
            _state.update { it.copy(phase = QuizPhase.FINISHED) }
            viewModelScope.launch {
                quizDao.insert(QuizResultEntity(topic = s.topic, level = s.level, score = s.score, total = s.questions.size, takenAt = System.currentTimeMillis()))
            }
        }
    }

    fun retrySame() = _state.update { it.copy(phase = QuizPhase.PLAYING, index = 0, selected = null, checked = false, score = 0) }
    fun newQuiz() = _state.update { QuizUiState(topic = it.topic, level = it.level, count = it.count) }
}

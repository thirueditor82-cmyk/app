package com.studybuddy.app.tools.flashcards

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.R
import com.studybuddy.app.ai.AiErrors
import com.studybuddy.app.ai.AiService
import com.studybuddy.app.core.data.db.FlashcardDao
import com.studybuddy.app.core.data.db.FlashcardEntity
import com.studybuddy.app.tools.NotesHandoff
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeckUi(val id: Long, val title: String, val total: Int, val known: Int)

/** A study session over the cards still being learned. */
data class StudySession(
    val deckId: Long,
    val deckTitle: String,
    val cards: List<FlashcardEntity>,
    val index: Int = 0,
    val flipped: Boolean = false,
    val knownThisRound: Int = 0,
) {
    val current get() = cards.getOrNull(index)
    val finished get() = index >= cards.size
}

data class CreateState(val source: String = "", val fromNotes: Boolean = false, val loading: Boolean = false, val error: String? = null)

@HiltViewModel
class FlashcardsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ai: AiService,
    private val dao: FlashcardDao,
    handle: SavedStateHandle,
) : ViewModel() {

    val decks: StateFlow<List<DeckUi>> = combine(dao.decks(), dao.deckCounts()) { decks, counts ->
        val byDeck = counts.associateBy { it.deckId }
        decks.map { DeckUi(it.id, it.title, byDeck[it.id]?.total ?: 0, byDeck[it.id]?.known ?: 0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _create = MutableStateFlow(
        if (handle.get<Boolean>("fromNotes") == true) {
            NotesHandoff.take()?.let { CreateState(source = it, fromNotes = true) } ?: CreateState()
        } else CreateState(),
    )
    val create: StateFlow<CreateState> = _create.asStateFlow()

    private val _session = MutableStateFlow<StudySession?>(null)
    val session: StateFlow<StudySession?> = _session.asStateFlow()

    fun setSource(text: String) = _create.update { it.copy(source = text) }
    fun setFromNotes(notes: Boolean) = _create.update { it.copy(fromNotes = notes) }

    fun generate() {
        val c = _create.value
        if (c.source.isBlank() || c.loading) return
        _create.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val fallback = if (c.fromNotes) context.getString(R.string.my_notes) else c.source.take(40)
                val deck = FlashcardParser.parse(ai.generate(FlashcardParser.prompt(c.source, c.fromNotes), json = true), fallback)
                if (deck.cards.isEmpty()) {
                    _create.update { it.copy(loading = false, error = context.getString(R.string.flashcards_failed)) }
                    return@launch
                }
                val id = dao.createDeck(deck.title, deck.cards)
                _create.value = CreateState()
                study(id, deck.title)
            } catch (e: Exception) {
                _create.update { it.copy(loading = false, error = AiErrors.message(context, e)) }
            }
        }
    }

    /** Starts studying the cards not yet marked "Know it" (or all cards if every card is known). */
    fun study(deckId: Long, title: String) = viewModelScope.launch {
        val cards = dao.cards(deckId).first()
        val learning = cards.filter { !it.known }.ifEmpty { cards }
        _session.value = StudySession(deckId, title, learning.shuffled())
    }

    fun flip() = _session.update { it?.copy(flipped = !it.flipped) }

    fun answer(known: Boolean) {
        val s = _session.value ?: return
        val card = s.current ?: return
        viewModelScope.launch { dao.setKnown(card.id, known) }
        _session.value = s.copy(index = s.index + 1, flipped = false, knownThisRound = s.knownThisRound + if (known) 1 else 0)
    }

    fun resetDeck() {
        val s = _session.value ?: return
        viewModelScope.launch {
            dao.resetDeck(s.deckId)
            study(s.deckId, s.deckTitle)
        }
    }

    fun closeSession() { _session.value = null }

    fun delete(deckId: Long) = viewModelScope.launch { dao.deleteDeck(deckId) }
}

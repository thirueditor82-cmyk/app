package com.studybuddy.app.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.focusguard.pin.PinRepository
import com.studybuddy.app.settings.Languages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Onboarding steps, in order. Intro has 3 pages inside it. */
/** SET_PIN comes last: the parent PIN that protects Focus Guard (needed to turn it off or loosen limits). */
/** Language comes first, so the welcome pages and everything after are in the learner's language. */
enum class OnboardingStep { LANGUAGE, INTRO, PROFILE, PERM_USAGE, PERM_OVERLAY, PERM_NOTIFICATIONS, SET_PIN }

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val pins: PinRepository,
    private val handle: SavedStateHandle,
) : ViewModel() {

    // SavedStateHandle keeps progress when the activity is recreated for a language change.
    val step: StateFlow<OnboardingStep> = handle.getStateFlow("step", OnboardingStep.LANGUAGE)
    val name: StateFlow<String> = handle.getStateFlow("name", "")
    val level: StateFlow<String> = handle.getStateFlow("level", "")
    // Pre-selects the phone's language when Study Buddy has it.
    val language: StateFlow<String> = handle.getStateFlow(
        "language",
        java.util.Locale.getDefault().language.takeIf { tag -> Languages.all.any { it.tag == tag } } ?: "en",
    )

    fun next() {
        val all = OnboardingStep.entries
        val i = all.indexOf(step.value)
        if (i < all.lastIndex) handle["step"] = all[i + 1]
    }

    fun back() {
        val all = OnboardingStep.entries
        val i = all.indexOf(step.value)
        if (i > 0) handle["step"] = all[i - 1]
    }

    fun setName(value: String) { handle["name"] = value.take(40) }
    fun setLevel(value: String) { handle["level"] = value.take(40) }

    fun chooseLanguage(tag: String) {
        handle["language"] = tag
        handle["step"] = OnboardingStep.INTRO
        viewModelScope.launch { settings.setLanguage(tag) }
        Languages.apply(tag) // recreates the activity in the new language
    }

    fun saveProfile() = viewModelScope.launch { settings.setProfile(name.value, level.value) }

    /** Saves the parent PIN (only a salted hash is stored), then finishes onboarding. */
    fun setPinAndFinish(pin: String, onDone: () -> Unit) = viewModelScope.launch {
        pins.set(pin)
        settings.setProfile(name.value, level.value)
        settings.completeOnboarding()
        onDone()
    }

    fun finish(onDone: () -> Unit) = viewModelScope.launch {
        settings.setProfile(name.value, level.value)
        settings.completeOnboarding()
        onDone()
    }
}

package com.studybuddy.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.navigation.Routes
import com.studybuddy.app.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class MainState(val startRoute: String? = null, val themeMode: ThemeMode = ThemeMode.SYSTEM)

@HiltViewModel
class MainViewModel @Inject constructor(settings: SettingsRepository) : ViewModel() {
    private var start: String? = null

    val state: StateFlow<MainState> = settings.user.map { user ->
        // The start route is chosen once; later settings changes only update the theme.
        val route = start ?: (if (user.onboardingDone) Routes.chat() else Routes.ONBOARDING).also { start = it }
        MainState(route, user.themeMode)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MainState())
}

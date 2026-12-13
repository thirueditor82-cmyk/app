package com.studybuddy.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import android.widget.Toast
import com.studybuddy.app.cloud.ClaudeConnector
import com.studybuddy.app.core.study.StudyTimeTracker
import com.studybuddy.app.focusguard.FocusGuardController
import com.studybuddy.app.navigation.AppNavHost
import com.studybuddy.app.ui.theme.StudyBuddyTheme
import com.studybuddy.app.ui.theme.SbTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

/** Single activity. AppCompat so the per-app language picker works on every Android version. */
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject lateinit var studyTimeTracker: StudyTimeTracker
    @Inject lateinit var focusGuard: FocusGuardController
    @Inject lateinit var claude: ClaudeConnector
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            StudyBuddyTheme(mode = state.themeMode) {
                Box(Modifier.fillMaxSize().background(SbTheme.colors.background)) {
                    val start = state.startRoute
                    if (start != null) AppNavHost(startDestination = start)
                }
            }
        }
    }

    // Time with Study Buddy open counts as study time (used for streaks and the weekly report).
    override fun onStart() {
        super.onStart()
        studyTimeTracker.onAppVisible()
        // Restart Focus Guard if the phone stopped it while the app was closed.
        lifecycleScope.launch { focusGuard.sync() }
        // Add anything Claude changed (exams, flashcards, ...) while the app was closed.
        lifecycleScope.launch {
            val added = claude.sync()
            if (added > 0) Toast.makeText(this@MainActivity, getString(R.string.claude_synced), Toast.LENGTH_LONG).show()
        }
    }
    override fun onStop() { studyTimeTracker.onAppHidden(); claude.onAppHidden(); super.onStop() }
}

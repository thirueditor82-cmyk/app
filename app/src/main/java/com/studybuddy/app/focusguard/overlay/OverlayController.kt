package com.studybuddy.app.focusguard.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.studybuddy.app.focusguard.FocusPermissions
import com.studybuddy.app.ui.theme.StudyBuddyTheme
import com.studybuddy.app.ui.theme.ThemeMode

/**
 * Draws the lock screen over other apps with SYSTEM_ALERT_WINDOW (TYPE_APPLICATION_OVERLAY).
 * The overlay needs its own lifecycle because it lives outside any activity.
 */
class OverlayController(
    private val context: Context,
    private val onOpenStudyBuddy: () -> Unit,
    private val onGoHome: () -> Unit,
    private val onPin: suspend (String) -> Boolean,
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val state = mutableStateOf<LockState?>(null)
    private val audio = context.getSystemService(AudioManager::class.java)
    private var focusRequest: AudioFocusRequest? = null

    val isShowing get() = view != null
    val current: LockState? get() = state.value

    fun show(lock: LockState) {
        // Keep the countdown smooth when the same lock is shown again.
        val prev = state.value
        state.value = if (prev != null && prev.reason == lock.reason) prev.copy(hasPin = lock.hasPin, appLabel = lock.appLabel) else lock
        if (view != null || !FocusPermissions.canDrawOverlays(context)) return

        val o = OverlayOwner().also { it.start() }
        val v = ComposeView(context).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setContent {
                val s = state.value
                if (s != null) {
                    StudyBuddyTheme(ThemeMode.LIGHT) {
                        LockScreen(s, onOpenStudyBuddy, onGoHome, onPin)
                    }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        )
        runCatching { windowManager.addView(v, params) }
            .onSuccess { view = v; owner = o; pausePlayback() }
            .onFailure { o.destroy() }
    }

    fun hide() {
        val v = view ?: return
        runCatching { windowManager.removeView(v) }
        owner?.destroy()
        releasePlayback()
        view = null
        owner = null
        state.value = null
    }

    /**
     * The lock covers the screen, but a video behind it would keep playing its sound. Taking audio
     * focus asks the app behind (YouTube, music, ...) to pause, the same as when a call comes in.
     */
    private fun pausePlayback() {
        if (focusRequest != null) return
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener { }
                .build()
            audio?.requestAudioFocus(req)
            focusRequest = req
        }
    }

    private fun releasePlayback() {
        val req = focusRequest ?: return
        runCatching { audio?.abandonAudioFocusRequest(req) }
        focusRequest = null
    }

    /** Minimal lifecycle + saved state so Compose can run in a window without an activity. */
    private class OverlayOwner : SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

        fun start() {
            controller.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }
}

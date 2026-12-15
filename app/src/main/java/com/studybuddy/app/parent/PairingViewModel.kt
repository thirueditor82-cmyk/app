package com.studybuddy.app.parent

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** What the pairing panel shows. */
data class PairingUi(
    val available: Boolean = true,
    val code: String? = null,
    val offline: Boolean = false,
    val paired: Boolean = false,
)

/** Shows a pairing code and waits until a parent types it in (onboarding and Settings). */
@HiltViewModel
class PairingViewModel @Inject constructor(private val parents: ParentLink) : ViewModel() {

    private val _ui = MutableStateFlow(PairingUi(available = parents.available))
    val ui: StateFlow<PairingUi> = _ui.asStateFlow()
    private var codeAt = 0L
    private var wantNewCode = false

    /** Asks for a fresh code at the next check (the "New code" button). */
    fun newCode() { wantNewCode = true; _ui.update { it.copy(code = null) } }

    /**
     * Runs while the panel is on screen (cancelled when it leaves). Makes a code, renews it before
     * it runs out, and checks every few seconds until the number of paired parents goes up.
     * @param alreadyPaired parents paired before this panel opened (0 during setup)
     */
    suspend fun run(studentName: String, alreadyPaired: Int = 0) {
        if (!parents.available) return
        while (!_ui.value.paired) {
            runCatching {
                val now = System.currentTimeMillis()
                if (_ui.value.code == null || wantNewCode || now - codeAt > CODE_RENEW_MS) {
                    wantNewCode = false
                    val code = parents.newCode(studentName)
                    codeAt = now
                    _ui.update { it.copy(code = code) }
                }
                val count = parents.refresh()
                _ui.update { it.copy(offline = false, paired = count > alreadyPaired) }
            }.onFailure { _ui.update { it.copy(offline = true) } }
            if (!_ui.value.paired) delay(CHECK_MS)
        }
    }

    private companion object {
        const val CHECK_MS = 3_000L
        /** Codes last 10 minutes on the server; renew a little before. */
        const val CODE_RENEW_MS = 9 * 60_000L
    }
}

package com.studybuddy.parent.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.studybuddy.parent.alerts.Alerts
import com.studybuddy.parent.alerts.LimitAlert
import com.studybuddy.parent.children.Child
import com.studybuddy.parent.children.Children
import com.studybuddy.parent.children.PairResult
import com.studybuddy.parent.cloud.Cloud
import com.studybuddy.parent.cloud.CloudException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Message shown under the code box after trying to pair. */
enum class PairMessage { WRONG_CODE, TOO_MANY_TRIES, OFFLINE }

data class ParentUi(
    val configured: Boolean = true,
    /** null until the first load finishes. */
    val children: List<Child>? = null,
    val alerts: List<LimitAlert> = emptyList(),
    val offline: Boolean = false,
    val pairing: Boolean = false,
    val pairMessage: PairMessage? = null,
    /** Name of the child just paired (shows a short "Paired" message). */
    val justPaired: String? = null,
)

class ParentViewModel(app: Application) : AndroidViewModel(app) {
    private val children = Children(app)
    private val alerts = Alerts(app)
    private val _ui = MutableStateFlow(ParentUi(configured = Cloud.get(app).isConfigured))
    val ui: StateFlow<ParentUi> = _ui.asStateFlow()

    /** Reloads the children and alerts (and notifies about new alerts). Quiet when offline. */
    suspend fun refresh() {
        if (!_ui.value.configured) return
        runCatching {
            val list = children.list()
            val recent = alerts.check()
            _ui.update { it.copy(children = list, alerts = recent, offline = false) }
        }.onFailure { e ->
            _ui.update { it.copy(offline = true, children = it.children ?: if (e is CloudException) emptyList() else null) }
        }
    }

    fun pair(code: String) = viewModelScope.launch {
        _ui.update { it.copy(pairing = true, pairMessage = null) }
        val result = runCatching { children.pair(code) }
        result.onSuccess { (r, name) ->
            when (r) {
                PairResult.PAIRED -> { _ui.update { it.copy(justPaired = name) }; refresh() }
                PairResult.WRONG_CODE -> _ui.update { it.copy(pairMessage = PairMessage.WRONG_CODE) }
                PairResult.TOO_MANY_TRIES -> _ui.update { it.copy(pairMessage = PairMessage.TOO_MANY_TRIES) }
            }
        }.onFailure { _ui.update { it.copy(pairMessage = PairMessage.OFFLINE) } }
        _ui.update { it.copy(pairing = false) }
    }

    fun clearPairMessage() = _ui.update { it.copy(pairMessage = null, justPaired = null) }

    fun remove(child: Child) = viewModelScope.launch {
        runCatching { children.remove(child) }
        refresh()
    }
}

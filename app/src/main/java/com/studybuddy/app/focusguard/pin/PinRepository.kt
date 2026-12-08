package com.studybuddy.app.focusguard.pin

import com.studybuddy.app.core.data.prefs.SettingsRepository
import com.studybuddy.app.core.util.PinHasher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Optional 4-digit parent PIN that protects Focus Guard settings and early unlocks. */
@Singleton
class PinRepository @Inject constructor(private val settings: SettingsRepository) {
    val hasPin: Flow<Boolean> = settings.pin.map { it != null }

    suspend fun hasPinNow(): Boolean = settings.pin.first() != null

    /** True if no PIN is set, or the PIN matches. */
    suspend fun verify(pin: String): Boolean {
        val record = settings.pin.first() ?: return true
        return PinHasher.verify(pin, record)
    }

    suspend fun set(pin: String) = settings.setPin(PinHasher.create(pin))
    suspend fun clear() = settings.setPin(null)
}

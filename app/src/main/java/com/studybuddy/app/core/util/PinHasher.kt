package com.studybuddy.app.core.util

import com.studybuddy.app.core.data.prefs.PinRecord
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Hashes the 4-digit parent PIN with a random salt (SHA-256, many rounds). */
object PinHasher {
    private const val ROUNDS = 10_000

    fun isValidPin(pin: String) = pin.length == 4 && pin.all { it.isDigit() }

    fun create(pin: String): PinRecord {
        require(isValidPin(pin)) { "PIN must be 4 digits" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltText = Base64.getEncoder().encodeToString(salt)
        return PinRecord(hash(pin, saltText), saltText)
    }

    fun verify(pin: String, record: PinRecord): Boolean =
        isValidPin(pin) && MessageDigest.isEqual(
            hash(pin, record.salt).toByteArray(), record.hash.toByteArray(),
        )

    private fun hash(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var bytes = (salt + pin).toByteArray()
        repeat(ROUNDS) { bytes = md.digest(bytes) }
        return Base64.getEncoder().encodeToString(bytes)
    }
}

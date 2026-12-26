package com.puantajtakip.app.data.settings

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Pure-Kotlin salted SHA-256 PIN hashing & verification for Admin Lock.
 * Never stores plaintext admin PINs.
 */
object AdminPinHasher {

    private const val SALT_BYTES = 16
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

    fun generateSaltBase64(): String {
        val bytes = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hashPin(pin: String, saltBase64: String): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    fun verifyPin(pin: String, expectedHashBase64: String, saltBase64: String): Boolean {
        if (expectedHashBase64.isBlank() || saltBase64.isBlank()) return false
        val actual = runCatching { hashPin(pin, saltBase64) }.getOrNull() ?: return false
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashBase64.toByteArray(Charsets.UTF_8)
        )
    }
}

package com.checkmate.domain.auth

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Password hashing for local accounts (AUTH-1): PBKDF2WithHmacSHA256, a random 16-byte
 * salt per user, 120 000 iterations, 256-bit key. Plain-text passwords are never stored.
 * Slow on purpose — call it off the main thread.
 */
object PasswordHasher {
    const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    data class Hashed(val hash: String, val salt: String)

    fun hash(password: String): Hashed {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        return Hashed(encode(derive(password, salt)), encode(salt))
    }

    /** Constant-time comparison, so timing doesn't reveal how much of the hash matched. */
    fun verify(password: String, hash: String, salt: String): Boolean {
        val expected = runCatching { decode(hash) }.getOrNull() ?: return false
        val saltBytes = runCatching { decode(salt) }.getOrNull() ?: return false
        return MessageDigest.isEqual(expected, derive(password, saltBytes))
    }

    private fun derive(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encode(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)
    private fun decode(text: String) = Base64.getDecoder().decode(text)
}

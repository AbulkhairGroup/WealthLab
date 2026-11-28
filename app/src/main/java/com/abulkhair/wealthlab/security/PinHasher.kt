package com.abulkhair.wealthlab.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN and passphrase hashing (Section 2 / M20): salted PBKDF2-HMAC-SHA256, never plaintext.
 *  - per-user PIN:  120k iterations, 16-byte random salt, stored as hex hash + hex salt
 *  - app lock PIN:  same scheme, stored via EncryptedSharedPreferences
 * Verification is constant-time.
 */
object PinHasher {

    const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    fun newSalt(random: SecureRandom = SecureRandom()): String {
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        return salt.toHex()
    }

    fun hash(pin: String, saltHex: String, iterations: Int = ITERATIONS): String {
        val spec = PBEKeySpec(pin.toCharArray(), saltHex.fromHex(), iterations, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return key.toHex()
    }

    fun verify(pin: String, saltHex: String, expectedHashHex: String, iterations: Int = ITERATIONS): Boolean {
        val actual = hash(pin, saltHex, iterations)
        return constantTimeEquals(actual, expectedHashHex)
    }

    /** 4+ digits/passcode, as promised in Settings ("At least 4 digits"). */
    fun isValidPin(pin: String): Boolean = pin.length >= 4 && pin.all { it.isDigit() || it in 'a'..'z' || it in 'A'..'Z' }

    fun constantTimeEquals(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    private fun String.fromHex(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

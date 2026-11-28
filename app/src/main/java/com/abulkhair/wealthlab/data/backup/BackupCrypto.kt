package com.abulkhair.wealthlab.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.security.spec.KeySpec
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM with a PBKDF2-HMAC-SHA256 derived key (Section M18), written against plain JCE so it
 * compiles and runs identically on a plain JVM (tests) and on Android.
 *
 * File layout ("WLBAK1" container):
 *   magic   : 6 bytes  "WLBAK1"
 *   version : 1 byte   (1)
 *   iters   : 4 bytes  big-endian PBKDF2 iteration count
 *   salt    : 16 bytes random
 *   iv      : 12 bytes random
 *   cipher  : AES/GCM/NoPadding ciphertext||tag
 *
 * GCM gives us integrity: a wrong passphrase or a truncated/edited file fails cleanly with
 * [BackupException] and NOTHING downstream is touched (the restore validates before it writes).
 */
object BackupCrypto {

    const val ITERATIONS = 120_000
    private const val MAGIC = "WLBAK1"
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val KEY_BITS = 256

    class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

    fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec: KeySpec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return factory.generateSecret(spec).encoded
    }

    fun encrypt(plaintext: ByteArray, passphrase: CharArray, random: SecureRandom = SecureRandom(), iterations: Int = ITERATIONS): ByteArray {
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val cipherText = cipher.doFinal(plaintext)
        val out = ByteArrayOutputStream()
        out.write(MAGIC.toByteArray(Charsets.US_ASCII))
        out.write(1)
        out.write(byteArrayOf((iterations ushr 24).toByte(), (iterations ushr 16).toByte(), (iterations ushr 8).toByte(), iterations.toByte()))
        out.write(salt)
        out.write(iv)
        out.write(cipherText)
        key.fill(0)
        return out.toByteArray()
    }

    fun decrypt(container: ByteArray, passphrase: CharArray): ByteArray {
        if (container.size < 6 + 1 + 4 + SALT_LEN + IV_LEN + 16) throw BackupException("file_too_small")
        if (String(container, 0, 6, Charsets.US_ASCII) != MAGIC) throw BackupException("not_a_wealthlab_backup")
        if (container[6].toInt() != 1) throw BackupException("unsupported_backup_version")
        val iterations = ((container[7].toInt() and 0xFF) shl 24) or ((container[8].toInt() and 0xFF) shl 16) or
            ((container[9].toInt() and 0xFF) shl 8) or (container[10].toInt() and 0xFF)
        if (iterations < 10_000) throw BackupException("suspicious_iterations")
        val salt = container.copyOfRange(11, 11 + SALT_LEN)
        val iv = container.copyOfRange(11 + SALT_LEN, 11 + SALT_LEN + IV_LEN)
        val cipherText = container.copyOfRange(11 + SALT_LEN + IV_LEN, container.size)
        val key = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.doFinal(cipherText)
        } catch (e: Exception) {
            // Wrong passphrase and tampering are indistinguishable by design (AEAD).
            throw BackupException("wrong_passphrase_or_corrupt", e)
        } finally {
            key.fill(0)
        }
    }

    /** Convenience for tests and for streaming from a file. */
    fun encryptText(text: String, passphrase: CharArray): ByteArray = encrypt(text.toByteArray(Charsets.UTF_8), passphrase)
    fun decryptText(container: ByteArray, passphrase: CharArray): String = String(decrypt(container, passphrase), Charsets.UTF_8)

    fun isBackupContainer(bytes: ByteArray): Boolean =
        bytes.size > 11 && String(bytes, 0, 6, Charsets.US_ASCII) == MAGIC

    fun stream(bytes: ByteArray) = ByteArrayInputStream(bytes)
}

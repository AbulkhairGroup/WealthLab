package com.abulkhair.wealthlab.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Encrypted storage for the two secrets the app itself keeps: the app-lock PIN hash/salt and
 * (only in the BYOK cloud build) the user's own API key. Backed by Android Keystore.
 *
 * If the keystore is unavailable (rare, e.g. a damaged keystore after a restore onto new hardware)
 * we fall back to a private SharedPreferences file and force the lock to be re-set rather than
 * crashing — the user still owns their data.
 */
class EncryptedPrefs(context: Context) {

    private val prefs: SharedPreferences = try {
        val key = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            FILE,
            key,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        context.getSharedPreferences(FILE + "_fallback", Context.MODE_PRIVATE)
    }

    fun appLockHash(): String? = prefs.getString(KEY_LOCK_HASH, null)
    fun appLockSalt(): String? = prefs.getString(KEY_LOCK_SALT, null)
    fun setAppLock(hash: String?, salt: String?) {
        prefs.edit().apply {
            putString(KEY_LOCK_HASH, hash)
            putString(KEY_LOCK_SALT, salt)
            apply()
        }
    }
    fun hasAppLock(): Boolean = !appLockHash().isNullOrBlank() && !appLockSalt().isNullOrBlank()

    fun cloudApiKey(): String? = prefs.getString(KEY_CLOUD_KEY, null)
    fun setCloudApiKey(key: String?) {
        prefs.edit().apply { putString(KEY_CLOUD_KEY, key); apply() }
    }

    fun clearAll() = prefs.edit().clear().apply()

    companion object {
        private const val FILE = "wealthlab_secure"
        private const val KEY_LOCK_HASH = "appLockHash"
        private const val KEY_LOCK_SALT = "appLockSalt"
        private const val KEY_CLOUD_KEY = "cloudApiKey"
    }
}

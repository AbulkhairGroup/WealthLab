@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.security.crypto

import android.content.Context
import android.content.SharedPreferences

/** Jetpack Security MasterKey — the app's PIN/session secrets live behind this. */
class MasterKey {
    class Builder(context: Context, alias: String = "androidx_security_master_key_") {
        fun setKeyScheme(scheme: KeyScheme): Builder = this
        fun setUserAuthenticationRequired(required: Boolean): Builder = this
        fun setRequestStrongBoxBacked(request: Boolean): Builder = this
        fun build(): MasterKey = MasterKey()
    }
    /** real Jetpack Security exposes these as nested enum-like scheme objects */
    class KeyScheme private constructor() {
        companion object {
            @JvmField val AES256_GCM = KeyScheme()
            @JvmField val AES256_SIV = KeyScheme()
        }
    }
}

object EncryptedSharedPreferences {
    class PrefKeyEncryptionScheme private constructor() {
        companion object { @JvmField val AES256_SIV = PrefKeyEncryptionScheme() }
    }
    class PrefValueEncryptionScheme private constructor() {
        companion object { @JvmField val AES256_GCM = PrefValueEncryptionScheme() }
    }
    @JvmStatic fun create(
        context: Context,
        fileName: String,
        masterKey: MasterKey,
        prefKeyEncryptionScheme: PrefKeyEncryptionScheme,
        prefValueEncryptionScheme: PrefValueEncryptionScheme
    ): SharedPreferences = throw UnsupportedOperationException("stub")
}

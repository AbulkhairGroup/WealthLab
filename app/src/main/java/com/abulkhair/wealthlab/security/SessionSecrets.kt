package com.abulkhair.wealthlab.security

/**
 * Secrets that must live only for the current session and NEVER on disk: the backup passphrase the
 * user typed for auto-backup, and (in the cloud build) the provider key once unlocked.
 * Cleared on process death by design — an auto-backup then simply skips until the next manual backup.
 */
object SessionSecrets {
    @Volatile var backupPassphrase: String? = null
    @Volatile var cloudUnlocked: Boolean = false
    fun clear() {
        backupPassphrase = null
        cloudUnlocked = false
    }
}

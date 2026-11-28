package com.abulkhair.wealthlab.domain.sync

import com.abulkhair.wealthlab.data.backup.BackupCrypto
import com.abulkhair.wealthlab.domain.model.Id
import com.abulkhair.wealthlab.domain.tracker.*

/**
 * M28 — Google Drive sync, the OPTIONAL flavor's engine half.
 *
 * The default (FOSS) build has no login, no INTERNET permission and never runs this code. The
 * `drive` flavor supplies the OAuth flow and the Drive transport; everything decision-shaped lives
 * here so it is testable on a plain JVM:
 *
 *  - the sync payload is the same AES-256-GCM envelope as M18, encrypted on-device with the user's
 *    passphrase BEFORE upload — Google only ever holds ciphertext,
 *  - envelopes are versioned with a monotonic revision, so two devices cannot silently overwrite
 *    each other,
 *  - the resolver is last-writer-wins and returns a preview the UI must show before a newer local
 *    state is replaced,
 *  - every sync outcome (upload, download, conflict, failure) is a Tracker event (M26), so the
 *    activity feed is complete even for work the user never watched.
 *
 * What this file deliberately does NOT do: hold credentials, talk to the network, or invent an
 * OAuth flow. Those belong to the flavor module, behind the [DriveTransport] interface.
 */
enum class SyncDirection { UPLOAD, DOWNLOAD, NOOP }

/** One synced blob: the ciphertext plus the metadata needed for conflict resolution. */
data class SyncEnvelope(
    val revision: Long,
    val createdAtMillis: Long,
    val deviceId: String,
    /** ciphertext only — this object never holds plaintext */
    val ciphertext: ByteArray,
    /** the restore-preview fingerprint: envelope size + revision, shown before overwriting */
    val byteSize: Int = ciphertext.size
) {
    // data class equality on a ByteArray needs the content contract spelled out
    override fun equals(other: Any?): Boolean =
        this === other || (other is SyncEnvelope && revision == other.revision &&
            createdAtMillis == other.createdAtMillis && deviceId == other.deviceId &&
            ciphertext.contentEquals(other.ciphertext))
    override fun hashCode(): Int = 31 * (31 * revision.hashCode() + createdAtMillis.hashCode()) + ciphertext.contentHashCode()
}

/** The flavor supplies this. The FOSS build never instantiates it. */
interface DriveTransport {
    /** Hidden appDataFolder scope: the app sees only its own files. */
    fun latest(): SyncEnvelope?
    fun upload(envelope: SyncEnvelope)
    fun download(revision: Long): SyncEnvelope?
}

/** What the user is shown before a restore replaces a newer local state. */
data class ConflictPreview(
    val localRevision: Long,
    val remoteRevision: Long,
    val resolution: SyncDirection,
    /** i18n key of the honest one-line explanation */
    val messageKey: String,
    val remoteCreatedAtMillis: Long,
    val remoteByteSize: Int
)

data class SyncOutcome(
    val direction: SyncDirection,
    val revision: Long,
    val preview: ConflictPreview? = null,
    val failureKey: String? = null
)

class DriveSyncEngine(
    private val transport: DriveTransport,
    private val audit: AuditStore? = null,
    private val deviceId: String = "device",
    private val now: () -> Long = { System.currentTimeMillis() }
) {

    /**
     * Builds the envelope to upload. Encryption happens here, immediately, with the caller's
     * passphrase — the plaintext never reaches [transport].
     */
    fun envelopeFor(plaintext: ByteArray, passphrase: CharArray, revision: Long): SyncEnvelope =
        SyncEnvelope(
            revision = revision,
            createdAtMillis = now(),
            deviceId = deviceId,
            ciphertext = BackupCrypto.encrypt(plaintext, passphrase)
        )

    /**
     * Decides what a sync run does. Never overwrites silently: when the remote is newer the caller
     * gets a [ConflictPreview] and must confirm before [applyRemote] is called.
     */
    fun plan(localRevision: Long): SyncOutcome {
        val remote = transport.latest()
        val direction = when {
            remote == null -> SyncDirection.UPLOAD
            remote.revision > localRevision -> SyncDirection.DOWNLOAD
            remote.revision < localRevision -> SyncDirection.UPLOAD
            else -> SyncDirection.NOOP
        }
        val preview = if (direction == SyncDirection.DOWNLOAD) ConflictPreview(
            localRevision = localRevision,
            remoteRevision = remote!!.revision,
            resolution = direction,
            messageKey = "drive_restore_preview",
            remoteCreatedAtMillis = remote.createdAtMillis,
            remoteByteSize = remote.byteSize
        ) else null
        return SyncOutcome(direction = direction, revision = remote?.revision ?: localRevision, preview = preview)
    }

    /** Downloads + decrypts. A wrong passphrase fails here, before any local data is touched. */
    fun applyRemote(revision: Long, passphrase: CharArray): ByteArray? =
        transport.download(revision)?.let { env ->
            runCatching { BackupCrypto.decrypt(env.ciphertext, passphrase) }.getOrNull()
        }

    /** Records the run in the Tracker. Local-only event: the trail never leaves the device either. */
    fun record(profileId: Long, outcome: SyncOutcome, userId: Long = 0L): Id {
        val action = when {
            outcome.failureKey != null -> AuditAction.EXPORT
            outcome.direction == SyncDirection.UPLOAD -> AuditAction.CREATE
            outcome.direction == SyncDirection.DOWNLOAD -> AuditAction.RESTORE
            else -> AuditAction.UPDATE
        }
        val note = when (outcome.direction) {
            SyncDirection.UPLOAD -> "drive_upload"
            SyncDirection.DOWNLOAD -> "drive_download"
            SyncDirection.NOOP -> "drive_noop"
        }
        return audit?.append(
            AuditRecorder.event(
                profileId = profileId,
                module = AuditModule.SETTINGS,
                recordId = outcome.revision,
                action = action,
                actorKind = ActorKind.SYSTEM,
                note = outcome.failureKey ?: note,
                createdAt = now()
            ).copy(userId = userId)
        ) ?: 0L
    }

    /**
     * The sentences the flavor MUST display before sync is enabled, verbatim in both languages.
     * Kept as i18n keys so the UI cannot paraphrase away the warnings.
     */
    val disclosureKeys: List<String> = listOf(
        "drive_setup_client_id",     // the developer's OAuth client-ID setup
        "drive_scope_appdata",       // which permission, and that it is hidden appDataFolder only
        "drive_ciphertext_only",     // syncing uploads the encrypted backup to Google's servers
        "drive_passphrase_loss"      // a forgotten passphrase means the synced backup is unrecoverable
    )
}

import com.abulkhair.wealthlab.data.backup.BackupCrypto
import com.abulkhair.wealthlab.domain.sync.*
import com.abulkhair.wealthlab.domain.tracker.*
import org.junit.Assert
import org.junit.Test

/** M28: the optional Drive flavor's decision layer — ciphertext-only, versioned, previewed. */
class DriveSyncTest {

    private class FakeTransport(var remote: SyncEnvelope? = null) : DriveTransport {
        override fun latest(): SyncEnvelope? = remote
        override fun upload(envelope: SyncEnvelope) { remote = envelope }
        override fun download(revision: Long): SyncEnvelope? = remote?.takeIf { it.revision == revision }
    }

    private fun engine(t: DriveTransport, audit: AuditStore? = null) =
        DriveSyncEngine(t, audit, deviceId = "pixel", now = { 1_790_000_000_000L })

    @Test
    fun payloadIsCiphertextOnlyAndRoundTripsWithThePassphrase() {
        val t = FakeTransport()
        val e = engine(t)
        val plain = """{"transactions":[{"amount":5000}]}""".toByteArray()
        val env = e.envelopeFor(plain, "correct horse".toCharArray(), revision = 1)
        // Google (or a fake transport) only ever holds bytes that are not the plaintext
        Assert.assertFalse(String(env.ciphertext, Charsets.UTF_8).contains("transactions"))
        Assert.assertTrue(BackupCrypto.isBackupContainer(env.ciphertext))
        t.upload(env)
        val restored = e.applyRemote(1, "correct horse".toCharArray())
        Assert.assertNotNull(restored)
        Assert.assertArrayEquals(plain, restored!!)
    }

    @Test
    fun wrongPassphraseFailsBeforeTouchingLocalData() {
        val t = FakeTransport()
        val e = engine(t)
        t.upload(e.envelopeFor("secret".toByteArray(), "right".toCharArray(), revision = 3))
        Assert.assertNull(e.applyRemote(3, "wrong".toCharArray()))
    }

    @Test
    fun newerRemoteNeedsAPreviewAndIsNotAppliedSilently() {
        val t = FakeTransport()
        val e = engine(t)
        t.upload(e.envelopeFor("remote".toByteArray(), "pw".toCharArray(), revision = 7))
        val plan = e.plan(localRevision = 4)
        Assert.assertEquals(SyncDirection.DOWNLOAD, plan.direction)
        val preview = plan.preview
        Assert.assertNotNull(preview)
        Assert.assertEquals(4L, preview!!.localRevision)
        Assert.assertEquals(7L, preview.remoteRevision)
        Assert.assertEquals("drive_restore_preview", preview.messageKey)
    }

    @Test
    fun localAheadUploadsAndEqualRevisionsDoNothing() {
        val t = FakeTransport()
        val e = engine(t)
        t.upload(e.envelopeFor("x".toByteArray(), "pw".toCharArray(), revision = 5))
        Assert.assertEquals(SyncDirection.UPLOAD, e.plan(localRevision = 6).direction)
        Assert.assertEquals(SyncDirection.NOOP, e.plan(localRevision = 5).direction)
    }

    @Test
    fun emptyRemoteUploadsAndEveryRunLandsInTheTracker() {
        val t = FakeTransport()
        val audit = InMemoryAuditStore()
        val e = engine(t, audit)
        val first = e.plan(0)
        Assert.assertEquals(SyncDirection.UPLOAD, first.direction)
        e.record(profileId = 1L, outcome = first)
        t.upload(e.envelopeFor("x".toByteArray(), "pw".toCharArray(), revision = 2))
        val second = e.plan(1)
        e.record(profileId = 1L, outcome = second)
        val events = audit.events(1L)
        Assert.assertEquals(2, events.size)
        Assert.assertTrue(events.all { it.actorKind == ActorKind.SYSTEM })
        Assert.assertEquals(AuditAction.RESTORE.key, events.first().action)   // newest first: the download
    }

    @Test
    fun disclosureTextIsPartOfTheEngine() {
        val keys = engine(FakeTransport()).disclosureKeys
        Assert.assertEquals(4, keys.size)
        Assert.assertTrue(keys.contains("drive_ciphertext_only"))
        Assert.assertTrue(keys.contains("drive_passphrase_loss"))
    }
}

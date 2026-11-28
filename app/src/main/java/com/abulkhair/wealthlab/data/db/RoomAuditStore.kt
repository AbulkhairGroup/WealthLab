package com.abulkhair.wealthlab.data.db

import com.abulkhair.wealthlab.domain.model.Id
import com.abulkhair.wealthlab.domain.tracker.AuditEvent
import com.abulkhair.wealthlab.domain.tracker.AuditStore
import kotlinx.coroutines.runBlocking

/**
 * M26 — the append-only Tracker on Room.
 *
 * There is no update and no delete path for a single event: the DAO does not expose them, so a bug
 * elsewhere in the app cannot silently rewrite history. Ordering matches [AuditStore]'s contract
 * (newest first, ties broken by id) so the screen and the tests agree.
 */
class RoomAuditStore(private val db: WealthLabDb) : AuditStore {

    private fun <T> io(block: suspend () -> T): T = runBlocking { block() }

    override fun append(event: AuditEvent): Id = io { db.auditEvents().append(AuditEventEntity.from(event)) }

    override fun events(profileId: Id, limit: Int): List<AuditEvent> =
        io { db.auditEvents().recent(profileId, if (limit == Int.MAX_VALUE) -1 else limit).map { it.toDomain() } }

    override fun eventsFor(profileId: Id, module: String, recordId: Id): List<AuditEvent> =
        io { db.auditEvents().history(profileId, module, recordId).map { it.toDomain() } }

    override fun allEvents(): List<AuditEvent> = io {
        // every profile, oldest first — used by export/backup, never by a screen
        db.auditEvents().allRows().map { it.toDomain() }
    }
}

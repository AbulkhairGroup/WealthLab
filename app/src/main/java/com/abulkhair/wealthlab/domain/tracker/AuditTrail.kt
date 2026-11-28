package com.abulkhair.wealthlab.domain.tracker

import com.abulkhair.wealthlab.core.json.Json
import com.abulkhair.wealthlab.domain.model.Id

/**
 * M26 — the Tracker: an append-only audit trail across every module and every record.
 *
 * Design decisions that matter:
 *  - [AuditEvent] is a VALUE, never mutated after it is written. There is no update or delete path in
 *    [AuditStore] at all — append-only is enforced by the API surface, not by convention.
 *  - The changed fields are stored as before/after pairs so a record's History tab can say
 *    "amount: 250.00 -> 300.00" without re-reading the record (which may have changed again since).
 *  - [ActorKind] distinguishes a human edit from an assistant-confirmed write and from a system
 *    write (recurring rules, scheduled exports). The prompt requires that distinction because
 *    "why did my rent record appear?" must be answerable.
 *  - The module is a stable key ("transaction", "budget", "goal", …) so the global feed can filter by
 *    module and so a Tracker row can deep-link back to the record (R13).
 */
enum class ActorKind { USER, ASSISTANT, SYSTEM }

enum class AuditAction(val key: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    RESTORE("restore"),
    STATUS("status"),
    APPLY("apply"),        // a calculation applied to a record (M29)
    EXPORT("export"),      // a scheduled export run (M30)
    LOGIN("login");

    companion object {
        fun ofKey(k: String?): AuditAction = entries.firstOrNull { it.key == k } ?: UPDATE
    }
}

enum class AuditModule(val key: String) {
    TRANSACTION("transaction"),
    ACCOUNT("account"),
    CATEGORY("category"),
    TAG("tag"),
    DEBT("debt"),
    LOAN("loan"),
    ASSET("asset"),
    INVESTMENT("investment"),
    GOAL("goal"),
    BUDGET("budget"),
    PROJECT("project"),
    GAMEYA("gameya"),
    RECURRING("recurring"),
    REMINDER("reminder"),
    PROFILE("profile"),
    USER("user"),
    NOTE("note"),
    CALCULATION("calculation"),
    EXPORT_SCHEDULE("export_schedule"),
    SETTINGS("settings");

    companion object {
        fun ofKey(k: String?): AuditModule? = entries.firstOrNull { it.key == k }
    }
}

/** One field change inside an event: the column, the old value and the new value, both as text. */
data class FieldChange(val field: String, val before: String?, val after: String?) {
    val isEmpty: Boolean get() = before == after
}

data class AuditEvent(
    val id: Id = 0L,
    val profileId: Id,
    val userId: Id = 0L,
    /** stable module key — see [AuditModule] */
    val module: String,
    val recordId: Id,
    val action: String,
    val actorKind: ActorKind = ActorKind.USER,
    val changes: List<FieldChange> = emptyList(),
    val note: String = "",
    val createdAt: Long = 0L
) {
    fun toJson(): Json = Json.obj(
        "id" to Json.num(id),
        "profileId" to Json.num(profileId),
        "userId" to Json.num(userId),
        "module" to Json.str(module),
        "recordId" to Json.num(recordId),
        "action" to Json.str(action),
        "actorKind" to Json.str(actorKind.name),
        "note" to Json.str(note),
        "createdAt" to Json.num(createdAt),
        "changes" to Json.arr(changes.map {
            Json.obj(
                "field" to Json.str(it.field),
                "before" to Json.nullableStr(it.before),
                "after" to Json.nullableStr(it.after)
            )
        })
    )

    companion object {
        fun fromJson(j: Json): AuditEvent? {
            val module = j.str("module")
            if (module.isEmpty()) return null
            return AuditEvent(
                id = j.long("id"),
                profileId = j.long("profileId"),
                userId = j.long("userId"),
                module = module,
                recordId = j.long("recordId"),
                action = j.str("action", AuditAction.UPDATE.key),
                actorKind = runCatching { ActorKind.valueOf(j.str("actorKind", "USER")) }.getOrDefault(ActorKind.USER),
                note = j.str("note"),
                createdAt = j.long("createdAt"),
                changes = j.arr("changes").mapNotNull { c ->
                    val field = c.str("field")
                    if (field.isEmpty()) null else FieldChange(field, c.strOrNull("before"), c.strOrNull("after"))
                }
            )
        }
    }
}

/**
 * JSON shape of [AuditEvent.changes] as stored in the audit_events row. Kept next to the model so the
 * Room mapper and the backup codec encode the trail identically — a restored trail must read exactly
 * like the original.
 */
object AuditEventCodec {
    fun encodeChanges(changes: List<FieldChange>): String =
        Json.arr(changes.map {
            Json.obj(
                "field" to Json.str(it.field),
                "before" to Json.nullableStr(it.before),
                "after" to Json.nullableStr(it.after)
            )
        }).toJsonString()

    fun decodeChanges(raw: String?): List<FieldChange> {
        if (raw.isNullOrBlank()) return emptyList()
        val text = raw.trim()
        // stored value is a bare array; wrap it so the tiny JSON reader can parse it as a document
        val doc = Json.parse(text) ?: Json.parse("{\"rows\":$text}") ?: return emptyList()
        val rows = if (doc is Json.Arr) doc.items else doc.arr("rows")
        return rows.mapNotNull { c ->
            val field = c.str("field")
            if (field.isEmpty()) null else FieldChange(field, c.strOrNull("before"), c.strOrNull("after"))
        }
    }

    fun withChanges(event: AuditEvent, rawChanges: String?): AuditEvent =
        event.copy(changes = decodeChanges(rawChanges))
}

/**
 * Persistence for the trail. Deliberately has NO update/delete: append-only is structural.
 */
interface AuditStore {
    fun append(event: AuditEvent): Id
    fun events(profileId: Id, limit: Int = Int.MAX_VALUE): List<AuditEvent>
    fun eventsFor(profileId: Id, module: String, recordId: Id): List<AuditEvent>
    fun allEvents(): List<AuditEvent>
}

/** In-memory trail used by tests, previews and the demo seeder. */
class InMemoryAuditStore : AuditStore {
    private val rows = mutableListOf<AuditEvent>()
    private var nextId = 1L

    override fun append(event: AuditEvent): Id {
        val id = if (event.id == 0L) nextId++ else event.id.also { nextId = maxOf(nextId, it + 1) }
        rows.add(event.copy(id = id))
        return id
    }

    // Newest first. Ties on the same millisecond are broken by id, which is monotonic — a log must
    // have a total order or "the latest event" is ambiguous when several writes share a timestamp.
    override fun events(profileId: Id, limit: Int): List<AuditEvent> =
        rows.filter { it.profileId == profileId }
            .sortedWith(compareByDescending<AuditEvent> { it.createdAt }.thenByDescending { it.id })
            .take(limit)

    override fun eventsFor(profileId: Id, module: String, recordId: Id): List<AuditEvent> =
        rows.filter { it.profileId == profileId && it.module == module && it.recordId == recordId }
            .sortedWith(compareByDescending<AuditEvent> { it.createdAt }.thenByDescending { it.id })

    override fun allEvents(): List<AuditEvent> = rows.toList()
}

/**
 * A filter for the global feed (module / record / action / actor / user / date range), which is
 * exactly the M24 universal filter applied to the Tracker.
 */
data class TrackerFilter(
    val modules: Set<String> = emptySet(),
    val actions: Set<String> = emptySet(),
    val actors: Set<ActorKind> = emptySet(),
    val userId: Id? = null,
    val recordId: Id? = null,
    val fromMillis: Long? = null,
    val toMillis: Long? = null,
    val text: String = ""
) {
    fun matches(e: AuditEvent): Boolean {
        if (modules.isNotEmpty() && e.module !in modules) return false
        if (actions.isNotEmpty() && e.action !in actions) return false
        if (actors.isNotEmpty() && e.actorKind !in actors) return false
        if (userId != null && e.userId != userId) return false
        if (recordId != null && e.recordId != recordId) return false
        if (fromMillis != null && e.createdAt < fromMillis) return false
        if (toMillis != null && e.createdAt > toMillis) return false
        if (text.isNotBlank()) {
            val needle = text.trim().lowercase()
            val hay = buildString {
                append(e.module).append(' ').append(e.action).append(' ').append(e.note).append(' ')
                e.changes.forEach { append(it.field).append(' ').append(it.before ?: "").append(' ').append(it.after ?: "").append(' ') }
            }.lowercase()
            if (!hay.contains(needle)) return false
        }
        return true
    }
}

/**
 * Reads and filters the trail, and answers the assistant's "what changed this week?" question.
 *
 * Nothing here writes: the trail is produced by [AuditRecorder] at the moment a record changes.
 */
class TrackerEngine(private val store: AuditStore) {

    data class FeedPage(
        val events: List<AuditEvent>,
        val byModule: Map<String, Int>,
        val byActor: Map<ActorKind, Int>
    )

    fun feed(profileId: Id, filter: TrackerFilter = TrackerFilter(), limit: Int = 200): FeedPage {
        val events = store.events(profileId).filter { filter.matches(it) }.take(limit)
        return FeedPage(
            events = events,
            byModule = events.groupingBy { it.module }.eachCount(),
            byActor = events.groupingBy { it.actorKind }.eachCount()
        )
    }

    fun history(profileId: Id, module: String, recordId: Id): List<AuditEvent> =
        store.eventsFor(profileId, module, recordId)

    /** The most recent event that changed [field] on a record — used to show "last edited". */
    fun lastChangeOf(profileId: Id, module: String, recordId: Id, field: String): FieldChange? =
        store.eventsFor(profileId, module, recordId)
            .asSequence()
            .flatMap { it.changes.asSequence() }
            .firstOrNull { it.field == field && !it.isEmpty }

    /**
     * "What changed this week?" — a plain, ordered digest the assistant can read out loud.
     * Counts per module plus the handful of most recent events, so an answer stays short.
     */
    data class Digest(
        val fromMillis: Long,
        val toMillis: Long,
        val totalEvents: Int,
        val creates: Int,
        val updates: Int,
        val deletes: Int,
        val assistantWrites: Int,
        val byModule: Map<String, Int>,
        val highlights: List<AuditEvent>
    ) {
        fun isEmpty(): Boolean = totalEvents == 0
    }

    fun digest(profileId: Id, fromMillis: Long, toMillis: Long): Digest {
        val events = store.events(profileId).filter { it.createdAt in fromMillis..toMillis }
        return Digest(
            fromMillis = fromMillis,
            toMillis = toMillis,
            totalEvents = events.size,
            creates = events.count { it.action == AuditAction.CREATE.key },
            updates = events.count { it.action == AuditAction.UPDATE.key },
            deletes = events.count { it.action == AuditAction.DELETE.key },
            assistantWrites = events.count { it.actorKind == ActorKind.ASSISTANT },
            byModule = events.groupingBy { it.module }.eachCount(),
            highlights = events.sortedByDescending { it.createdAt }.take(5)
        )
    }
}

/**
 * Produces events from record diffs. The engine calls this on every mutation, so no write path can
 * forget the trail: there is one place that turns "record A became record B" into an event.
 */
object AuditRecorder {

    /**
     * Field-by-field diff of two snapshots of the same record.
     *
     * Snapshots are `List<Pair<String, String?>>` rather than the model classes so this works for
     * every entity (goal, budget, note, setting) without 20 overloads. Values are already formatted
     * for display, which is what History tabs show.
     */
    fun diff(before: List<Pair<String, String?>>, after: List<Pair<String, String?>>): List<FieldChange> {
        val b = before.toMap()
        val a = after.toMap()
        val keys = (b.keys + a.keys).toList().distinct()
        return keys.mapNotNull { k ->
            val bv = b[k]
            val av = a[k]
            if (bv == av) null else FieldChange(k, bv, av)
        }
    }

    fun event(
        profileId: Id,
        module: AuditModule,
        recordId: Id,
        action: AuditAction,
        userId: Id = 0L,
        actorKind: ActorKind = ActorKind.USER,
        changes: List<FieldChange> = emptyList(),
        note: String = "",
        createdAt: Long = 0L
    ): AuditEvent = AuditEvent(
        profileId = profileId,
        userId = userId,
        module = module.key,
        recordId = recordId,
        action = action.key,
        actorKind = actorKind,
        changes = changes,
        note = note,
        createdAt = createdAt
    )
}

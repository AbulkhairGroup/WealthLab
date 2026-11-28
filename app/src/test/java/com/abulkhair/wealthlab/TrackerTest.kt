import com.abulkhair.wealthlab.core.json.Json
import com.abulkhair.wealthlab.domain.tracker.*
import org.junit.Assert
import org.junit.Test

/** M26 — the append-only Tracker: diffs, history, filters, digest and backup round-trip. */
class TrackerTest {

    private val today = 1_765_000_000_000L
    private val day = 86_400_000L

    private fun store(): InMemoryAuditStore {
        val s = InMemoryAuditStore()
        // a realistic trail: a created budget, an assistant-confirmed expense, a system recurring run
        s.append(AuditRecorder.event(1, AuditModule.BUDGET, 10, AuditAction.CREATE, createdAt = today - 3 * day))
        s.append(
            AuditRecorder.event(
                1, AuditModule.TRANSACTION, 55, AuditAction.CREATE, actorKind = ActorKind.ASSISTANT,
                changes = listOf(FieldChange("amount", null, "80.00")), createdAt = today - 2 * day
            )
        )
        s.append(
            AuditRecorder.event(
                1, AuditModule.TRANSACTION, 55, AuditAction.UPDATE,
                changes = AuditRecorder.diff(
                    listOf("amount" to "80.00", "note" to "groceries", "category" to "food"),
                    listOf("amount" to "95.00", "note" to "groceries", "category" to "food")
                ),
                createdAt = today - day
            )
        )
        s.append(AuditRecorder.event(1, AuditModule.RECURRING, 7, AuditAction.CREATE, actorKind = ActorKind.SYSTEM, createdAt = today))
        // another profile must never leak (F7)
        s.append(AuditRecorder.event(2, AuditModule.TRANSACTION, 900, AuditAction.CREATE, createdAt = today))
        return s
    }

    @Test
    fun eventsAreAppendedAndNeverMutated() {
        val s = InMemoryAuditStore()
        val e = AuditRecorder.event(1, AuditModule.GOAL, 3, AuditAction.CREATE, createdAt = today)
        val id = s.append(e)
        Assert.assertTrue(id > 0)
        Assert.assertEquals(1, s.allEvents().size)
        // appending the same event object twice produces two rows: history is a log, not a set
        s.append(e)
        Assert.assertEquals(2, s.allEvents().size)
        // the store's API has no update/delete: append-only is structural, not a convention
        Assert.assertTrue(s.allEvents().all { it.id > 0 })
    }

    @Test
    fun historyIsScopedToTheRecordNewestFirst() {
        val engine = TrackerEngine(store())
        val history = engine.history(1, AuditModule.TRANSACTION.key, 55)
        Assert.assertEquals(2, history.size)
        Assert.assertEquals(AuditAction.UPDATE.key, history[0].action)
        Assert.assertEquals(AuditAction.CREATE.key, history[1].action)
        // and it is profile-scoped
        Assert.assertTrue(engine.history(2, AuditModule.TRANSACTION.key, 55).isEmpty())
    }

    @Test
    fun fieldDiffsShowBeforeAndAfter() {
        val engine = TrackerEngine(store())
        val change = engine.lastChangeOf(1, AuditModule.TRANSACTION.key, 55, "amount")
        Assert.assertNotNull(change)
        Assert.assertEquals("80.00", change!!.before)
        Assert.assertEquals("95.00", change.after)

        // The recorder only reports real changes: an edit that touches nothing yields no changes,
        // and the diff covers fields that appeared and disappeared, not just changed ones.
        val d = AuditRecorder.diff(
            listOf("a" to "1", "b" to null, "c" to "same"),
            listOf("a" to "2", "b" to "new", "c" to "same")
        )
        Assert.assertEquals(2, d.size)
        Assert.assertEquals(listOf("a", "b"), d.map { it.field })
        Assert.assertEquals(null, d[1].before)
        Assert.assertEquals("new", d[1].after)
    }

    @Test
    fun feedFiltersByModuleActorActionAndUser() {
        val engine = TrackerEngine(store())
        // profile isolation
        Assert.assertEquals(4, engine.feed(1).events.size)

        val tx = engine.feed(1, TrackerFilter(modules = setOf(AuditModule.TRANSACTION.key)))
        Assert.assertEquals(2, tx.events.size)
        Assert.assertEquals(mapOf("transaction" to 2), tx.byModule)

        val byActor = engine.feed(1, TrackerFilter(actors = setOf(ActorKind.ASSISTANT, ActorKind.SYSTEM)))
        Assert.assertEquals(2, byActor.events.size)
        // counts are computed on the FILTERED set, so they describe what the user is looking at
        Assert.assertEquals(mapOf(ActorKind.ASSISTANT to 1, ActorKind.SYSTEM to 1), byActor.byActor)

        val updates = engine.feed(1, TrackerFilter(actions = setOf(AuditAction.UPDATE.key)))
        Assert.assertEquals(1, updates.events.size)

        val record = engine.feed(1, TrackerFilter(recordId = 10))
        Assert.assertEquals(1, record.events.size)

        val windowed = engine.feed(1, TrackerFilter(fromMillis = today - day))
        Assert.assertEquals(2, windowed.events.size)

        val searched = engine.feed(1, TrackerFilter(text = "95.00"))
        Assert.assertEquals(1, searched.events.size)

        val none = engine.feed(1, TrackerFilter(modules = setOf(AuditModule.GOAL.key)))
        Assert.assertTrue(none.events.isEmpty())
    }

    @Test
    fun digestAnswersWhatChangedThisWeek() {
        val engine = TrackerEngine(store())
        val d = engine.digest(1, today - 7 * day, today)
        Assert.assertEquals(4, d.totalEvents)
        Assert.assertEquals(3, d.creates)
        Assert.assertEquals(1, d.updates)
        Assert.assertEquals(1, d.assistantWrites)
        Assert.assertEquals(2, d.byModule["transaction"])
        Assert.assertTrue(d.highlights.size <= 5)
        // newest first
        Assert.assertEquals(today, d.highlights[0].createdAt)
        Assert.assertFalse(d.isEmpty())

        val empty = engine.digest(1, today - 90 * day, today - 60 * day)
        Assert.assertTrue(empty.isEmpty())
    }

    @Test
    fun eventsRoundTripThroughBackupJson() {
        val original = AuditRecorder.event(
            3, AuditModule.ASSET, 12, AuditAction.STATUS, userId = 9, actorKind = ActorKind.SYSTEM,
            changes = listOf(FieldChange("closed", "false", "true"), FieldChange("note", null, "sold")),
            note = "closed on schedule", createdAt = today
        )
        val json = original.toJson().toJsonString()
        val parsed = AuditEvent.fromJson(Json.parse(json)!!)
        Assert.assertNotNull(parsed)
        Assert.assertEquals(original.copy(id = parsed!!.id), parsed)
        Assert.assertEquals(2, parsed.changes.size)
        Assert.assertEquals("sold", parsed.changes[1].after)
        Assert.assertEquals(ActorKind.SYSTEM, parsed.actorKind)
        // malformed input is skipped, never thrown at the restore path
        Assert.assertNull(AuditEvent.fromJson(Json.obj("module" to Json.str(""))))
        Assert.assertNotNull(AuditEvent.fromJson(Json.obj("module" to Json.str("budget"), "action" to Json.str("weird"))))
    }

    @Test
    fun everyModuleAndActionHasAStableKey() {
        AuditModule.entries.forEach { m ->
            Assert.assertTrue("${m.key} must be snake_case", m.key.matches(Regex("[a-z_]+")))
            Assert.assertEquals(m, AuditModule.ofKey(m.key))
        }
        AuditAction.entries.forEach { a ->
            Assert.assertEquals(a, AuditAction.ofKey(a.key))
        }
        Assert.assertNull(AuditModule.ofKey("nope"))
        // at least the modules the prompt names explicitly
        listOf("transaction", "debt", "loan", "asset", "goal", "budget", "project", "gameya", "recurring", "reminder", "note", "calculation", "export_schedule")
            .forEach { Assert.assertNotNull(it, AuditModule.ofKey(it)) }
    }
}

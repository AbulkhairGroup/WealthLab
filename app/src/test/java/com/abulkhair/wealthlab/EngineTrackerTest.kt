import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.domain.tracker.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test

/**
 * M26 wiring — the AccountingEngine itself writes the trail, so no UI path can produce a record
 * without a history. These tests walk one expense through create -> edit -> delete and check that
 * the three events exist, are append-only, and carry the before/after values a History tab shows.
 */
class EngineTrackerTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var audit: InMemoryAuditStore
    private lateinit var engine: AccountingEngine
    private var pid: Id = 0L
    private var cash: Id = 0L
    private val now = 1_790_000_000_000L

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        audit = InMemoryAuditStore()
        engine = AccountingEngine(store, audit, { 42L }) { now }
        val user = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        pid = store.insertProfile(Profile(userId = user, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 100_000L))
    }

    private fun food(): Id = engine.categoryByName(pid, "seed_food")!!.id

    private fun expense(amount: Long): Id = engine.record(
        TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE, amountMinor = amount,
            categoryId = food(), note = "lunch", dateMillis = now)
    ).transactionIds.first()

    @Test
    fun createEditDeleteAllLandInTheTrail() {
        val txId = expense(5_000L)
        var history = TrackerEngine(audit).history(pid, AuditModule.TRANSACTION.key, txId)
        Assert.assertEquals(1, history.size)
        Assert.assertEquals(AuditAction.CREATE.key, history[0].action)
        Assert.assertEquals(ActorKind.USER, history[0].actorKind)
        Assert.assertEquals(42L, history[0].userId)
        // the create event carries every field with an "after" value and no "before"
        Assert.assertTrue(history[0].changes.any { it.field == "amountMinor" && it.before == null && it.after == "5000" })

        engine.updateTransaction(txId, TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE,
            amountMinor = 7_500L, categoryId = food(), note = "lunch", dateMillis = now))
        history = TrackerEngine(audit).history(pid, AuditModule.TRANSACTION.key, txId)
        Assert.assertEquals(2, history.size)
        val edit = history.first { it.action == AuditAction.UPDATE.key }
        val amountChange = edit.changes.first { it.field == "amountMinor" }
        Assert.assertEquals("5000", amountChange.before)
        Assert.assertEquals("7500", amountChange.after)

        engine.deleteTransaction(txId)
        history = TrackerEngine(audit).history(pid, AuditModule.TRANSACTION.key, txId)
        Assert.assertEquals(3, history.size)
        // append-only: the trail outlives the record it describes
        Assert.assertEquals(AuditAction.DELETE.key, history[0].action)
        Assert.assertNull(store.transaction(txId))
        Assert.assertTrue(history[0].changes.all { it.after == null })
    }

    @Test
    fun borrowingRecordsBothTheTransactionAndTheLiability() {
        val result = engine.borrow(pid, cash, 300_000L, "Ahmed", note = "rent", dateMillis = now)
        val events = audit.events(pid)
        Assert.assertTrue(events.any { it.module == AuditModule.DEBT.key && it.action == AuditAction.CREATE.key && it.recordId == result.debtId })
        Assert.assertTrue(events.any { it.module == AuditModule.TRANSACTION.key && it.action == AuditAction.CREATE.key })
        // and nothing leaked into another profile's feed
        Assert.assertTrue(audit.events(999L).isEmpty())
    }

    @Test
    fun anEditThatChangesNothingWritesNoEvent() {
        val txId = expense(5_000L)
        val before = audit.events(pid).size
        engine.updateTransaction(txId, TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE,
            amountMinor = 5_000L, categoryId = food(), note = "lunch", dateMillis = now))
        // same values => no diff => no noise in the History tab
        Assert.assertEquals(before, audit.events(pid).size)
    }

    @Test
    fun theEngineStillWorksWithoutATrail() {
        // the audit store is optional, so previews and pure engine tests are unaffected
        val silent = AccountingEngine(store) { now }
        val txId = silent.record(TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE,
            amountMinor = 1_000L, categoryId = food(), note = "x", dateMillis = now)).transactionIds.first()
        Assert.assertTrue(txId > 0)
        Assert.assertTrue(audit.events(pid).isEmpty())
    }
}

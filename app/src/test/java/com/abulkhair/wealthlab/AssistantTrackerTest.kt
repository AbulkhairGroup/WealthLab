import com.abulkhair.wealthlab.domain.assistant.AssistantEngine
import com.abulkhair.wealthlab.domain.assistant.Intent
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.domain.tracker.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test

/** M26 -> assistant: «إيه اللي اتغير الأسبوع ده؟» answers from the Tracker, honestly. */
class AssistantTrackerTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var audit: InMemoryAuditStore
    private lateinit var engine: AccountingEngine
    private lateinit var assistant: AssistantEngine
    private var pid: Id = 0L
    private var cash: Id = 0L
    private var now = 1_790_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        audit = InMemoryAuditStore()
        engine = AccountingEngine(store, audit) { now }
        val user = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        pid = store.insertProfile(Profile(userId = user, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 100_000L))
        assistant = AssistantEngine(store, engine, "EGP", { Gold.defaultPrices() }, TrackerEngine(audit)) { now }
    }

    private fun expense(amount: Long, note: String = "x") = engine.record(
        TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE, amountMinor = amount,
            categoryId = engine.categoryByName(pid, "seed_food")!!.id, note = note, dateMillis = now)
    )

    @Test
    fun whatChangedIsAnsweredFromTheTrail() {
        expense(5_000L)
        expense(2_500L)
        engine.borrow(pid, cash, 100_000L, "Ahmed")
        val answer = assistant.answer("إيه اللي اتغير الأسبوع ده؟", pid)
        Assert.assertEquals(Intent.WHAT_CHANGED, answer.intent)
        Assert.assertFalse(answer.missingData)
        // 3 transactions created + the debt row = 4 trail events
        Assert.assertTrue(answer.ar, answer.ar.contains("4"))
        Assert.assertTrue(answer.en, answer.en.contains("4"))
        // the breakdown is per module, so "where" is answerable, not only "how many"
        Assert.assertTrue(answer.breakdown.any { it.labelEn == "transaction" })
        Assert.assertTrue(answer.breakdown.any { it.labelEn == "debt" })
    }

    @Test
    fun assistantWritesAreCalledOutSeparately() {
        // an assistant-confirmed write is tagged ASSISTANT and the answer says so
        audit.append(
            AuditRecorder.event(pid, AuditModule.TRANSACTION, 999, AuditAction.CREATE,
                actorKind = ActorKind.ASSISTANT, createdAt = now - day)
        )
        val answer = assistant.answer("what changed this week?", pid)
        Assert.assertEquals(Intent.WHAT_CHANGED, answer.intent)
        Assert.assertTrue(answer.en, answer.en.contains("written by me"))
    }

    @Test
    fun emptyWeekSaysSoInsteadOfInventing() {
        val answer = assistant.answer("what changed", pid)
        Assert.assertEquals(Intent.WHAT_CHANGED, answer.intent)
        Assert.assertTrue(answer.en, answer.en.contains("Nothing changed"))
        Assert.assertTrue(answer.breakdown.isEmpty())
    }

    @Test
    fun withoutATrackerTheAssistantAdmitsIt() {
        val noTracker = AssistantEngine(store, engine, "EGP", { Gold.defaultPrices() }) { now }
        val answer = noTracker.answer("what changed", pid)
        Assert.assertEquals(Intent.WHAT_CHANGED, answer.intent)
        Assert.assertTrue(answer.missingData)
    }
}

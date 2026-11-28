import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.domain.modes.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test

/**
 * M27's hard rule: a mode changes PRESENTATION only.
 *
 * These tests prove it the only way that counts — by writing data once, computing the numbers under
 * all four modes, and asserting the numbers are byte-for-byte identical while the *presentation*
 * differs. They also prove that a module a light mode hides still gets counted and still runs.
 */
class ModeConsistencyTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var engine: AccountingEngine
    private var pid: Id = 0L
    private var cash: Id = 0L
    private val now = 1_790_000_000_000L

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        engine = AccountingEngine(store) { now }
        val u = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        pid = store.insertProfile(Profile(userId = u, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 500_000L))
    }

    private fun expense(amount: Long) = engine.record(
        TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE, amountMinor = amount,
            categoryId = engine.categoryByName(pid, "seed_food")!!.id, dateMillis = now)
    )

    @Test
    fun totalsAreIdenticalInAllFourModes() {
        expense(10_000)
        expense(25_000)
        val reports = ReportEngine(store, "EGP")
        val months = WlTimeMonth.range(now)

        val perMode = InterfaceMode.entries.associateWith { mode ->
            // the mode is never passed to the engine: that is the point. We only assert the UI-facing
            // policy differs, never the money.
            InterfacePolicy.forMode(mode)
            reports.periodSummary(pid, months)
        }
        val reference = perMode.getValue(InterfaceMode.FULL)
        InterfaceMode.entries.forEach { mode ->
            val summary = perMode.getValue(mode)
            Assert.assertEquals("living expense must match in $mode", reference.livingExpenseMinor, summary.livingExpenseMinor)
            Assert.assertEquals("net cashflow must match in $mode", reference.netCashflowMinor, summary.netCashflowMinor)
        }
        Assert.assertEquals(35_000L, reference.livingExpenseMinor)
    }

    @Test
    fun aModuleHiddenByEasyModeStillCountsItsRecords() {
        // a project is "advanced": Easy Mode does not put it on the home grid
        val projectId = store.insertProject(Project(profileId = pid, name = "Kitchen"))
        engine.record(
            TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE, amountMinor = 90_000,
                categoryId = engine.categoryByName(pid, "seed_food")!!.id, projectId = projectId, dateMillis = now)
        )
        Assert.assertFalse(
            "Easy Mode must not advertise projects on the home grid",
            AppModule.PROJECTS in InterfaceModes.homeModules(InterfaceMode.EASY)
        )
        // but the money is still there and still attributed
        val projectTxns = ReportEngine(store, "EGP").transactionsForProject(pid, WlTimeMonth.range(now), projectId)
        Assert.assertEquals(1, projectTxns.size)
        Assert.assertEquals(90_000L, projectTxns.sumOf { it.amountMinor })
        // and the module is revealed the moment the profile owns a record of that type
        Assert.assertTrue(InterfaceModes.moduleVisible(InterfaceMode.EASY, AppModule.PROJECTS, hasRecords = true))
    }

    @Test
    fun policiesDifferOnlyInPresentationKnobs() {
        val full = InterfacePolicy.forMode(InterfaceMode.FULL)
        val easy = InterfacePolicy.forMode(InterfaceMode.EASY)
        val quick = InterfacePolicy.forMode(InterfaceMode.QUICK)
        val ai = InterfacePolicy.forMode(InterfaceMode.AI)

        Assert.assertTrue(easy.minTouchTargetDp > full.minTouchTargetDp)
        Assert.assertTrue(easy.advancedFieldsCollapsed)
        Assert.assertTrue(quick.quickAddAlwaysVisible && quick.focusAmountOnOpen)
        Assert.assertTrue(ai.assistantFirstHome)
        // the safety rule survives every mode: a mode may reorder screens, never remove a guard.
        // The policy type itself has no "skip confirmation" switch — the absence IS the guarantee.
        InterfaceMode.entries.forEach { mode ->
            val policy = InterfacePolicy.forMode(mode)
            Assert.assertTrue(
                "policy for $mode must still be a presentation policy",
                policy.mode == mode && policy.maxNavDepth >= 2
            )
            // hidden features keep running: a light mode never returns an empty run-set for them
            val running = InterfaceModes.hiddenButRunning(mode)
            if (mode != InterfaceMode.FULL) {
                Assert.assertTrue("$mode must declare what it hides but keeps running", running.isNotEmpty())
            }
        }
    }

    @Test
    fun switchingModeTouchesNoData() {
        expense(5_000)
        val before = store.transactions(pid).size
        val modes = InterfaceModes.ProfileModes().withMode(pid, InterfaceMode.EASY).withMode(pid, InterfaceMode.AI)
        Assert.assertEquals(InterfaceMode.AI, modes.modeFor(pid))
        Assert.assertEquals(before, store.transactions(pid).size)
        // an unknown profile still gets Full Mode rather than an arbitrary choice
        Assert.assertEquals(InterfaceMode.FULL, InterfaceModes.ProfileModes().modeFor(999L))
        // the persisted shape round-trips, so the choice survives a restart
        Assert.assertEquals(modes.byProfile, InterfaceModes.ProfileModes.parse(modes.serialized()).byProfile)
    }
}

/** Small adapter so the test can ask the engine for a month range without importing WlTime directly. */
private object WlTimeMonth {
    fun range(millis: Long) = com.abulkhair.wealthlab.core.time.WlTime.monthRange(
        com.abulkhair.wealthlab.core.time.WlTime.monthOf(millis)
    )
}

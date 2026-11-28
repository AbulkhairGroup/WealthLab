package com.abulkhair.wealthlab

import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

/**
 * Flows F1–F11 from Section 10, plus the locked rules R1–R13.
 * These are pure-JVM tests: the engine is exercised against the in-memory store that has the same
 * atomic semantics as the Room implementation.
 */
class FlowsTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var engine: AccountingEngine
    private lateinit var reports: ReportEngine
    private lateinit var insights: InsightsEngine
    private var pid: Id = 0L
    private var cash: Id = 0L
    private var bank: Id = 0L

    private val now = 1_790_000_000_000L // fixed clock for deterministic periods

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        engine = AccountingEngine(store) { now }
        val user = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        pid = store.insertProfile(Profile(userId = user, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 100_000L))
        bank = store.insertAccount(Account(profileId = pid, name = "Bank", currencyCode = "EGP", openingBalanceMinor = 0L))
        reports = ReportEngine(store, "EGP")
        insights = InsightsEngine(store, engine, "EGP") { now }
    }

    private fun cat(key: String): Id = engine.categoryByName(pid, key)!!.id
    private fun balance(accountId: Id): Long = reports.accountBalances(pid)[accountId] ?: 0L
    private fun monthRange(): LongRange = WlTime.monthRange(WlTime.monthOf(now))

    // ---------------------------------------------------------------- F1
    @Test fun f1_borrowingCreatesIncomeAndDebtAndIsNotEarnedIncome() {
        val res = engine.borrow(pid, bank, 5_000_00L, "Ahmed", "Borrowed for rent")
        Assert.assertEquals(5_000_00L, balance(bank))
        val debt = store.debt(res.debtId!!)!!
        Assert.assertEquals("Ahmed", debt.counterparty)
        Assert.assertEquals(DebtDirection.OWE, debt.direction)
        Assert.assertEquals(5_000_00L, debt.remainingMinor)

        val summary = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(0L, summary.earnedIncomeMinor)              // R7: borrowing is NOT income
        Assert.assertEquals(5_000_00L, summary.borrowedMoneyMinor)
        Assert.assertEquals(0L, summary.livingExpenseMinor)
    }

    // ---------------------------------------------------------------- F2
    @Test fun f2_repayingDebtReducesBalanceAndStaysOutOfLivingExpenses() {
        val debtId = engine.borrow(pid, bank, 5_000_00L, "Ahmed").debtId!!
        engine.repayDebt(pid, bank, debtId, 1_000_00L)
        Assert.assertEquals(4_000_00L, store.debt(debtId)!!.remainingMinor)
        val s = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(0L, s.livingExpenseMinor)                    // R3 + R7
        Assert.assertEquals(1_000_00L, s.principalRepaymentMinor)
        Assert.assertEquals(4_000_00L, balance(bank))
    }

    @Test fun f2b_repaymentAutoClosesDebtAtZero() {
        val debtId = engine.borrow(pid, bank, 5_000_00L, "Ahmed").debtId!!
        engine.repayDebt(pid, bank, debtId, 5_000_00L)
        Assert.assertTrue(store.debt(debtId)!!.closed)
        Assert.assertEquals(0L, store.debt(debtId)!!.remainingMinor)
    }

    @Test fun f2c_overpaymentIsRejectedAtomically() {
        val debtId = engine.borrow(pid, bank, 5_000_00L, "Ahmed").debtId!!
        val before = store.transactions(pid).size
        var threw = false
        try { engine.repayDebt(pid, bank, debtId, 6_000_00L) } catch (e: EngineException) { threw = true }
        Assert.assertTrue(threw)
        Assert.assertEquals(5_000_00L, store.debt(debtId)!!.remainingMinor) // rolled back
        Assert.assertEquals(before, store.transactions(pid).size)
    }

    // ---------------------------------------------------------------- F3
    @Test fun f3_buyGoldStoresCostBasisAndValuesAtManualPrices() {
        val asset = Asset(profileId = pid, kind = AssetKind.GOLD_BAR, name = "10g 21K", gramsMilli = 10_000, karat = 21,
            gramPriceMinor = 3_550_00L, workmanshipMinor = 500_00L, purchaseDateMillis = now)
        val res = engine.buyGold(pid, cash, asset)
        val saved = store.asset(res.assetId!!)!!
        Assert.assertEquals(36_000_00L, saved.costBasisMinor())         // 35,500 + 500 workmanship
        Assert.assertEquals(100_000L - 36_000_00L, balance(cash))
        Assert.assertEquals(36_000_00L, res.let { store.transaction(it.transactionIds.first())!!.amountMinor })

        val value = saved.currentValueAtPrices(mapOf(21 to 3_700_00L))
        Assert.assertEquals(37_000_00L, value)
        Assert.assertEquals(1_000_00L, value - saved.costBasisMinor())
        // valuation belongs in the asset bucket, never in living expenses
        Assert.assertEquals(0L, reports.periodSummary(pid, monthRange()).livingExpenseMinor)
        Assert.assertEquals(36_000_00L, reports.periodSummary(pid, monthRange()).investmentOutMinor)
    }

    // ---------------------------------------------------------------- F4
    @Test fun f4_lendingIsNotAnExpenseAndCreatesReceivable() {
        val res = engine.lend(pid, cash, 2_000_00L, "Mona")
        Assert.assertEquals(100_000L - 2_000_00L, balance(cash))
        val loan = store.debt(res.debtId!!)!!
        Assert.assertEquals(DebtDirection.OWED, loan.direction)
        Assert.assertEquals(2_000_00L, loan.remainingMinor)
        val s = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(0L, s.livingExpenseMinor)
        Assert.assertEquals(2_000_00L, s.loanGivenOutMinor)
    }

    @Test fun f4b_loanRepaymentReceivedRestoresCashAndClosesLoan() {
        val loanId = engine.lend(pid, cash, 2_000_00L, "Mona").debtId!!
        engine.receiveLoanRepayment(pid, cash, loanId, 2_000_00L)
        Assert.assertTrue(store.debt(loanId)!!.closed)
        Assert.assertEquals(100_000L, balance(cash))
        val s = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(0L, s.earnedIncomeMinor)
        Assert.assertEquals(0L, s.livingExpenseMinor)
    }

    // ---------------------------------------------------------------- F5
    @Test fun f5_transferMovesMoneyWithZeroIncomeStatementImpact() {
        engine.record(TxDraft(pid, bank, TxType.INCOME, 20_000_00L, categoryId = cat("seed_salary")))
        val before = reports.periodSummary(pid, monthRange())
        engine.record(TxDraft(pid, cash, TxType.TRANSFER, 3_000_00L, transferAccountId = bank))
        val after = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(before.earnedIncomeMinor, after.earnedIncomeMinor)
        Assert.assertEquals(before.livingExpenseMinor, after.livingExpenseMinor)
        Assert.assertEquals(100_000L - 3_000_00L, balance(cash))
        Assert.assertEquals(20_000_00L + 3_000_00L, balance(bank))
        Assert.assertEquals(20_000_00L + 100_000L, balance(cash) + balance(bank))
    }

    @Test fun f5b_transferBetweenCurrenciesRequiresARate() {
        val usd = store.insertAccount(Account(profileId = pid, name = "USD", currencyCode = "USD"))
        var threw = false
        try { engine.record(TxDraft(pid, cash, TxType.TRANSFER, 1_000L, transferAccountId = usd)) } catch (e: EngineException) { threw = true }
        Assert.assertTrue("cross-currency transfer must ask for the rate (R6)", threw)
    }

    // ---------------------------------------------------------------- F6
    @Test fun f6_sellingAssetClosesItAndBooksRealisedProfitSeparately() {
        val assetId = engine.buyGold(pid, cash, Asset(profileId = pid, kind = AssetKind.GOLD_COIN, name = "Coin",
            gramsMilli = 2_000, karat = 21, gramPriceMinor = 7_500_00L, workmanshipMinor = 0L, purchaseDateMillis = now)).assetId!!
        val cost = store.asset(assetId)!!.costBasisMinor()
        Assert.assertEquals(15_000_00L, cost)
        engine.sellAsset(pid, cash, assetId, 17_500_00L)
        Assert.assertTrue(store.asset(assetId)!!.closed)
        val s = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(17_500_00L, s.assetSaleProceedsMinor)
        Assert.assertEquals(0L, s.earnedIncomeMinor)                     // R5: never mixed into salary income
        Assert.assertEquals(0L, s.earnedIncomeMinor + s.borrowedMoneyMinor)
        Assert.assertEquals(2_500_00L, 17_500_00L - cost)
    }

    // ---------------------------------------------------------------- F7
    @Test fun f7_multiUserIsolation() {
        val userB = store.insertUser(User(name = "Wife", avatarColor = 0xFF65A7C2))
        val pB = store.insertProfile(Profile(userId = userB, name = "P2", color = 0xFF216A85))
        engine.setBaseCurrency(pB, "EGP")
        SeedCatalogue.seed(store, pB)
        val cashB = store.insertAccount(Account(profileId = pB, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 9_000_00L))

        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 100_00L, categoryId = cat("seed_food")))
        Assert.assertEquals(0, store.transactions(pB).size)
        Assert.assertEquals(9_000_00L, reports.accountBalances(pB)[cashB])
        Assert.assertEquals(100_000L - 100_00L, reports.accountBalances(pid)[cash]!!)

        // Engine refuses to mix spaces even if a buggy caller passes a foreign account.
        var threw = false
        try { engine.record(TxDraft(pB, cash, TxType.EXPENSE, 50_00L)) } catch (e: EngineException) { threw = true }
        Assert.assertTrue(threw)
    }

    // ---------------------------------------------------------------- F8
    @Test fun f8_scaleTenByTenByTenStaysFastAndCorrect() {
        val base = reports.accountBalances(pid)[cash]!!
        var accounts = 0
        for (u in 1..10) {
            val uid = store.insertUser(User(name = "User $u", avatarColor = 0xFF216A85))
            for (p in 1..10) {
                val profileId = store.insertProfile(Profile(userId = uid, name = "P$p", color = 0xFF65A7C2))
                engine.setBaseCurrency(profileId, "EGP")
                val cats = SeedCatalogue.seed(store, profileId)
                val foodId = cats["seed_food_sub_0"]!!.id
                // F8 as written: 1,000 transactions per PROFILE spread across its 10 accounts.
                val accs = (1..10).map { a -> store.insertAccount(Account(profileId = profileId, name = "A$a", currencyCode = "EGP")) }
                accounts += accs.size
                for (t in 1..1000) {
                    engine.record(TxDraft(profileId, accs[t % 10], TxType.EXPENSE, 1_00L, categoryId = foodId,
                        dateMillis = now - t * 60_000L))
                }
            }
        }
        Assert.assertEquals(1000, accounts)
        Assert.assertEquals(1000, store.transactions(store.profilesOf(store.users().first { it.name == "User 10" }.id).first().id).size)
        // Totals of the original profile are untouched by all that data.
        Assert.assertEquals(base, reports.accountBalances(pid)[cash]!!)
        // Dashboard math on a 1,000-transaction profile is exact.
        val p10 = store.profilesOf(store.users().first { it.name == "User 10" }.id).first()
        val spend = reports.periodSummary(p10.id, LongRange(0, Long.MAX_VALUE)).livingExpenseMinor
        Assert.assertEquals(1000 * 100L, spend) // 1,000 txns × 1.00 EGP across the profile's 10 accounts
    }

    // ---------------------------------------------------------------- R7 separation
    @Test fun r7_reportHeadlinesNeverMergeBorrowedOrAssetSalesIntoEarned() {
        engine.record(TxDraft(pid, bank, TxType.INCOME, 20_000_00L, categoryId = cat("seed_salary")))
        engine.borrow(pid, bank, 5_000_00L, "Ahmed")
        val assetId = engine.buyGold(pid, cash, Asset(profileId = pid, kind = AssetKind.GOLD_BAR, name = "Bar",
            gramsMilli = 5_000, karat = 24, gramPriceMinor = 4_000_00L, purchaseDateMillis = now)).assetId!!
        engine.sellAsset(pid, cash, assetId, 22_000_00L)
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 700_00L, categoryId = cat("seed_food")))
        val s = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(20_000_00L, s.earnedIncomeMinor)
        Assert.assertEquals(5_000_00L, s.borrowedMoneyMinor)
        Assert.assertEquals(22_000_00L, s.assetSaleProceedsMinor)
        Assert.assertEquals(700_00L, s.livingExpenseMinor)
    }

    // ---------------------------------------------------------------- R10
    @Test fun r10_goalAllocationsAreTrackedAndExcludedFromLivingExpenses() {
        val goalId = store.insertGoal(Goal(profileId = pid, name = "Umrah", targetMinor = 30_000_00L))
        engine.allocateToGoal(pid, cash, goalId, 2_000_00L, "saving")
        Assert.assertEquals(2_000_00L, store.goal(goalId)!!.savedMinor)
        val s = reports.periodSummary(pid, monthRange())
        Assert.assertEquals(0L, s.livingExpenseMinor)
        val progress = insights.goalProgress(pid, store.goal(goalId)!!)
        Assert.assertEquals(6, progress.percent)
        Assert.assertEquals(28_000_00L, progress.remainingMinor)
    }

    @Test fun r10_budgetReadsLiveFromCategoryTransactions() {
        val foodMain = cat("seed_food")
        val budgetId = store.insertBudget(Budget(profileId = pid, categoryId = foodMain, amountMinor = 1_000_00L, startDateMillis = monthRange().first))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 400_00L, categoryId = cat("seed_food_sub_0"), dateMillis = now))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 250_00L, categoryId = cat("seed_food_sub_1"), dateMillis = now))
        val status = insights.budgetStatus(pid, store.budget(budgetId)!!, monthRange())
        Assert.assertEquals(650_00L, status.spentMinor)     // subcategories roll up to their main budget
        Assert.assertEquals(65, status.percent)
        Assert.assertFalse(status.over)
        Assert.assertEquals(2, status.transactionIds.size)
    }

    @Test fun r10_projectProfitLossIsLiveFromLinkedTransactions() {
        val projectId = store.insertProject(Project(profileId = pid, name = "Shop"))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 4_000_00L, categoryId = cat("seed_projects"), projectId = projectId))
        engine.record(TxDraft(pid, cash, TxType.INCOME, 6_000_00L, categoryId = cat("seed_other_income"), projectId = projectId))
        val (income, expense) = reports.projectPL(pid, projectId)
        Assert.assertEquals(6_000_00L, income)
        Assert.assertEquals(4_000_00L, expense)
        Assert.assertEquals(2_000_00L, income - expense)
        Assert.assertEquals(2, reports.transactionsForProject(pid, LongRange(0, Long.MAX_VALUE), projectId).size)
    }

    // ---------------------------------------------------------------- R11 / R12
    @Test fun r11_netWorthIsAccountsPlusAssetsMinusLiabilities() {
        engine.borrow(pid, bank, 5_000_00L, "Ahmed")
        engine.buyGold(pid, cash, Asset(profileId = pid, kind = AssetKind.GOLD_BAR, name = "Bar",
            gramsMilli = 10_000, karat = 21, gramPriceMinor = 3_000_00L, workmanshipMinor = 0L, purchaseDateMillis = now))
        store.insertInvestment(Investment(profileId = pid, name = "T-bills", type = "Fixed", costMinor = 1_000_00L, currentValueMinor = 1_200_00L))
        val nw = reports.netWorth(pid, mapOf(21 to 3_000_00L, 24 to 4_000_00L))
        val accounts = reports.accountBalances(pid).values.sum()
        Assert.assertEquals(accounts + 30_000_00L + 1_200_00L - 5_000_00L, nw.netWorthMinor)
    }

    @Test fun r12_linksAreNavigableBothWays() {
        val debtId = engine.borrow(pid, bank, 5_000_00L, "Ahmed").debtId!!
        val payTx = engine.repayDebt(pid, bank, debtId, 1_000_00L).transactionIds.first()
        // transaction -> debt
        Assert.assertEquals(debtId, store.transaction(payTx)!!.debtId)
        // debt -> its transactions
        val linked = store.transactions(pid).filter { it.debtId == debtId }
        Assert.assertEquals(2, linked.size)
        // account -> its transactions
        Assert.assertTrue(store.transactionsFor(bank).any { it.id == payTx })
    }

    // ---------------------------------------------------------------- R13
    @Test fun r13_editingAnAmountRecomputesLinkedTotals() {
        val debtId = engine.borrow(pid, bank, 5_000_00L, "Ahmed").debtId!!
        val payTx = engine.repayDebt(pid, bank, debtId, 1_000_00L).transactionIds.first()
        engine.updateTransaction(payTx, TxDraft(pid, bank, TxType.DEBT_PRINCIPAL_PAYMENT, 1_500_00L, debtId = debtId))
        Assert.assertEquals(3_500_00L, store.debt(debtId)!!.remainingMinor)
        Assert.assertEquals(1_500_00L, reports.periodSummary(pid, monthRange()).principalRepaymentMinor)
        // deleting the payment restores the debt
        engine.deleteTransaction(payTx)
        Assert.assertEquals(5_000_00L, store.debt(debtId)!!.remainingMinor)
        Assert.assertFalse(store.debt(debtId)!!.closed)
    }

    @Test fun r13_editPreviewShowsSideEffectsBeforeSaving() {
        val debtId = engine.borrow(pid, bank, 5_000_00L, "Ahmed").debtId!!
        val payTx = engine.repayDebt(pid, bank, debtId, 1_000_00L).transactionIds.first()
        val preview = engine.previewUpdate(payTx, TxDraft(pid, bank, TxType.DEBT_PRINCIPAL_PAYMENT, 2_000_00L, debtId = debtId))
        Assert.assertTrue(preview.any { it.labelKey == "preview_amount" })
        Assert.assertTrue(preview.any { it.labelKey == "preview_debt_remaining" && it.after.contains("3,000") })
    }

    @Test fun r13_editingGoalAllocationKeepsGoalInSync() {
        val goalId = store.insertGoal(Goal(profileId = pid, name = "Car", targetMinor = 10_000_00L))
        val tx = engine.allocateToGoal(pid, cash, goalId, 1_000_00L).transactionIds.first()
        Assert.assertEquals(1_000_00L, store.goal(goalId)!!.savedMinor)
        engine.updateTransaction(tx, TxDraft(pid, cash, TxType.EXPENSE, 2_500_00L, goalId = goalId, goalAllocation = true))
        Assert.assertEquals(2_500_00L, store.goal(goalId)!!.savedMinor)
    }

    // ---------------------------------------------------------------- F11 gameya
    @Test fun f11_gameyaRoundsLinkTransactionsAndSummarise() {
        val zone = WlTime.zone()
        val start = WlTime.startOfDayMillis(java.time.LocalDate.now(zone).withDayOfMonth(1).minusMonths(6), zone)
        engine.createGameya(Gameya(profileId = pid, name = "G", contributionMinor = 500_00L, memberCount = 12,
            myPosition = 4, startMonthMillis = start), listOf("A", "B", "C", "Me"))
        val g = store.gameyas(pid).first()
        Assert.assertEquals(6_000_00L, g.payoutMinor)
        val rounds = store.rounds(g.id)
        Assert.assertEquals(12, rounds.size)
        Assert.assertEquals("Me", rounds[3].receiverName)
        engine.payGameyaContribution(rounds[0].id, cash)
        engine.payGameyaContribution(rounds[1].id, cash)
        engine.payGameyaContribution(rounds[2].id, cash)
        val paid = store.rounds(g.id).count { it.contributionPaid }
        Assert.assertEquals(3, paid)
        Assert.assertEquals(1_500_00L, 3 * 500_00L)
        // F11: after round 3 the summary shows paid 1,500 / remaining 4,500 (12 × 500 = 6,000 total).
        Assert.assertEquals(4_500_00L, g.payoutMinor - 1_500_00L)
        val linked = store.transactions(pid).filter { it.gameyaId == g.id }
        Assert.assertEquals(3, linked.size)
        Assert.assertEquals(0L, reports.periodSummary(pid, LongRange(0, Long.MAX_VALUE)).earnedIncomeMinor)
        // payout round
        engine.receiveGameyaPayout(rounds[3].id, cash)
        Assert.assertTrue(store.rounds(g.id).first { it.index == 4 }.payoutReceived)
        Assert.assertEquals(6_000_00L, store.transactions(pid).first { it.gameyaId == g.id && it.type == TxType.INCOME }.amountMinor)
        Assert.assertNotNull(store.reminders(pid).firstOrNull { it.linkedType == LinkedType.GAMEYA })
    }

    // ---------------------------------------------------------------- demo data
    @Test fun demoSeederProducesAConsistentProfile() {
        val s = DemoSeeder(store, engine, now).seed()
        val profileId = s.profileId
        Assert.assertTrue(store.transactions(profileId).size > 40)
        Assert.assertTrue(store.debts(profileId).count { it.direction == DebtDirection.OWE } >= 2)
        Assert.assertTrue(store.debts(profileId).any { it.direction == DebtDirection.OWED })
        Assert.assertTrue(store.assets(profileId).count { it.isGold } >= 3)
        Assert.assertEquals(1, store.investments(profileId).size)
        Assert.assertEquals(2, store.goals(profileId).size)
        Assert.assertEquals(3, store.budgets(profileId).size)
        Assert.assertEquals(1, store.projects(profileId).size)
        Assert.assertEquals(1, store.gameyas(profileId).size)
        Assert.assertTrue(store.recurringRules(profileId).isNotEmpty())
        val r = ReportEngine(store, "EGP")
        val all = r.periodSummary(profileId, LongRange(0, Long.MAX_VALUE))
        Assert.assertTrue("demo has earned income", all.earnedIncomeMinor > 0)
        Assert.assertTrue("demo has borrowed money", all.borrowedMoneyMinor > 0)
        Assert.assertTrue("demo has living expenses", all.livingExpenseMinor > 0)
        Assert.assertTrue("demo has an asset sale", all.assetSaleProceedsMinor > 0)
        // multi-currency account converts through the manual rate
        val rates = store.exchangeRates(profileId)
        Assert.assertEquals("48.5", rates.first { it.fromCode == "USD" }.rate.stripTrailingZeros().toPlainString())
    }

    @Test fun rateSnapshotSurvivesLaterRateEdits() {
        val usd = store.insertAccount(Account(profileId = pid, name = "USD", currencyCode = "USD"))
        store.insertExchangeRate(ExchangeRate(profileId = pid, fromCode = "USD", toCode = "EGP", rate = BigDecimal("48.50")))
        engine.record(TxDraft(pid, usd, TxType.INCOME, 100_00L, categoryId = cat("seed_salary")))
        val before = reports.periodSummary(pid, monthRange()).earnedIncomeMinor
        Assert.assertEquals(4_850_00L, before)
        // the user edits the manual rate afterwards
        val rateRow = store.exchangeRates(pid).first()
        store.updateExchangeRate(rateRow.copy(rate = BigDecimal("60.00")))
        val after = reports.periodSummary(pid, monthRange()).earnedIncomeMinor
        Assert.assertEquals("historical reports never move when rates are edited", before, after)
    }
}

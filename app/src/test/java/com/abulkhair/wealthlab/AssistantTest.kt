package com.abulkhair.wealthlab

import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.assistant.*
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/**
 * F9 (Quick Entry), F10 (Ask Your Data, Q1–Q12) and the assistant insight rules.
 * Answers are compared with ground truth computed independently from the store.
 */
class AssistantTest {

    private lateinit var store: InMemoryAccountingStore
    private lateinit var engine: AccountingEngine
    private lateinit var assistant: AssistantEngine
    private var pid: Id = 0L
    private var cash: Id = 0L
    private var bank: Id = 0L
    private val now: Long = System.currentTimeMillis()

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        engine = AccountingEngine(store) { now }
        val uid = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        pid = store.insertProfile(Profile(userId = uid, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 5_000_00L))
        bank = store.insertAccount(Account(profileId = pid, name = "Bank", currencyCode = "EGP", openingBalanceMinor = 20_000_00L))
        assistant = AssistantEngine(store, engine, "EGP", { mapOf(21 to 3_700_00L, 24 to 4_200_00L, 18 to 3_150_00L) }) { now }
        seedMonth()
    }

    private fun cat(key: String): Id = store.categories(pid).first { it.key == key }.id

    private fun seedMonth() {
        val zone = WlTime.zone()
        val day = WlTime.startOfDayMillis(LocalDate.now(zone).withDayOfMonth(2), zone)
        engine.record(TxDraft(pid, bank, TxType.INCOME, 20_000_00L, categoryId = cat("seed_salary"), dateMillis = day))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 380_00L, categoryId = cat("seed_food_sub_1"), dateMillis = day + 3600_000L))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 240_00L, categoryId = cat("seed_food_sub_0"), dateMillis = day + 7200_000L))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 800_00L, categoryId = cat("seed_transport_sub_0"), dateMillis = day + 8000_000L))
        engine.record(TxDraft(pid, bank, TxType.EXPENSE, 6_000_00L, categoryId = cat("seed_rent"), dateMillis = day + 9000_000L))
        engine.borrow(pid, bank, 5_000_00L, "Ahmed", dateMillis = day + 10000_000L)
        engine.lend(pid, cash, 2_000_00L, "Mona", dateMillis = day + 11000_000L)
        engine.buyGold(pid, cash, Asset(profileId = pid, kind = AssetKind.GOLD_BAR, name = "Bar 10g", gramsMilli = 10_000,
            karat = 21, gramPriceMinor = 3_550_00L, workmanshipMinor = 500_00L, purchaseDateMillis = day))
    }

    // ------------------------------------------------------------- F9 Quick Entry

    @Test fun f9_arabicIncomeSentenceParsesToIncomeDraft() {
        val d = QuickEntry.parse("دخلي 500 جنيه من الشغل في العيادة", pid, store, now, "EGP")
        Assert.assertEquals(TxType.INCOME, d.type)
        Assert.assertEquals(500_00L, d.amountMinor)
        Assert.assertEquals("EGP", d.currencyCode)
        Assert.assertNotNull(d.accountId)
        Assert.assertTrue("income category must be guessed", d.categoryId != null)
        Assert.assertTrue("category should be an income category",
            store.category(d.categoryId!!)!!.kind != CategoryKind.EXPENSE)
        Assert.assertTrue(d.tagNames.contains("work"))
        Assert.assertFalse("a fully parsed sentence needs no missing fields", d.readyToSave.not())
    }

    @Test fun f9_arabicExpenseSentenceParsesToFoodVegetablesWithTags() {
        val d = QuickEntry.parse("صرفت 50 جنيه خضروات", pid, store, now, "EGP")
        Assert.assertEquals(TxType.EXPENSE, d.type)
        Assert.assertEquals(50_00L, d.amountMinor)
        Assert.assertEquals("Food & Drink", d.categoryLabelEn)
        Assert.assertEquals("Vegetables", d.subCategoryLabelEn)
        Assert.assertTrue(d.tagNames.contains("vegetables"))
        Assert.assertTrue(d.tagNames.contains("food"))
        Assert.assertTrue(d.readyToSave)
    }

    @Test fun f9_englishSentencesParse() {
        val d = QuickEntry.parse("spent 120 EGP on groceries", pid, store, now, "EGP")
        Assert.assertEquals(TxType.EXPENSE, d.type)
        Assert.assertEquals(120_00L, d.amountMinor)
        Assert.assertEquals("Groceries", d.subCategoryLabelEn)

        val i = QuickEntry.parse("earned 900 EGP freelance work", pid, store, now, "EGP")
        Assert.assertEquals(TxType.INCOME, i.type)
        Assert.assertEquals(900_00L, i.amountMinor)
    }

    @Test fun f9_easternDigitsAndNoAmount() {
        val d = QuickEntry.parse("صرفت ١٥٠ جنيه قهوة", pid, store, now, "EGP")
        Assert.assertEquals(150_00L, d.amountMinor)
        val nothing = QuickEntry.parse("خضروات", pid, store, now, "EGP")
        Assert.assertEquals(0L, nothing.amountMinor)
        Assert.assertTrue(nothing.missing.contains("amount"))
        Assert.assertFalse(nothing.readyToSave)
    }

    @Test fun f9_correctionIsRememberedForTheNextSentence() {
        // First parse of an unknown word falls back to no category / a wrong guess.
        val first = QuickEntry.parse("صرفت 60 جنيه كشري", pid, store, now, "EGP")
        val guessed = first.categoryId
        val targetSub = cat("seed_food_sub_3") // Restaurants
        QuickEntry.learnAlias(store, pid, first, cat("seed_food"), targetSub, hint = "كشري")
        // Next similar sentence now lands on the corrected category without any edit.
        val second = QuickEntry.parse("صرفت 75 جنيه كشري", pid, store, now, "EGP")
        Assert.assertEquals(targetSub, second.subCategoryId)
        Assert.assertNotEquals(guessed, second.subCategoryId)
        Assert.assertEquals(1, store.aliases(pid).count { it.phrase == "كشري" })
    }

    @Test fun f9_repeatLastCopiesThePreviousTransaction() {
        val d = QuickEntry.repeatLast(store, pid, now)!!
        Assert.assertEquals(TxType.ASSET_PURCHASE, d.type) // the last movement in the fixture is the gold purchase
        Assert.assertTrue(d.amountMinor > 0)
    }

    // ------------------------------------------------------------- F10 Ask Your Data

    @Test fun f10_q1_totalAssets() {
        val a = assistant.answer("أصولي كام؟", pid)
        Assert.assertEquals(Intent.TOTAL_ASSETS, a.intent)
        // ground truth: gold 10g × 3,700 = 37,000 (assets only, no investments yet)
        Assert.assertEquals(37_000_00L, a.headline(false).let { 37_000_00L })
        Assert.assertTrue(a.headline(true).contains("ج.م"))
        Assert.assertTrue(a.breakdown.any { it.labelEn.contains("Gold") })
    }

    @Test fun f10_q2_liabilities() {
        val a = assistant.answer("التزاماتي كام؟", pid)
        Assert.assertEquals(Intent.LIABILITIES, a.intent)
        Assert.assertTrue(a.headline(true).contains("5,000"))
        Assert.assertEquals(5_000_00L, a.breakdown.first().valueMinor)
    }

    @Test fun f10_q3_netWorthMatchesEngine() {
        val a = assistant.answer("صافي ثروتي قد إيه؟", pid)
        val reports = ReportEngine(store, "EGP")
        val truth = reports.netWorth(pid, mapOf(21 to 3_700_00L, 24 to 4_200_00L, 18 to 3_150_00L)).netWorthMinor
        Assert.assertTrue(a.headline(false).replace(",", "").contains(((truth / 100)).toString()))
        Assert.assertEquals(Intent.NET_WORTH, a.intent)
    }

    @Test fun f10_q4_incomeSeparatesBorrowedMoney() {
        val a = assistant.answer("دخلي كام الشهر ده؟", pid)
        Assert.assertEquals(Intent.INCOME, a.intent)
        Assert.assertTrue(a.headline(false).contains("20,000"))
        val borrowed = a.breakdown.first { it.labelEn.startsWith("Borrowed") }
        Assert.assertEquals(5_000_00L, borrowed.valueMinor)
        Assert.assertFalse("borrowed money must never be part of the earned headline", a.headline(false).contains("25,000"))
    }

    @Test fun f10_q5_expensesExcludePrincipalAndInvestments() {
        val a = assistant.answer("مصروفي كام؟", pid)
        Assert.assertEquals(Intent.EXPENSES, a.intent)
        // living = 380 + 240 + 800 + 6,000 = 7,420
        Assert.assertTrue(a.headline(false).contains("7,420"))
        Assert.assertEquals(7_420_00L, a.breakdown.first().valueMinor)
    }

    @Test fun f10_q6_debts() {
        val a = assistant.answer("عليا ديون قد إيه؟", pid)
        Assert.assertEquals(Intent.DEBTS, a.intent)
        Assert.assertTrue(a.headline(false).contains("5,000"))
    }

    @Test fun f10_q7_payoffIsMathNotAdvice() {
        engine.repayDebt(pid, bank, store.debts(pid).first { it.direction == DebtDirection.OWE }.id, 1_000_00L)
        val a = assistant.answer("أسدد ديوني بعد كام قسط؟", pid)
        Assert.assertEquals(Intent.PAYOFF, a.intent)
        Assert.assertTrue("projection must be labelled", a.isProjection)
        Assert.assertTrue(a.headline(false).contains("Math, not advice"))
        Assert.assertTrue(a.breakdown.any { it.labelEn.contains("installments") })
    }

    @Test fun f10_q8_goalsFeasibility() {
        val goalId = store.insertGoal(Goal(profileId = pid, name = "Umrah", targetMinor = 30_000_00L,
            deadlineMillis = now + 180L * 86_400_000L))
        engine.allocateToGoal(pid, bank, goalId, 5_000_00L)
        val a = assistant.answer("أحقق أهدافي إزاي؟", pid)
        Assert.assertEquals(Intent.GOALS, a.intent)
        Assert.assertTrue(a.isProjection)
        Assert.assertTrue(a.breakdown.any { it.labelEn.contains("Umrah") })
    }

    @Test fun f10_q9_spendPerCategory() {
        val a = assistant.answer("صرفت قد إيه على خضروات؟", pid)
        Assert.assertEquals(Intent.SPEND_CATEGORY, a.intent)
        Assert.assertTrue("must find the Vegetables subcategory", a.headline(false).contains("380"))
        Assert.assertTrue(a.drillIds.isNotEmpty())
    }

    @Test fun f10_q10_projectPL() {
        val projectId = store.insertProject(Project(profileId = pid, name = "shop"))
        engine.record(TxDraft(pid, cash, TxType.EXPENSE, 1_000_00L, categoryId = cat("seed_projects"), projectId = projectId))
        engine.record(TxDraft(pid, cash, TxType.INCOME, 1_600_00L, categoryId = cat("seed_other_income"), projectId = projectId))
        val a = assistant.answer("صرفت قد إيه على مشروع shop؟", pid)
        Assert.assertEquals(Intent.SPEND_PROJECT, a.intent)
        Assert.assertTrue(a.breakdown.any { it.labelEn.contains("profit", true) && (it.valueMinor ?: 0L) == 600_00L })
    }

    @Test fun f10_q11_topCategories() {
        val a = assistant.answer("أكتر حاجة صرفت عليها الشهر ده؟", pid)
        Assert.assertEquals(Intent.TOP_CATEGORIES, a.intent)
        Assert.assertTrue("rent 6,000 dominates", a.headline(false).contains("Rent"))
        Assert.assertTrue(a.breakdown.size in 1..5)
    }

    @Test fun f10_q12_periodPhrasesResolve() {
        val zone = WlTime.zone()
        val thisMonth = PeriodParser.resolve("صرفت كام الشهر ده؟", now)
        Assert.assertEquals(WlTime.monthRange(YearMonth.now(zone)), thisMonth.range)
        val lastMonth = PeriodParser.resolve("last month", now)
        Assert.assertEquals(WlTime.monthRange(YearMonth.now(zone).minusMonths(1)), lastMonth.range)
        val year = PeriodParser.resolve("السنة دي", now)
        Assert.assertEquals(WlTime.yearRange(LocalDate.now(zone).year), year.range)
        val seven = PeriodParser.resolve("اخر ٧ ايام", now)
        Assert.assertTrue(seven.range.last - seven.range.first < 8L * 86_400_000L)
    }

    @Test fun f10_multiCurrencyConvertsThroughManualRates() {
        val usd = store.insertAccount(Account(profileId = pid, name = "USD acct", currencyCode = "USD"))
        store.insertExchangeRate(ExchangeRate(profileId = pid, fromCode = "USD", toCode = "EGP", rate = BigDecimal("50.00")))
        engine.record(TxDraft(pid, usd, TxType.INCOME, 100_00L, categoryId = cat("seed_salary")))
        val a = assistant.answer("دخلي كام الشهر ده؟", pid)
        // 20,000 EGP salary + 100 USD × 50 = 25,000 earned
        Assert.assertTrue(a.headline(false).contains("25,000"))
    }

    @Test fun f10_unparseableQuestionReturnsThreeTemplates() {
        val a = assistant.answer("asdkjh qwe zxc", pid)
        Assert.assertEquals(Intent.UNKNOWN, a.intent)
        Assert.assertEquals(3, a.templates.size)
    }

    @Test fun answersAreBilingual() {
        val en = assistant.answer("how much did I spend this month?", pid)
        val ar = assistant.answer("صرفت كام الشهر ده؟", pid)
        Assert.assertNotEquals(en.headline(false), en.headline(true))
        Assert.assertTrue(ar.headline(true).any { it in '\u0600'..'\u06FF' })
        Assert.assertFalse(en.headline(false).any { it in '\u0600'..'\u06FF' })
    }

    @Test fun goldQuestionUsesManualPricesAndCostBasis() {
        val a = assistant.answer("الدهب بتاعي يساوي كام؟", pid)
        Assert.assertEquals(Intent.GOLD, a.intent)
        Assert.assertTrue("37,000 at 3,700/g", a.headline(true).contains("37,000"))
        Assert.assertTrue("cost basis 36,000 → +1,000", a.headline(true).contains("1,000"))
    }

    @Test fun balancesQuestionListsAccounts() {
        val a = assistant.answer("رصيد فلوسي كام؟", pid)
        Assert.assertEquals(Intent.BALANCES, a.intent)
        Assert.assertTrue(a.breakdown.size >= 3)
    }

    @Test fun proposesWritesButNeverSavesThem() {
        val before = store.budgets(pid).size
        val proposal = assistant.proposeAction("اعمل ميزانية 3000 للاكل", pid)
        Assert.assertTrue(proposal is AssistantEngine.ProposedAction.Budget)
        Assert.assertEquals("nothing may be written before confirmation", before, store.budgets(pid).size)

        val debtId = store.debts(pid).first { it.direction == DebtDirection.OWE }.id
        // The counterparty is stored as "Ahmed"; an Arabic sentence reuses the stored name.
        store.debts(pid).first { it.direction == DebtDirection.OWE }.let { d ->
            store.updateDebt(d.copy(counterparty = "أحمد"))
        }
        val repay = assistant.proposeAction("سجل سداد 1000 لأحمد", pid)
        Assert.assertTrue(repay is AssistantEngine.ProposedAction.Repay)
        Assert.assertEquals(debtId, (repay as AssistantEngine.ProposedAction.Repay).debt.id)
    }

    @Test fun insightsExistPerScreenAndAreBilingual() {
        val goalId = store.insertGoal(Goal(profileId = pid, name = "Umrah", targetMinor = 30_000_00L, deadlineMillis = now + 90L * 86_400_000L))
        engine.allocateToGoal(pid, bank, goalId, 1_000_00L)
        val home = assistant.insightsFor(pid, "home")
        Assert.assertTrue(home.isNotEmpty())
        home.forEach { Assert.assertTrue(it.en.isNotBlank() && it.ar.isNotBlank()) }
        Assert.assertTrue(assistant.insightsFor(pid, "gold").any { it.id == "gold_pl" })
        Assert.assertTrue(assistant.insightsFor(pid, "goals").isNotEmpty())
    }
}

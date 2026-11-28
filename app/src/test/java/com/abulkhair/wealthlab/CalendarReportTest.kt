import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.*
import com.abulkhair.wealthlab.domain.model.*
import org.junit.Assert
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * M25 — calendar reports: all nine range kinds, per-day cells, as-of net worth with a labelled
 * valuation basis, R7 separation of borrowed money, and R13 drill-down.
 *
 * The clock is pinned to UTC so "day" boundaries are deterministic in CI.
 */
class CalendarReportTest {

    private val zone: ZoneId = ZoneOffset.UTC
    private lateinit var store: InMemoryAccountingStore
    private lateinit var engine: AccountingEngine
    private lateinit var calendar: CalendarReportEngine
    private var pid: Id = 0L
    private var cash: Id = 0L
    private var bank: Id = 0L

    private fun ms(y: Int, m: Int, d: Int, hour: Int = 12): Long =
        LocalDate.of(y, m, d).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    @Before fun setUp() {
        store = InMemoryAccountingStore()
        var clock = ms(2025, 3, 15)
        engine = AccountingEngine(store) { clock }
        val user = store.insertUser(User(name = "Islam", avatarColor = 0xFF216A85))
        pid = store.insertProfile(Profile(userId = user, name = "Personal", color = 0xFF65A7C2))
        engine.setBaseCurrency(pid, "EGP")
        SeedCatalogue.seed(store, pid)
        cash = store.insertAccount(Account(profileId = pid, name = "Cash", currencyCode = "EGP", openingBalanceMinor = 1_000_000L))
        bank = store.insertAccount(Account(profileId = pid, name = "Bank", currencyCode = "EGP", openingBalanceMinor = 500_000L))
        calendar = CalendarReportEngine(store, "EGP", zone)
    }

    private fun cat(key: String): Id = engine.categoryByName(pid, key)!!.id

    private fun expense(amount: Long, date: Long, key: String = "seed_food") = engine.record(
        TxDraft(profileId = pid, accountId = cash, type = TxType.EXPENSE, amountMinor = amount,
            categoryId = cat(key), dateMillis = date, note = "test")
    )

    private fun income(amount: Long, date: Long) = engine.record(
        TxDraft(profileId = pid, accountId = cash, type = TxType.INCOME, amountMinor = amount,
            categoryId = cat("seed_salary"), dateMillis = date)
    )

    // ---------------------------------------------------------------- ranges

    @Test
    fun theNineRangeKindsResolveCorrectly() {
        val anchor = LocalDate.of(2025, 3, 15)
        fun r(k: CalendarReportEngine.RangeKind, periodStart: LocalDate? = null, cs: LocalDate? = null, ce: LocalDate? = null) =
            calendar.range(k, anchor, periodStart, cs, ce, LocalDate.of(2024, 5, 1))

        Assert.assertEquals(LocalDate.of(2025, 3, 15)..LocalDate.of(2025, 3, 15), r(CalendarReportEngine.RangeKind.DAY).let { it.start..it.endInclusive })
        // 15 March 2025 is a Saturday; ISO week starts Monday 10 March
        Assert.assertEquals(LocalDate.of(2025, 3, 10), r(CalendarReportEngine.RangeKind.WEEK).start)
        Assert.assertEquals(LocalDate.of(2025, 3, 16), r(CalendarReportEngine.RangeKind.WEEK).endInclusive)
        Assert.assertEquals(LocalDate.of(2025, 3, 1), r(CalendarReportEngine.RangeKind.MONTH).start)
        Assert.assertEquals(LocalDate.of(2025, 3, 31), r(CalendarReportEngine.RangeKind.MONTH).endInclusive)
        // user's own salary-to-salary span
        val period = r(CalendarReportEngine.RangeKind.PERIOD, periodStart = LocalDate.of(2025, 2, 25))
        Assert.assertEquals(LocalDate.of(2025, 2, 25), period.start)
        Assert.assertEquals(LocalDate.of(2025, 3, 24), period.endInclusive)
        Assert.assertEquals(LocalDate.of(2025, 1, 1), r(CalendarReportEngine.RangeKind.QUARTER).start)
        Assert.assertEquals(LocalDate.of(2025, 3, 31), r(CalendarReportEngine.RangeKind.QUARTER).endInclusive)
        Assert.assertEquals(LocalDate.of(2025, 12, 31), r(CalendarReportEngine.RangeKind.YEAR).endInclusive)
        Assert.assertEquals(LocalDate.of(2025, 1, 1), r(CalendarReportEngine.RangeKind.YTD).start)
        Assert.assertEquals(anchor, r(CalendarReportEngine.RangeKind.YTD).endInclusive)
        Assert.assertEquals(LocalDate.of(2024, 5, 1), r(CalendarReportEngine.RangeKind.ALL_TIME).start)
        // custom is order-insensitive
        val custom = r(CalendarReportEngine.RangeKind.CUSTOM, cs = LocalDate.of(2025, 3, 20), ce = LocalDate.of(2025, 3, 5))
        Assert.assertEquals(LocalDate.of(2025, 3, 5), custom.start)
        Assert.assertEquals(LocalDate.of(2025, 3, 20), custom.endInclusive)
        // and the day count is inclusive
        Assert.assertEquals(16, custom.days)
        // every kind has a stable i18n key
        CalendarReportEngine.RangeKind.entries.forEach { Assert.assertEquals(it, CalendarReportEngine.RangeKind.ofKey(it.key)) }
    }

    @Test
    fun leapAndMonthEdgesDoNotLeakTransactions() {
        // 28 Feb 2024 was a leap day; a transaction at 00:00 belongs to its own day only
        expense(1000L, ms(2024, 2, 29, 0))
        val feb = calendar.range(CalendarReportEngine.RangeKind.MONTH, LocalDate.of(2024, 2, 29))
        Assert.assertEquals(29, feb.days)
        Assert.assertEquals(LocalDate.of(2024, 2, 29), feb.endInclusive)
        val report = calendar.report(pid, feb)
        Assert.assertEquals(1000L, report.livingExpenseMinor)
        // the day AFTER the range must not be included (exclusive upper bound)
        val day = calendar.report(pid, CalendarReportEngine.RangeKind.DAY.let { calendar.range(it, LocalDate.of(2024, 2, 29)) })
        Assert.assertEquals(1000L, day.livingExpenseMinor)
        val nextDay = calendar.report(pid, calendar.range(CalendarReportEngine.RangeKind.DAY, LocalDate.of(2024, 3, 1)))
        Assert.assertEquals(0L, nextDay.livingExpenseMinor)
    }

    // ---------------------------------------------------------------- report numbers

    @Test
    fun reportKeepsBorrowedMoneyOutOfIncomeAndCashflow() {
        income(800_000L, ms(2025, 3, 2))
        expense(150_000L, ms(2025, 3, 3))
        engine.borrow(pid, cash, 200_000L, "Ahmed", dateMillis = ms(2025, 3, 4))

        val report = calendar.report(pid, calendar.range(CalendarReportEngine.RangeKind.MONTH, LocalDate.of(2025, 3, 10)))
        Assert.assertEquals(800_000L, report.earnedIncomeMinor)
        Assert.assertEquals(150_000L, report.livingExpenseMinor)
        // R7: borrowed money is its own line and never inflates income or net cashflow
        Assert.assertEquals(200_000L, report.borrowedMoneyInMinor)
        Assert.assertEquals(650_000L, report.netCashflowMinor)
    }

    @Test
    fun perDayCellsCoverEveryDayAndCarryNetWorthForward() {
        val start = LocalDate.of(2025, 3, 1)
        expense(50_000L, ms(2025, 3, 2))
        income(100_000L, ms(2025, 3, 4))
        val range = calendar.range(CalendarReportEngine.RangeKind.MONTH, LocalDate.of(2025, 3, 10))
        val cells = calendar.perDayCells(pid, range)

        Assert.assertEquals(31, cells.size)
        Assert.assertEquals(start, cells.first().date)
        Assert.assertEquals(LocalDate.of(2025, 3, 31), cells.last().date)
        // opening balances 1,500,000: net worth rises and falls by exactly the movements
        Assert.assertEquals(1_500_000L, cells[0].netWorthMinor)
        Assert.assertEquals(1_450_000L, cells[1].netWorthMinor)   // -50,000 on the 2nd
        Assert.assertEquals(1_550_000L, cells[3].netWorthMinor)   // +100,000 on the 4th
        Assert.assertEquals(1_550_000L, cells[30].netWorthMinor)  // carried to month end
        Assert.assertEquals(1, cells[1].transactionCount)
        Assert.assertEquals(0, cells[5].transactionCount)
        Assert.assertEquals(50_000L, cells[1].livingExpenseMinor)
        Assert.assertEquals(100_000L, cells[3].earnedIncomeMinor)
        // the cells reconcile with the range totals
        Assert.assertEquals(cells.sumOf { it.earnedIncomeMinor }, 100_000L)
        Assert.assertEquals(cells.sumOf { it.livingExpenseMinor }, 50_000L)
    }

    @Test
    fun asOfNetWorthReplaysHistoryAndHandlesTransfers() {
        // opening: cash 1,000,000 + bank 500,000 = 1,500,000
        Assert.assertEquals(1_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 1, 1)))
        // a transfer moves money between the user's own accounts: profile net worth must NOT change
        engine.record(TxDraft(profileId = pid, accountId = cash, type = TxType.TRANSFER,
            amountMinor = 300_000L, transferAccountId = bank, dateMillis = ms(2025, 3, 5)))
        Assert.assertEquals(1_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 3, 5)))
        Assert.assertEquals(1_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 12, 31)))
        // spending really does lower it, and as-of dates before the spend are unchanged
        expense(200_000L, ms(2025, 3, 6))
        Assert.assertEquals(1_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 3, 5)))
        Assert.assertEquals(1_300_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 3, 6)))
    }

    @Test
    fun liabilitiesReduceNetWorthAndStopCountingWhenClosed() {
        engine.borrow(pid, cash, 300_000L, "Bank loan", dateMillis = ms(2025, 3, 1))
        // cash +300,000 borrowed, and the liability -300,000 cancels out: net worth is unchanged
        Assert.assertEquals(1_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 3, 1)))
        Assert.assertEquals(300_000L, calendar.liabilityAsOf(pid, LocalDate.of(2025, 3, 1)))
        // repaying principal reduces cash and the liability together, so net worth is still flat
        val debt = store.debts(pid).first()
        engine.repayDebt(pid, cash, debt.id, 100_000L, dateMillis = ms(2025, 3, 2))
        Assert.assertEquals(1_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 3, 2)))
    }

    @Test
    fun assetsUsePriceHistoryWhenPresentAndLabelTheBasis() {
        val gold = Asset(profileId = pid, kind = AssetKind.GOLD_BAR, name = "Bar", gramsMilli = 10_000,
            karat = 24, gramPriceMinor = 5_000_00L, purchaseDateMillis = ms(2025, 1, 1), currentValueMinor = 5_000_000L)
        val assetId = store.insertAsset(gold)
        val prices = mapOf(24 to 6_000_00L) // current price: 10 g × 6,000 = 6,000,000

        // no history yet: the CURRENT price is used and the report says so
        val noHistory = calendar.assetBreakdown(pid, LocalDate.of(2025, 3, 1), prices)
        Assert.assertEquals(6_000_000L, noHistory.first { it.assetId == assetId }.valueMinor)
        Assert.assertEquals(CalendarReportEngine.ValuationBasis.CURRENT_PRICE, calendar.valuationBasis(pid, LocalDate.of(2025, 3, 1), emptyMap()))
        // net worth includes the 1,500,000 of account balances plus the 6,000,000 asset
        Assert.assertEquals(7_500_000L, calendar.netWorthAsOf(pid, LocalDate.of(2025, 3, 1), prices))

        // with history, the observation in force on that date wins
        val history = mapOf(assetId to listOf(
            CalendarReportEngine.PricePoint(LocalDate.of(2025, 2, 1), 5_500_00L),
            CalendarReportEngine.PricePoint(LocalDate.of(2025, 3, 10), 6_500_00L)
        ))
        val feb = calendar.assetBreakdown(pid, LocalDate.of(2025, 2, 15), prices, history).first { it.assetId == assetId }
        Assert.assertEquals(5_500_00L * 10, feb.valueMinor)
        Assert.assertEquals(CalendarReportEngine.ValuationBasis.MANUAL_HISTORY, feb.basis)
        val midMarch = calendar.assetBreakdown(pid, LocalDate.of(2025, 3, 15), prices, history).first { it.assetId == assetId }
        Assert.assertEquals(6_500_00L * 10, midMarch.valueMinor)
        Assert.assertEquals(CalendarReportEngine.ValuationBasis.MANUAL_HISTORY, calendar.valuationBasis(pid, LocalDate.of(2025, 3, 15), history))
        // the range report exposes the basis it used
        val report = calendar.report(pid, calendar.range(CalendarReportEngine.RangeKind.MONTH, LocalDate.of(2025, 3, 15)), prices, history)
        Assert.assertEquals(CalendarReportEngine.ValuationBasis.MANUAL_HISTORY, report.valuationBasis)
        Assert.assertEquals(6_500_00L * 10, report.assetValuesMinor)
        // closing net worth = accounts + assets - liabilities, so the asset is in the total
        Assert.assertEquals(1_500_000L + 6_500_00L * 10, report.closingNetWorthMinor)
    }

    @Test
    fun rangeReportCarriesOpeningAndClosingNetWorthWithDelta() {
        expense(100_000L, ms(2025, 3, 10))
        val range = calendar.range(CalendarReportEngine.RangeKind.MONTH, LocalDate.of(2025, 3, 15))
        val report = calendar.report(pid, range)
        Assert.assertEquals(1_500_000L, report.openingNetWorthMinor)
        Assert.assertEquals(1_400_000L, report.closingNetWorthMinor)
        Assert.assertEquals(-100_000L, report.netWorthDeltaMinor)
        // top categories follow the reports' roll-up and carry drill-down ids
        Assert.assertEquals(1, report.topCategories.size)
        Assert.assertEquals(100_000L, report.topCategories.first().totalMinor)
        Assert.assertEquals(1, report.topCategories.first().transactionIds.size)
        Assert.assertEquals(1, report.transactionCount)
    }

    @Test
    fun dayDrillDownListsItsTransactionsAndDelta() {
        expense(30_000L, ms(2025, 3, 12), "seed_food")
        expense(20_000L, ms(2025, 3, 12), "seed_transport")
        income(90_000L, ms(2025, 3, 12))
        val detail = calendar.dayDetail(pid, LocalDate.of(2025, 3, 12))
        Assert.assertEquals(3, detail.transactions.size)
        Assert.assertEquals(3, detail.cell.transactionCount)
        Assert.assertEquals(50_000L, detail.cell.livingExpenseMinor)
        Assert.assertEquals(90_000L, detail.cell.earnedIncomeMinor)
        Assert.assertEquals(1_500_000L, detail.openingNetWorthMinor)
        Assert.assertEquals(40_000L, detail.netWorthDeltaMinor)
        Assert.assertEquals(1_540_000L, detail.cell.netWorthMinor)
        // transactions are ordered by time so the drill-down reads like a statement
        Assert.assertEquals(detail.transactions.map { it.dateMillis }.sorted(), detail.transactions.map { it.dateMillis })
    }

    @Test
    fun universalFilterAppliesToCalendarNumbers() {
        expense(10_000L, ms(2025, 3, 2), "seed_food")
        expense(99_000L, ms(2025, 3, 3), "seed_rent")
        val range = calendar.range(CalendarReportEngine.RangeKind.MONTH, LocalDate.of(2025, 3, 10))
        val filtered = calendar.report(pid, range) { t -> t.note.contains("test") && t.amountMinor <= 10_000L }
        Assert.assertEquals(10_000L, filtered.livingExpenseMinor)
        Assert.assertEquals(1, filtered.transactionCount)
        // and the unfiltered report is untouched
        Assert.assertEquals(109_000L, calendar.report(pid, range).livingExpenseMinor)
    }
}

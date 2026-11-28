package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.WeekFields

/**
 * M25 — Calendar reports.
 *
 * The calendar is a reporting surface, not just a grid: every day cell answers three questions —
 * earned income, living expense (borrowed money stays SEPARATE, R7), and net worth AS OF that day —
 * and the range selector re-scopes the same panel over Day / Week / Month / Period / Quarter / Year /
 * YTD / All Time / Custom.
 *
 * Two things in here are easy to get wrong and are therefore computed explicitly:
 *
 *  1. **As-of net worth** needs the balance of every account *at the end of that day*, so it replays
 *     the ledger from the earliest transaction forward instead of using today's balances. Assets use
 *     a manual price history when one exists and fall back to the current price otherwise — and the
 *     report always says which basis it used ([ValuationBasis]).
 *  2. **Range semantics**: ranges are inclusive of the first day and exclusive of the day AFTER the
 *     last one, so "Month" on the 31st never double-counts a transaction at 00:00.
 */
class CalendarReportEngine(
    private val store: AccountingStore,
    private val baseCurrency: String = "EGP",
    private val zone: ZoneId = WlTime.zone()
) {

    // ------------------------------------------------------------------ range selection

    enum class RangeKind(val key: String) {
        DAY("day"), WEEK("week"), MONTH("month"), PERIOD("period"), QUARTER("quarter"),
        YEAR("year"), YTD("ytd"), ALL_TIME("all_time"), CUSTOM("custom");

        companion object {
            fun ofKey(k: String?): RangeKind = entries.firstOrNull { it.key == k } ?: MONTH
        }
    }

    /** A closed, human-named span of whole days plus the millisecond range the engine queries with. */
    data class DateRange(
        val kind: RangeKind,
        val start: LocalDate,
        val endInclusive: LocalDate
    ) {
        val days: Int get() = (endInclusive.toEpochDay() - start.toEpochDay()).toInt() + 1

        fun millisRange(zone: ZoneId = WlTime.zone()): LongRange =
            WlTime.startOfDayMillis(start, zone) until WlTime.startOfDayMillis(endInclusive.plusDays(1), zone)
    }

    /**
     * Builds the nine range kinds. [periodStart] is the user's own rolling span (salary-to-salary),
     * stored in settings; when it is absent, Period falls back to the current month so the tab is
     * never dead.
     */
    fun range(
        kind: RangeKind,
        anchor: LocalDate,
        periodStart: LocalDate? = null,
        customStart: LocalDate? = null,
        customEnd: LocalDate? = null,
        firstTxDate: LocalDate? = null
    ): DateRange = when (kind) {
        RangeKind.DAY -> DateRange(kind, anchor, anchor)
        RangeKind.WEEK -> {
            val monday = anchor.with(WeekFields.ISO.dayOfWeek(), 1)
            DateRange(kind, monday, monday.plusDays(6))
        }
        RangeKind.MONTH -> {
            val ym = YearMonth.from(anchor)
            DateRange(kind, ym.atDay(1), ym.atEndOfMonth())
        }
        RangeKind.PERIOD -> {
            val start = periodStart ?: YearMonth.from(anchor).atDay(1)
            val end = start.plusMonths(1).minusDays(1)
            DateRange(kind, start, end)
        }
        RangeKind.QUARTER -> {
            val firstMonth = ((anchor.monthValue - 1) / 3) * 3 + 1
            val start = LocalDate.of(anchor.year, firstMonth, 1)
            DateRange(kind, start, start.plusMonths(3).minusDays(1))
        }
        RangeKind.YEAR -> DateRange(kind, LocalDate.of(anchor.year, 1, 1), LocalDate.of(anchor.year, 12, 31))
        RangeKind.YTD -> DateRange(kind, LocalDate.of(anchor.year, 1, 1), anchor)
        RangeKind.ALL_TIME -> {
            val start = firstTxDate ?: LocalDate.of(1970, 1, 1)
            val end = if (anchor.isBefore(start)) start else anchor
            DateRange(kind, start, end)
        }
        RangeKind.CUSTOM -> {
            val s = customStart ?: anchor
            val e = customEnd ?: anchor
            if (e.isBefore(s)) DateRange(kind, e, s) else DateRange(kind, s, e)
        }
    }

    // ------------------------------------------------------------------ day cells

    /** What a single calendar cell shows. Borrowed money is a separate field, never added to income. */
    data class DayCell(
        val date: LocalDate,
        val earnedIncomeMinor: Long,
        val livingExpenseMinor: Long,
        val borrowedInMinor: Long,
        val borrowedOutMinor: Long,
        val netWorthMinor: Long,
        val transactionCount: Int
    )

    data class DayDetail(
        val cell: DayCell,
        val transactions: List<Transaction>,
        /** net worth at the end of the previous day, so the cell can show a delta */
        val openingNetWorthMinor: Long
    ) {
        val netWorthDeltaMinor: Long get() = cell.netWorthMinor - openingNetWorthMinor
    }

    // ------------------------------------------------------------------ range report

    enum class ValuationBasis(val key: String) {
        MANUAL_HISTORY("manual_price_history"),
        CURRENT_PRICE("current_price"),
        /** no asset in this profile needed a price at all */
        NOT_APPLICABLE("not_applicable")
    }

    data class TopCategory(val categoryId: Id?, val name: String, val totalMinor: Long, val count: Int, val transactionIds: List<Id>)

    data class RangeReport(
        val range: DateRange,
        val earnedIncomeMinor: Long,
        val livingExpenseMinor: Long,
        val borrowedMoneyInMinor: Long,
        val borrowedMoneyOutMinor: Long,
        val netCashflowMinor: Long,
        val openingNetWorthMinor: Long,
        val closingNetWorthMinor: Long,
        val topCategories: List<TopCategory>,
        val perDay: List<DayCell>,
        val assetValuesMinor: Long,
        val liabilityMinor: Long,
        val valuationBasis: ValuationBasis,
        val transactionCount: Int
    ) {
        val netWorthDeltaMinor: Long get() = closingNetWorthMinor - openingNetWorthMinor
    }

    /**
     * The full report for a range. Everything comes from the AccountingEngine's own bucketing rules
     * (via [ReportEngine]) so the calendar can never disagree with the dashboard.
     */
    fun report(
        profileId: Id,
        range: DateRange,
        prices: Map<Int, Long> = emptyMap(),
        priceHistory: Map<Id, List<PricePoint>> = emptyMap(),
        filter: ((Transaction) -> Boolean)? = null
    ): RangeReport {
        val reports = ReportEngine(store, baseCurrency)
        val millis = range.millisRange(zone)
        val all = store.transactions(profileId)
        val inRange = all.filter { it.dateMillis in millis && (filter == null || filter(it)) }

        fun base(t: Transaction) = reports.baseAmount(t)
        val byBucket = inRange.groupBy { reports.bucket(it) }
        fun sum(b: ReportBucket) = byBucket[b]?.sumOf { base(it) } ?: 0L

        val earned = sum(ReportBucket.EARNED_INCOME)
        val living = sum(ReportBucket.LIVING_EXPENSE)
        val borrowedIn = sum(ReportBucket.BORROWED_MONEY)
        // money that left because of a loan I gave, a principal repayment or a financing cost is
        // "borrowed out" in the calendar's language; transfers stay neutral and are not shown here
        val borrowedOut = sum(ReportBucket.PRINCIPAL_REPAYMENT) + sum(ReportBucket.LOAN_GIVEN_OUT)

        val opening = netWorthAsOf(profileId, range.start.minusDays(1), prices, priceHistory)
        val closing = netWorthAsOf(profileId, range.endInclusive, prices, priceHistory)

        val cells = perDayCells(profileId, range, prices, priceHistory, filter)
        val top = topCategories(reports, inRange, profileId)

        val basis = valuationBasis(profileId, range.endInclusive, priceHistory)

        return RangeReport(
            range = range,
            earnedIncomeMinor = earned,
            livingExpenseMinor = living,
            borrowedMoneyInMinor = borrowedIn,
            borrowedMoneyOutMinor = borrowedOut,
            netCashflowMinor = earned - living,
            openingNetWorthMinor = opening,
            closingNetWorthMinor = closing,
            topCategories = top,
            perDay = cells,
            assetValuesMinor = assetBreakdown(profileId, range.endInclusive, prices, priceHistory).sumOf { it.valueMinor },
            liabilityMinor = liabilityAsOf(profileId, range.endInclusive),
            valuationBasis = basis,
            transactionCount = inRange.size
        )
    }

    /** One cell per calendar day inside the range — this is what the month grid renders directly. */
    fun perDayCells(
        profileId: Id,
        range: DateRange,
        prices: Map<Int, Long> = emptyMap(),
        priceHistory: Map<Id, List<PricePoint>> = emptyMap(),
        filter: ((Transaction) -> Boolean)? = null
    ): List<DayCell> {
        val reports = ReportEngine(store, baseCurrency)
        val byDay = store.transactions(profileId)
            .filter { it.dateMillis in range.millisRange(zone) && (filter == null || filter(it)) }
            .groupBy { WlTime.toLocalDate(it.dateMillis, zone) }

        // net worth is replayed once over the whole range, not recomputed per day from scratch
        var running = netWorthAsOf(profileId, range.start.minusDays(1), prices, priceHistory)
        val nonAccountAssetValue = assetBreakdown(profileId, range.endInclusive, prices, priceHistory).sumOf { it.valueMinor }
        val liability = liabilityAsOf(profileId, range.endInclusive)
        val result = ArrayList<DayCell>(range.days)
        var day = range.start
        var replay = netWorthReplayer(profileId, prices, priceHistory)
        replay.seekTo(range.start.minusDays(1))
        while (!day.isAfter(range.endInclusive)) {
            val txs = byDay[day].orEmpty()
            val earned = txs.filter { reports.bucket(it) == ReportBucket.EARNED_INCOME }.sumOf { reports.baseAmount(it) }
            val living = txs.filter { reports.bucket(it) == ReportBucket.LIVING_EXPENSE }.sumOf { reports.baseAmount(it) }
            val borrowedIn = txs.filter { reports.bucket(it) == ReportBucket.BORROWED_MONEY }.sumOf { reports.baseAmount(it) }
            val borrowedOut = txs.filter { reports.bucket(it) in setOf(ReportBucket.PRINCIPAL_REPAYMENT, ReportBucket.LOAN_GIVEN_OUT) }
                .sumOf { reports.baseAmount(it) }
            running = replay.advanceTo(day) + nonAccountAssetValue - liability
            result.add(
                DayCell(
                    date = day,
                    earnedIncomeMinor = earned,
                    livingExpenseMinor = living,
                    borrowedInMinor = borrowedIn,
                    borrowedOutMinor = borrowedOut,
                    netWorthMinor = running,
                    transactionCount = txs.size
                )
            )
            day = day.plusDays(1)
        }
        return result
    }

    /** Tapping a day (R13 drill-down): the cell, its transactions and the day's opening net worth. */
    fun dayDetail(
        profileId: Id,
        date: LocalDate,
        prices: Map<Int, Long> = emptyMap(),
        priceHistory: Map<Id, List<PricePoint>> = emptyMap(),
        filter: ((Transaction) -> Boolean)? = null
    ): DayDetail {
        val range = DateRange(RangeKind.DAY, date, date)
        val cell = perDayCells(profileId, range, prices, priceHistory, filter).first()
        val txs = store.transactions(profileId)
            .filter { it.dateMillis in range.millisRange(zone) && (filter == null || filter(it)) }
            .sortedBy { it.dateMillis }
        val opening = netWorthAsOf(profileId, date.minusDays(1), prices, priceHistory)
        return DayDetail(cell, txs, opening)
    }

    // ------------------------------------------------------------------ as-of net worth

    /** A manual gold/asset price observation. The latest one on or before a date wins. */
    data class PricePoint(val date: LocalDate, val priceMinor: Long)

    /**
     * Net worth AS OF the end of [date]: account balances replayed up to that instant, plus asset
     * values (manual price history first, current price as the labelled fallback), minus remaining
     * liabilities as recorded on that day.
     */
    fun netWorthAsOf(
        profileId: Id,
        date: LocalDate,
        prices: Map<Int, Long> = emptyMap(),
        priceHistory: Map<Id, List<PricePoint>> = emptyMap()
    ): Long {
        val accounts = accountBalancesAsOf(profileId, date)
        val assets = assetBreakdown(profileId, date, prices, priceHistory).sumOf { it.valueMinor }
        val liabilities = liabilityAsOf(profileId, date)
        return accounts + assets - liabilities
    }

    fun accountBalancesAsOf(profileId: Id, date: LocalDate): Long {
        val cutoff = WlTime.startOfDayMillis(date.plusDays(1), zone)
        return store.accountBalancesBase(profileId, baseCurrency).let {
            // replay only the movements that happened up to the cutoff
            var total = store.accounts(profileId).sumOf { a -> a.openingBalanceMinor }
            store.transactions(profileId).forEach { t ->
                if (t.dateMillis < cutoff) {
                    val minor = t.baseMinor(baseCurrency)
                    total += if (t.type.isOutflow) -minor else minor
                    // a transfer's destination leg is money entering that account but not new money,
                    // so the profile-wide total is unaffected by transfers
                    if (t.type == TxType.TRANSFER) total += minor
                }
            }
            total
        }
    }

    data class AssetValue(val assetId: Id, val name: String, val valueMinor: Long, val basis: ValuationBasis, val asOfPriceMinor: Long)

    /** Per-asset valuation with the basis labelled, so the report can say why a number is what it is. */
    fun assetBreakdown(
        profileId: Id,
        date: LocalDate,
        prices: Map<Int, Long> = emptyMap(),
        priceHistory: Map<Id, List<PricePoint>> = emptyMap()
    ): List<AssetValue> = store.assets(profileId).filter { a ->
        // an asset counts until the day it was sold/closed
        !a.closed || (a.closedDateMillis ?: Long.MAX_VALUE) > WlTime.startOfDayMillis(date, zone)
    }.map { a ->
        val history = priceHistory[a.id].orEmpty().filter { !it.date.isAfter(date) }.maxByOrNull { it.date }
        if (a.isGold) {
            if (history != null) {
                val grams = BigDecimal.valueOf(a.gramsMilli).divide(BigDecimal.valueOf(1000))
                val value = BigDecimal.valueOf(history.priceMinor).multiply(grams)
                    .setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
                AssetValue(a.id, a.name, value, ValuationBasis.MANUAL_HISTORY, history.priceMinor)
            } else {
                val price = a.currentGramPrice(prices)
                val grams = BigDecimal.valueOf(a.gramsMilli).divide(BigDecimal.valueOf(1000))
                val value = BigDecimal.valueOf(price).multiply(grams)
                    .setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
                AssetValue(a.id, a.name, value, ValuationBasis.CURRENT_PRICE, price)
            }
        } else {
            val value = if (history != null) history.priceMinor else a.currentValueMinor
            AssetValue(
                a.id, a.name, value,
                if (history != null) ValuationBasis.MANUAL_HISTORY else ValuationBasis.CURRENT_PRICE,
                value
            )
        }
    }

    /** Liabilities as they stood on [date]: a debt stops counting once it closes on or before it. */
    fun liabilityAsOf(profileId: Id, date: LocalDate): Long {
        val cutoff = WlTime.startOfDayMillis(date.plusDays(1), zone)
        return store.debts(profileId)
            .filter { it.direction == DebtDirection.OWE }
            .filter { !it.closed || cutoff <= it.startDateMillis }
            .sumOf { com.abulkhair.wealthlab.core.money.Money.convertToBaseMinor(it.remainingMinor, it.currencyCode, baseCurrency, BigDecimal.ONE) }
    }

    /** Which basis the range end used — the report labels it (M25 requirement). */
    fun valuationBasis(profileId: Id, date: LocalDate, priceHistory: Map<Id, List<PricePoint>>): ValuationBasis {
        val assets = store.assets(profileId).filter { !it.closed }
        if (assets.isEmpty()) return ValuationBasis.NOT_APPLICABLE
        val withHistory = assets.filter { a -> priceHistory[a.id].orEmpty().any { !it.date.isAfter(date) } }
        return if (withHistory.size == assets.size) ValuationBasis.MANUAL_HISTORY else ValuationBasis.CURRENT_PRICE
    }

    // ------------------------------------------------------------------ helpers

    private fun topCategories(
        reports: ReportEngine,
        inRange: List<Transaction>,
        profileId: Id
    ): List<TopCategory> {
        val cats = store.categories(profileId).associateBy { it.id }
        return inRange
            .filter { reports.bucket(it) == ReportBucket.LIVING_EXPENSE }
            .groupBy { t ->
                // roll subcategories into their main category, like the reports do
                var c = t.categoryId?.let { cats[it] }
                while (c?.parentId != null) c = cats[c.parentId]
                c?.id ?: t.categoryId
            }
            .map { (cid, txs) ->
                val c = cid?.let { cats[it] }
                TopCategory(cid, c?.name ?: "—", txs.sumOf { reports.baseAmount(it) }, txs.size, txs.map { it.id })
            }
            .sortedByDescending { it.totalMinor }
            .take(5)
    }

    /**
     * A forward-only ledger replay. Advancing day by day must not re-scan the whole ledger per day,
     * so the transactions are pre-sorted once and the cursor only moves forward.
     */
    private fun netWorthReplayer(
        profileId: Id,
        prices: Map<Int, Long>,
        priceHistory: Map<Id, List<PricePoint>>
    ): Replayer = Replayer(store.transactions(profileId).sortedBy { it.dateMillis }, store.accounts(profileId), baseCurrency, zone)

    private class Replayer(
        private val sorted: List<Transaction>,
        private val accounts: List<Account>,
        private val baseCurrency: String,
        private val zone: ZoneId
    ) {
        private var cursor = 0
        private var running = accounts.sumOf { it.openingBalanceMinor }
        private var currentDay: LocalDate = LocalDate.of(1970, 1, 1)

        fun seekTo(date: LocalDate) {
            val cutoff = WlTime.startOfDayMillis(date, zone)
            while (cursor < sorted.size && sorted[cursor].dateMillis < cutoff) apply(sorted[cursor++])
            currentDay = date
        }

        fun advanceTo(date: LocalDate): Long {
            val cutoff = WlTime.startOfDayMillis(date.plusDays(1), zone)
            while (cursor < sorted.size && sorted[cursor].dateMillis < cutoff) apply(sorted[cursor++])
            currentDay = date
            return running
        }

        private fun apply(t: Transaction) {
            val minor = t.baseMinor(baseCurrency)
            running += if (t.type.isOutflow) -minor else minor
            if (t.type == TxType.TRANSFER) running += minor
        }
    }
}

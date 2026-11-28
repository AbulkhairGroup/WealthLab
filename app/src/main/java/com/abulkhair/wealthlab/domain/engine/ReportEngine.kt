package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal

/**
 * Every total in WealthLab is computed HERE from the stored transactions and rows.
 * The tests re-compute the same numbers with independent SQL/in-memory passes (D2, F10 ground truth).
 *
 * R7 is enforced by [bucket]: earned income, borrowed money and asset-sale proceeds are three
 * DIFFERENT buckets and no headline ever adds them together. Same for living expenses vs principal
 * repayments vs financing costs vs investments.
 */
class ReportEngine(private val store: AccountingStore, private val baseCurrency: String = "EGP") {

    // ---------------------------------------------------------------- bucketing

    fun bucket(t: Transaction): ReportBucket {
        // Goal allocations are movements into a goal, never living expenses (R10).
        if (t.goalAllocation && t.type == TxType.EXPENSE) return ReportBucket.TRANSFER_NEUTRAL
        return when (t.type) {
            TxType.INCOME -> {
                val catKey = t.categoryId?.let { store.category(it)?.key } ?: "custom"
                when {
                    catKey == "seed_loans_in" || t.debtId != null -> ReportBucket.BORROWED_MONEY
                    catKey == "seed_asset_sale" -> ReportBucket.ASSET_SALE_PROCEEDS
                    else -> ReportBucket.EARNED_INCOME
                }
            }
            TxType.ASSET_SALE -> ReportBucket.ASSET_SALE_PROCEEDS
            TxType.EXPENSE -> ReportBucket.LIVING_EXPENSE
            TxType.TRANSFER -> ReportBucket.TRANSFER_NEUTRAL
            TxType.DEBT_PRINCIPAL_PAYMENT -> ReportBucket.PRINCIPAL_REPAYMENT
            TxType.FINANCING_COST -> ReportBucket.FINANCING_COST
            TxType.ASSET_PURCHASE -> ReportBucket.INVESTMENT_OUT
            TxType.LOAN_GIVEN -> ReportBucket.LOAN_GIVEN_OUT
            TxType.LOAN_REPAYMENT_RECEIVED -> ReportBucket.LOAN_REPAYMENT_IN
        }
    }

    /** Amount of [t] in base currency using the rate SNAPSHOT stored on the transaction (D5). */
    fun baseAmount(t: Transaction): Long = t.baseMinor(baseCurrency)

    fun inRange(profileId: Id, range: LongRange, type: TxType? = null): List<Transaction> =
        store.transactions(profileId).filter { it.dateMillis in range && (type == null || it.type == type) }

    // ---------------------------------------------------------------- period summary

    data class BucketTotals(val bucket: ReportBucket, val totalMinor: Long, val count: Int)

    fun totalsByBucket(profileId: Id, range: LongRange): Map<ReportBucket, Long> {
        val out = mutableMapOf<ReportBucket, Long>()
        inRange(profileId, range).forEach { t -> out[bucket(t)] = (out[bucket(t)] ?: 0L) + baseAmount(t) }
        return out
    }

    data class PeriodSummary(
        val range: LongRange,
        val earnedIncomeMinor: Long,
        val borrowedMoneyMinor: Long,
        val assetSaleProceedsMinor: Long,
        val livingExpenseMinor: Long,
        val principalRepaymentMinor: Long,
        val financingCostMinor: Long,
        val investmentOutMinor: Long,
        val loanGivenOutMinor: Long,
        val loanRepaymentInMinor: Long,
        val netCashflowMinor: Long,
        val savingsRatePct: Int
    )

    fun periodSummary(profileId: Id, range: LongRange): PeriodSummary {
        val b = totalsByBucket(profileId, range)
        fun g(k: ReportBucket) = b[k] ?: 0L
        val earned = g(ReportBucket.EARNED_INCOME)
        val living = g(ReportBucket.LIVING_EXPENSE)
        val principal = g(ReportBucket.PRINCIPAL_REPAYMENT)
        val financing = g(ReportBucket.FINANCING_COST)
        val net = earned - living
        return PeriodSummary(
            range = range,
            earnedIncomeMinor = earned,
            borrowedMoneyMinor = g(ReportBucket.BORROWED_MONEY),
            assetSaleProceedsMinor = g(ReportBucket.ASSET_SALE_PROCEEDS),
            livingExpenseMinor = living,
            principalRepaymentMinor = principal,
            financingCostMinor = financing,
            investmentOutMinor = g(ReportBucket.INVESTMENT_OUT),
            loanGivenOutMinor = g(ReportBucket.LOAN_GIVEN_OUT),
            loanRepaymentInMinor = g(ReportBucket.LOAN_REPAYMENT_IN),
            netCashflowMinor = net,
            savingsRatePct = if (earned == 0L) 0 else ((net.toDouble() / earned) * 100).toInt()
        )
    }

    // ---------------------------------------------------------------- categories

    data class CategoryTotal(val categoryId: Id?, val nameKey: String?, val name: String, val totalMinor: Long, val count: Int, val transactionIds: List<Id>)

    /** Spend per main category; subcategories roll up into their main. */
    fun spendByMainCategory(profileId: Id, range: LongRange): List<CategoryTotal> {
        val cats = store.categories(profileId).associateBy { it.id }
        val map = linkedMapOf<Id?, MutableList<Transaction>>()
        inRange(profileId, range).filter { bucket(it) == ReportBucket.LIVING_EXPENSE }.forEach { t ->
            val main = t.categoryId?.let { id -> var c = cats[id]; while (c?.parentId != null) c = cats[c.parentId]; c?.id }
            map.getOrPut(main) { mutableListOf() }.add(t)
        }
        return map.map { (mainId, list) ->
            val c = mainId?.let { cats[it] }
            CategoryTotal(mainId, c?.key, c?.name ?: "—", list.sumOf { baseAmount(it) }, list.size, list.map { it.id })
        }.sortedByDescending { it.totalMinor }
    }

    fun spendBySubCategory(profileId: Id, range: LongRange, mainCategoryId: Id): List<CategoryTotal> {
        val cats = store.categories(profileId).associateBy { it.id }
        val list = inRange(profileId, range).filter { t ->
            bucket(t) == ReportBucket.LIVING_EXPENSE && t.categoryId?.let { id ->
                var c = cats[id]; while (c != null && c.parentId != null && c.parentId != mainCategoryId) c = cats[c.parentId]; c?.parentId == mainCategoryId || c?.id == mainCategoryId
            } == true
        }
        return list.groupBy { it.categoryId }.map { (cid, txns) ->
            val c = cid?.let { cats[it] }
            CategoryTotal(cid, c?.key, c?.name ?: "—", txns.sumOf { baseAmount(it) }, txns.size, txns.map { it.id })
        }.sortedByDescending { it.totalMinor }
    }

    fun spendForCategory(profileId: Id, range: LongRange, categoryId: Id): Long {
        val cats = store.categories(profileId)
        val ids = descendantIds(categoryId, cats)
        return inRange(profileId, range)
            .filter { bucket(it) == ReportBucket.LIVING_EXPENSE && it.categoryId in ids }
            .sumOf { baseAmount(it) }
    }

    fun transactionsForCategory(profileId: Id, range: LongRange, categoryId: Id): List<Transaction> {
        val ids = descendantIds(categoryId, store.categories(profileId))
        return inRange(profileId, range).filter { it.categoryId in ids }
    }

    fun transactionsForProject(profileId: Id, range: LongRange, projectId: Id): List<Transaction> =
        inRange(profileId, range).filter { it.projectId == projectId }

    fun projectPL(profileId: Id, projectId: Id): Pair<Long, Long> {
        val txns = store.transactions(profileId).filter { it.projectId == projectId }
        val income = txns.filter { bucket(it) == ReportBucket.EARNED_INCOME }.sumOf { baseAmount(it) }
        val expense = txns.filter { bucket(it) == ReportBucket.LIVING_EXPENSE }.sumOf { baseAmount(it) }
        return income to expense
    }

    private fun descendantIds(rootId: Id, cats: List<Category>): Set<Id> {
        val out = mutableSetOf(rootId)
        var changed = true
        while (changed) {
            changed = false
            cats.forEach { c -> if (c.parentId != null && c.parentId in out && out.add(c.id)) changed = true }
        }
        return out
    }

    // ---------------------------------------------------------------- net worth (R11)

    data class NetWorth(val accountBalancesMinor: Long, val assetValuesMinor: Long, val liabilitiesMinor: Long) {
        val netWorthMinor: Long get() = accountBalancesMinor + assetValuesMinor - liabilitiesMinor
    }

    fun netWorth(profileId: Id, goldPrices: Map<Int, Long>): NetWorth {
        val balances = store.accountBalancesBase(profileId, baseCurrency)
        val assets = store.assets(profileId).filter { !it.closed }.sumOf { a ->
            if (a.isGold) convert(a.currentValueAtPrices(goldPrices), a.currencyCode) else convert(a.currentValueMinor, a.currencyCode)
        }
        val investments = store.investments(profileId).filter { !it.closed }.sumOf { convert(it.currentValueMinor, "EGP") }
        val liabilities = store.debts(profileId).filter { it.direction == DebtDirection.OWE && !it.closed }
            .sumOf { convert(it.remainingMinor, it.currencyCode) }
        return NetWorth(balances.values.sum(), assets + investments, liabilities)
    }

    /** Account balances in base currency: opening + every movement, transfers included. */
    fun accountBalances(profileId: Id): Map<Id, Long> = store.accountBalancesBase(profileId, baseCurrency)

    private fun convert(minor: Long, code: String): Long =
        com.abulkhair.wealthlab.core.money.Money.convertToBaseMinor(minor, code, baseCurrency, BigDecimal.ONE)

    // ---------------------------------------------------------------- trend series (charts)

    data class Point(val x: Long, val label: String, val valueMinor: Long)

    fun monthlyTrend(profileId: Id, months: Int, now: Long = System.currentTimeMillis()): List<PeriodSummary> {
        val zone = com.abulkhair.wealthlab.core.time.WlTime.zone()
        val end = com.abulkhair.wealthlab.core.time.WlTime.monthOf(now, zone)
        return (months - 1 downTo 0).map { back ->
            val ym = end.minusMonths(back.toLong())
            periodSummary(profileId, com.abulkhair.wealthlab.core.time.WlTime.monthRange(ym, zone))
        }
    }
}

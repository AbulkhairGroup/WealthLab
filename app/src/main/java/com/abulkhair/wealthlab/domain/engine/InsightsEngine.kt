package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal

/**
 * Builds the one object every screen (dashboard, widget, assistant, reports) reads its numbers from.
 * Anything that shows a total calls this, so the numbers can never disagree between screens (D2).
 */
class InsightsEngine(
    private val store: AccountingStore,
    private val engine: AccountingEngine,
    private val baseCurrency: String = "EGP",
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val reports = ReportEngine(store, baseCurrency)

    fun goalProgress(profileId: Id, goal: Goal, monthlySavingRate: Long? = null): GoalProgress {
        val now = clock()
        val percent = if (goal.targetMinor <= 0) 0 else ((goal.savedMinor.toDouble() / goal.targetMinor) * 100).toInt().coerceIn(0, 100)
        val remaining = (goal.targetMinor - goal.savedMinor).coerceAtLeast(0)
        val monthsLeft: Long? = goal.deadlineMillis?.let { d ->
            val days = com.abulkhair.wealthlab.core.time.WlTime.daysBetween(com.abulkhair.wealthlab.core.time.WlTime.toLocalDate(now), com.abulkhair.wealthlab.core.time.WlTime.toLocalDate(d))
            Math.ceil(days / 30.44).toLong().coerceAtLeast(0)
        }
        val monthlyNeeded = if (monthsLeft != null && monthsLeft > 0) (remaining + monthsLeft - 1) / monthsLeft else remaining
        // Average monthly allocation actually made to this goal over its life (pure arithmetic).
        val allocations = store.transactions(profileId).filter { it.goalId == goal.id && it.goalAllocation }
        val rate = monthlySavingRate ?: run {
            val total = allocations.sumOf { reports.baseAmount(it) }
            val first = allocations.minOfOrNull { it.dateMillis }
            if (first == null || total == 0L) 0L else {
                val months = (com.abulkhair.wealthlab.core.time.WlTime.daysBetween(
                    com.abulkhair.wealthlab.core.time.WlTime.toLocalDate(first), com.abulkhair.wealthlab.core.time.WlTime.toLocalDate(now)
                ).coerceAtLeast(30)) / 30.44
                Math.max(1.0, months).let { (total / it).toLong() }
            }
        }
        val eta = if (rate > 0) (remaining + rate - 1) / rate else null
        return GoalProgress(goal, percent, remaining, monthsLeft, monthlyNeeded, eta)
    }

    fun budgetStatus(profileId: Id, budget: Budget, range: LongRange): BudgetStatus {
        val spent = reports.spendForCategory(profileId, range, budget.categoryId)
        val txns = reports.transactionsForCategory(profileId, range, budget.categoryId)
            .filter { reports.bucket(it) == ReportBucket.LIVING_EXPENSE }
        val percent = if (budget.amountMinor <= 0) 0 else ((spent.toDouble() / budget.amountMinor) * 100).toInt()
        return BudgetStatus(budget, spent, percent, spent > budget.amountMinor, txns.map { it.id })
    }

    /** The current monthly window for a budget (MONTHLY) or its custom range. */
    fun budgetRange(budget: Budget): LongRange {
        val zone = com.abulkhair.wealthlab.core.time.WlTime.zone()
        if (budget.periodKind == BudgetPeriod.CUSTOM && budget.endDateMillis != null) {
            return budget.startDateMillis..budget.endDateMillis
        }
        return com.abulkhair.wealthlab.core.time.WlTime.monthRange(
            com.abulkhair.wealthlab.core.time.WlTime.monthOf(clock(), zone), zone
        )
    }

    fun snapshot(profileId: Id, goldPrices: Map<Int, Long>): ProfileSnapshot {
        val zone = com.abulkhair.wealthlab.core.time.WlTime.zone()
        val range = com.abulkhair.wealthlab.core.time.WlTime.monthRange(com.abulkhair.wealthlab.core.time.WlTime.monthOf(clock(), zone), zone)
        val nw = reports.netWorth(profileId, goldPrices)
        val month = reports.periodSummary(profileId, range)
        val budgets = store.budgets(profileId).filter { !it.archived }.map { budgetStatus(profileId, it, budgetRange(it)) }
        val goals = store.goals(profileId).filter { !it.archived }.map { goalProgress(profileId, it) }
        val due = store.debts(profileId).filter { it.direction == DebtDirection.OWE && !it.closed }
            .sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }
        val reminders = store.reminders(profileId).filter { !it.done && it.triggerMillis >= clock() - 86_400_000L }
            .sortedBy { it.triggerMillis }.take(20)
        return ProfileSnapshot(
            profileId = profileId,
            netWorthMinor = nw.netWorthMinor,
            accountTotalMinor = nw.accountBalancesMinor,
            assetTotalMinor = nw.assetValuesMinor,
            liabilityTotalMinor = nw.liabilitiesMinor,
            month = month,
            accountBalances = reports.accountBalances(profileId),
            budgets = budgets,
            goals = goals,
            debtsDue = due,
            upcomingReminders = reminders
        )
    }
}

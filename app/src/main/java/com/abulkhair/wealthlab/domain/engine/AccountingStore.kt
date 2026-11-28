package com.abulkhair.wealthlab.domain.engine

import com.abulkhair.wealthlab.domain.model.*

/**
 * The persistence boundary the AccountingEngine needs. Implemented twice:
 *  - [com.abulkhair.wealthlab.data.repo.RoomAccountingStore] for the app (wraps DAOs in Room @Transaction)
 *  - [com.abulkhair.wealthlab.domain.engine.InMemoryAccountingStore] for pure-JVM tests and previews
 *
 * All multi-row operations (R9) are performed inside one transaction by the implementation, so a
 * failure rolls back everything.
 */
interface AccountingStore {
    // -------- reads (scoped by profile) --------
    fun profile(profileId: Id): Profile?
    fun accounts(profileId: Id): List<Account>
    fun account(id: Id): Account?
    fun categories(profileId: Id): List<Category>
    fun category(id: Id): Category?
    fun tags(profileId: Id): List<Tag>
    fun transactions(profileId: Id): List<Transaction>
    fun transactionsFor(accountId: Id): List<Transaction>
    fun transaction(id: Id): Transaction?
    fun debts(profileId: Id): List<Debt>
    fun debt(id: Id): Debt?
    fun assets(profileId: Id): List<Asset>
    fun asset(id: Id): Asset?
    fun investments(profileId: Id): List<Investment>
    fun investment(id: Id): Investment?
    fun goals(profileId: Id): List<Goal>
    fun goal(id: Id): Goal?
    fun budgets(profileId: Id): List<Budget>
    fun budget(id: Id): Budget?
    fun projects(profileId: Id): List<Project>
    fun project(id: Id): Project?
    fun gameyas(profileId: Id): List<Gameya>
    fun gameya(id: Id): Gameya?
    fun rounds(gameyaId: Id): List<GameyaRound>
    fun round(id: Id): GameyaRound?
    fun recurringRules(profileId: Id): List<RecurringRule>
    fun reminders(profileId: Id): List<Reminder>
    fun exchangeRates(profileId: Id): List<ExchangeRate>
    fun aliases(profileId: Id): List<AliasRule>

    // -------- writes --------
    fun insertUser(u: User): Id
    fun insertProfile(p: Profile): Id
    fun insertAccount(a: Account): Id
    fun updateAccount(a: Account)
    fun insertCategory(c: Category): Id
    fun updateCategory(c: Category)
    fun insertTag(t: Tag): Id
    fun updateTag(t: Tag)
    fun deleteTag(id: Id)

    fun insertTransaction(t: Transaction): Id
    fun updateTransaction(t: Transaction)
    fun deleteTransaction(id: Id)

    fun insertDebt(d: Debt): Id
    fun updateDebt(d: Debt)
    fun insertAsset(a: Asset): Id
    fun updateAsset(a: Asset)
    fun insertInvestment(i: Investment): Id
    fun updateInvestment(i: Investment)
    fun insertGoal(g: Goal): Id
    fun updateGoal(g: Goal)
    fun insertBudget(b: Budget): Id
    fun updateBudget(b: Budget)
    fun insertProject(p: Project): Id
    fun updateProject(p: Project)
    fun insertGameya(g: Gameya): Id
    fun updateGameya(g: Gameya)
    fun insertRound(r: GameyaRound): Id
    fun updateRound(r: GameyaRound)
    fun insertRecurringRule(r: RecurringRule): Id
    fun updateRecurringRule(r: RecurringRule)
    fun insertReminder(r: Reminder): Id
    fun updateReminder(r: Reminder)
    fun insertExchangeRate(r: ExchangeRate): Id
    fun updateExchangeRate(r: ExchangeRate)
    fun deleteExchangeRate(id: Id)
    fun insertAlias(a: AliasRule): Id
    fun updateAlias(a: AliasRule)
    fun deleteAlias(id: Id)

    // -------- M9/M29/M30: notes, saved calculations and scheduled exports --------
    // These are first-class profile rows (not append-only), so they get the same scoping rule as
    // every other entity: nothing leaks across profiles.
    fun notes(profileId: Id): List<Note>
    fun notesFor(profileId: Id, linkedType: LinkedType, linkedId: Id): List<Note>
    fun insertNote(n: Note): Id
    fun updateNote(n: Note)
    fun deleteNote(id: Id)

    fun savedCalculations(profileId: Id): List<SavedCalculation>
    fun insertSavedCalculation(c: SavedCalculation): Id
    fun deleteSavedCalculation(id: Id)

    fun exportSchedules(profileId: Id): List<com.abulkhair.wealthlab.domain.export.ExportSchedule>
    fun insertExportSchedule(s: com.abulkhair.wealthlab.domain.export.ExportSchedule): Id
    fun updateExportSchedule(s: com.abulkhair.wealthlab.domain.export.ExportSchedule)
    fun deleteExportSchedule(id: Id)

    /** Runs [block] inside one database transaction (Room: withTransaction). Atomic for R9. */
    fun <T> atomic(block: () -> T): T
}

/** Kinds of failure the engine can raise, with user-facing i18n keys. */
class EngineException(val messageKey: String, val args: Map<String, String> = emptyMap(), cause: Throwable? = null) :
    RuntimeException(messageKey, cause)

/** Result of a write: what changed, so the UI can show it and undo it. */
data class WriteResult(
    val transactionIds: List<Id>,
    val debtId: Id? = null,
    val assetId: Id? = null,
    val goalId: Id? = null,
    val investmentId: Id? = null,
    val roundId: Id? = null,
    val summaryKey: String = "saved",
    val summaryArgs: Map<String, String> = emptyMap()
)

/** A field-level preview of an edit's side effects, shown before saving (R13). */
data class SideEffect(val labelKey: String, val before: String, val after: String, val args: Map<String, String> = emptyMap())

/** Balance helpers shared by every [AccountingStore] implementation (balances are always derived). */
fun AccountingStore.accountBalancesBase(profileId: Id, baseCurrency: String): Map<Id, Long> {
    val out = linkedMapOf<Id, Long>()
    accounts(profileId).forEach { a -> out[a.id] = a.openingBalanceMinor }
    transactions(profileId).forEach { t ->
        val minor = t.amountMinor
        val inBase = if (t.currencyCode.equals(baseCurrency, ignoreCase = true)) minor
        else com.abulkhair.wealthlab.core.money.Money.convertToBaseMinor(minor, t.currencyCode, baseCurrency, t.rateToBase)
        val signed = if (t.type.isOutflow) -inBase else inBase
        out[t.accountId] = (out[t.accountId] ?: 0L) + signed
        t.transferAccountId?.let { dest -> out[dest] = (out[dest] ?: 0L) + inBase }
    }
    return out
}

/** Full profile summary used by the dashboard, the assistant and the widget. */
data class ProfileSnapshot(
    val profileId: Id,
    val netWorthMinor: Long,
    val accountTotalMinor: Long,
    val assetTotalMinor: Long,
    val liabilityTotalMinor: Long,
    val month: com.abulkhair.wealthlab.domain.engine.ReportEngine.PeriodSummary,
    val accountBalances: Map<Id, Long>,
    val budgets: List<BudgetStatus>,
    val goals: List<GoalProgress>,
    val debtsDue: List<Debt>,
    val upcomingReminders: List<Reminder>
)

data class BudgetStatus(
    val budget: Budget,
    val spentMinor: Long,
    val percent: Int,
    val over: Boolean,
    val transactionIds: List<Id>
)

data class GoalProgress(
    val goal: com.abulkhair.wealthlab.domain.model.Goal,
    val percent: Int,
    val remainingMinor: Long,
    val monthsLeft: Long?,
    val monthlyNeededMinor: Long,
    val etaMonths: Long?
)

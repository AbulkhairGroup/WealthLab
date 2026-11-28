package com.abulkhair.wealthlab.domain.model

import java.math.BigDecimal

/**
 * Domain models. Deliberately plain Kotlin data classes with no Android or Room annotations:
 * the accounting engine, reports, assistant and filters operate on THESE, so every rule can be
 * tested on a pure JVM. The data layer maps them 1:1 to Room entities (see data/db/Entities.kt).
 *
 * Uniqueness of ids is global (auto-increment). Every row carries profileId; profiles carry userId.
 * That two-level scoping is what guarantees zero data leakage between users (F7).
 */

typealias Id = Long

const val NO_ID = 0L

enum class TxType {
    EXPENSE, INCOME, TRANSFER, ASSET_PURCHASE, ASSET_SALE,
    DEBT_PRINCIPAL_PAYMENT, FINANCING_COST, LOAN_GIVEN, LOAN_REPAYMENT_RECEIVED;

    /** Money leaves the source account. */
    val isOutflow: Boolean get() = this in setOf(EXPENSE, TRANSFER, ASSET_PURCHASE, DEBT_PRINCIPAL_PAYMENT, FINANCING_COST, LOAN_GIVEN)

    /** Money enters the destination/source account. */
    val isInflow: Boolean get() = !isOutflow

    /** NET effect on income/expense reporting balance (transfers and loans are excluded from both). */
    val affectsIncomeStatement: Boolean
        get() = this in setOf(EXPENSE, INCOME, ASSET_SALE, DEBT_PRINCIPAL_PAYMENT, FINANCING_COST, ASSET_PURCHASE)
}

enum class CategoryKind { EXPENSE, INCOME, BOTH }

enum class AssetKind { GOLD_BAR, GOLD_COIN, GOLD_SCRAP, OTHER;
    val isGold: Boolean get() = this != OTHER
}

enum class DebtDirection { OWE, OWED }

enum class AccountType { CASH, BANK, WALLET, SAVINGS, OTHER }

enum class BudgetPeriod { MONTHLY, CUSTOM }

/** M6 — a budget can track any kind of money movement, not only spending. */
enum class BudgetType { EXPENSE, INCOME, DEBT, ASSET, SAVING, PROJECT, GAMEYA }

/**
 * M9 — how a goal's span and deposit plan are derived.
 *  - MONTH/YEAR: a repeating window from [Goal.startDateMillis]
 *  - CUSTOM: an explicit start/end pair
 *  - CALCULATED: derived from the deposit plan (count × value) and the target, so the app tells the
 *    user when the plan does not actually reach the target instead of silently accepting it.
 */
enum class GoalPeriod { MONTH, YEAR, CUSTOM, CALCULATED }

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

enum class LinkedType { DEBT, LOAN, ASSET, GOAL, PROJECT, BUDGET, GAMEYA, RECURRING, ACCOUNT, CATEGORY, CARD, TRANSACTION, NOTE }

/** Report buckets — R7: these are NEVER merged in a headline. */
enum class ReportBucket {
    EARNED_INCOME, BORROWED_MONEY, ASSET_SALE_PROCEEDS,
    LIVING_EXPENSE, PRINCIPAL_REPAYMENT, FINANCING_COST, INVESTMENT_OUT,
    LOAN_GIVEN_OUT, LOAN_REPAYMENT_IN, TRANSFER_NEUTRAL, UNCLASSIFIED;

    val isIncomeSide: Boolean get() = this in setOf(EARNED_INCOME, BORROWED_MONEY, ASSET_SALE_PROCEEDS, LOAN_REPAYMENT_IN)
    val isExpenseSide: Boolean get() = this in setOf(LIVING_EXPENSE, PRINCIPAL_REPAYMENT, FINANCING_COST, INVESTMENT_OUT, LOAN_GIVEN_OUT)
}

data class User(
    val id: Id = NO_ID,
    val name: String,
    val avatarColor: Long,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val createdAt: Long = 0L,
    val isDemo: Boolean = false
) {
    val hasPin: Boolean get() = !pinHash.isNullOrBlank() && !pinSalt.isNullOrBlank()
}

data class Profile(
    val id: Id = NO_ID,
    val userId: Id,
    val name: String,
    val color: Long,
    val createdAt: Long = 0L,
    val themeId: String? = null // per-profile theme override (M20)
)

data class Account(
    val id: Id = NO_ID,
    val profileId: Id,
    val name: String,
    val type: AccountType = AccountType.CASH,
    val currencyCode: String = "EGP",
    val openingBalanceMinor: Long = 0L,
    val archived: Boolean = false,
    val sortOrder: Int = 0
)

data class Category(
    val id: Id = NO_ID,
    val profileId: Id,
    val parentId: Id? = null,
    val name: String,
    val nameAr: String? = null,
    val kind: CategoryKind = CategoryKind.EXPENSE,
    val iconKey: String = "tag",
    val color: Long = 0xFF65A7C2,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
    /** stable key for seeded categories ("seed_food"); custom ones use "custom" */
    val key: String = "custom"
) {
    val isMain: Boolean get() = parentId == null || parentId == NO_ID
}

data class Tag(val id: Id = NO_ID, val profileId: Id, val name: String)

data class Transaction(
    val id: Id = NO_ID,
    val profileId: Id,
    val accountId: Id,
    val type: TxType,
    val amountMinor: Long,
    val currencyCode: String,
    val rateToBase: BigDecimal,
    val transferAccountId: Id? = null,
    val categoryId: Id? = null,
    val note: String = "",
    val dateMillis: Long,
    val debtId: Id? = null,
    val loanId: Id? = null,
    val assetId: Id? = null,
    val goalId: Id? = null,
    val projectId: Id? = null,
    val gameyaId: Id? = null,
    val recurringRuleId: Id? = null,
    val createdAt: Long = 0L,
    val investmentId: Id? = null,
    val budgetId: Id? = null,
    val tagIds: List<Id> = emptyList(),
    /** true when this movement is money allocated INTO a goal (R10) — excluded from living expenses */
    val goalAllocation: Boolean = false
) {
    /** Amount expressed in the base currency using the SNAPSHOT rate (never the live rate). */
    fun baseMinor(baseCode: String): Long =
        com.abulkhair.wealthlab.core.money.Money.convertToBaseMinor(amountMinor, currencyCode, baseCode, rateToBase)
}

data class Attachment(
    val id: Id = NO_ID,
    val transactionId: Id,
    val filePath: String,
    val mimeType: String = "image/jpeg",
    val createdAt: Long = 0L
)

data class Debt(
    val id: Id = NO_ID,
    val profileId: Id,
    val counterparty: String,
    val direction: DebtDirection,
    val principalMinor: Long,
    val remainingMinor: Long,
    val currencyCode: String,
    val startDateMillis: Long,
    val dueDateMillis: Long? = null,
    val note: String = "",
    val closed: Boolean = false,
    val installmentMinor: Long = 0L,
    val rateToBase: BigDecimal = BigDecimal.ONE
)

data class Asset(
    val id: Id = NO_ID,
    val profileId: Id,
    val kind: AssetKind,
    val name: String,
    val manufacturer: String? = null,
    /** thousandths of a gram, so 10 g = 10_000. Integer math only. */
    val gramsMilli: Long = 0L,
    val karat: Int? = null,
    /** purchase price per gram, in [currencyCode] minor units (gold only) */
    val gramPriceMinor: Long = 0L,
    /** total workmanship paid (negative = cashback received) */
    val workmanshipMinor: Long = 0L,
    /** units for non-gold assets (1000 = 1 unit) */
    val quantityMilli: Long = 1000L,
    val purchaseTotalMinor: Long = 0L,
    val currentValueMinor: Long = 0L,
    val currencyCode: String = "EGP",
    val purchaseDateMillis: Long,
    val closed: Boolean = false,
    val closedDateMillis: Long? = null,
    val saleProceedsMinor: Long = 0L,
    val note: String = ""
) {
    val isGold: Boolean get() = kind.isGold

    /** grams as a decimal for display (10.5 g). */
    fun gramsDecimal(): BigDecimal = BigDecimal.valueOf(gramsMilli).divide(BigDecimal.valueOf(1000))

    /** R1/F3: cost basis = grams × purchase gram price + workmanship. */
    fun costBasisMinor(): Long {
        if (!isGold) return purchaseTotalMinor
        val grams = BigDecimal.valueOf(gramsMilli).divide(BigDecimal.valueOf(1000))
        val price = BigDecimal.valueOf(gramPriceMinor).multiply(grams)
        return price.setScale(0, java.math.RoundingMode.HALF_UP).longValueExact() + workmanshipMinor
    }

    /** Section 7: value = grams × current gram price (per karat, user-maintained). */
    fun currentValueAtPrices(prices: Map<Int, Long>): Long {
        if (!isGold) return currentValueMinor
        val gramPrice = currentGramPrice(prices)
        val grams = BigDecimal.valueOf(gramsMilli).divide(BigDecimal.valueOf(1000))
        return BigDecimal.valueOf(gramPrice).multiply(grams).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
    }

    fun currentGramPrice(prices: Map<Int, Long>): Long {
        karat?.let { k -> prices[k]?.let { return it } }
        return prices[24] ?: prices.values.maxOrNull() ?: 0L
    }

    fun profitAtPrices(prices: Map<Int, Long>): Long = currentValueAtPrices(prices) - costBasisMinor()
}

data class Investment(
    val id: Id = NO_ID,
    val profileId: Id,
    val name: String,
    val type: String,
    val costMinor: Long,
    val currentValueMinor: Long,
    val note: String = "",
    val realisedMinor: Long = 0L,
    val closed: Boolean = false
)

data class Goal(
    val id: Id = NO_ID,
    val profileId: Id,
    val name: String,
    val targetMinor: Long,
    /** cached sum of linked allocation transactions; the engine keeps it equal to the linked sum */
    val savedMinor: Long = 0L,
    val deadlineMillis: Long? = null,
    val color: Long = 0xFF65A7C2,
    val isSinkingFund: Boolean = false,
    val linkedCategoryId: Id? = null,
    val monthlySuggestionMinor: Long = 0L,
    val archived: Boolean = false,
    // ---- M9 additions (all defaulted, so existing call sites keep compiling) ----
    val periodKind: GoalPeriod = GoalPeriod.CUSTOM,
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    /** classification of the goal's own category (optional) */
    val categoryId: Id? = null,
    val notes: String = "",
    /** deposit plan: N deposits of X each; either side may be null and is then derived */
    val depositCount: Int? = null,
    val depositValueMinor: Long? = null,
    val tagIds: List<Id> = emptyList()
) {
    /** Total the deposit plan would save, or null when the plan is incomplete. */
    val depositPlanTotalMinor: Long?
        get() {
            val n = depositCount ?: return null
            val v = depositValueMinor ?: return null
            return n.toLong() * v
        }

    /**
     * M9: the plan must reach the target. When it does not, the goal is flagged rather than quietly
     * under-funded — the UI shows "plan saves 40,000 of 60,000".
     */
    val depositPlanMatchesTarget: Boolean
        get() = depositPlanTotalMinor?.let { it >= targetMinor } ?: true

    val depositPlanShortfallMinor: Long
        get() = (depositPlanTotalMinor ?: targetMinor).let { if (it >= targetMinor) 0L else targetMinor - it }

    /** Derived per-deposit amount when the user gave a count + target but no value. */
    fun derivedDepositValueMinor(): Long? {
        val n = depositCount ?: return depositValueMinor
        if (n <= 0) return depositValueMinor
        return (targetMinor + n - 1) / n  // round UP: N deposits must cover the target
    }

    fun derivedDepositCount(): Int? {
        val v = depositValueMinor ?: return depositCount
        if (v <= 0) return depositCount
        return ((targetMinor + v - 1) / v).toInt()
    }
}

data class Budget(
    val id: Id = NO_ID,
    val profileId: Id,
    val categoryId: Id,
    val periodKind: BudgetPeriod = BudgetPeriod.MONTHLY,
    val amountMinor: Long,
    val startDateMillis: Long,
    val endDateMillis: Long? = null,
    val currencyCode: String = "EGP",
    val alertAtPercent: Int = 80,
    val archived: Boolean = false,
    /** M6: budgets are nameable, and several may share one category */
    val name: String = "",
    val type: BudgetType = BudgetType.EXPENSE
)

data class Project(
    val id: Id = NO_ID,
    val profileId: Id,
    val name: String,
    val note: String = "",
    val archived: Boolean = false
)

data class Gameya(
    val id: Id = NO_ID,
    val profileId: Id,
    val name: String,
    val contributionMinor: Long,
    val memberCount: Int,
    /** 1-based position of the user in the payout order */
    val myPosition: Int,
    /** first day of the starting month, epoch millis */
    val startMonthMillis: Long,
    val active: Boolean = true,
    val note: String = "",
    val currencyCode: String = "EGP",
    val memberNames: List<String> = emptyList()
) {
    val payoutMinor: Long get() = contributionMinor * memberCount.toLong()
}

data class GameyaRound(
    val id: Id = NO_ID,
    val gameyaId: Id,
    val profileId: Id,
    val index: Int,
    val receiverName: String,
    val monthMillis: Long,
    val contributionPaid: Boolean = false,
    val payoutReceived: Boolean = false,
    val contributionTransactionId: Id? = null,
    val payoutTransactionId: Id? = null
)

data class RecurringRule(
    val id: Id = NO_ID,
    val profileId: Id,
    /** serialized template: type/amount/account/category/note/links */
    val templateJson: String,
    val frequency: Frequency,
    val interval: Int = 1,
    val nextRunMillis: Long,
    val endDateMillis: Long? = null,
    val active: Boolean = true,
    val lastRunMillis: Long? = null,
    val runCount: Int = 0,
    val title: String = ""
)

data class Reminder(
    val id: Id = NO_ID,
    val profileId: Id,
    val title: String,
    val body: String = "",
    val triggerMillis: Long,
    val linkedType: LinkedType? = null,
    val linkedId: Id? = null,
    val done: Boolean = false,
    val fired: Boolean = false
)

data class ExchangeRate(
    val id: Id = NO_ID,
    val profileId: Id,
    val fromCode: String,
    val toCode: String,
    val rate: BigDecimal,
    val updatedAt: Long = 0L
)

data class SavedFilter(
    val id: Id = NO_ID,
    val profileId: Id,
    val entityType: String,
    val name: String,
    val json: String,
    val createdAt: Long = 0L
)

/** Learned correction from Quick Entry (M21/F9): a phrase maps to a category/subcategory. */
data class AliasRule(
    val id: Id = NO_ID,
    val profileId: Id,
    val phrase: String,
    val categoryId: Id,
    val subCategoryId: Id? = null,
    val hits: Int = 0
)

data class UserSettingRow(val key: String, val value: String)

/** Aggregated account balance used by dashboard/reports. */
data class AccountBalance(val account: Account, val balanceMinor: Long, val balanceBaseMinor: Long)


/** M29 — a calculation the user chose to keep, optionally attached to the record it was used in. */
data class SavedCalculation(
    val id: Id = NO_ID,
    val profileId: Id,
    val name: String? = null,
    val expression: String,
    val resultMinor: Long,
    val currencyCode: String? = null,
    val linkedType: LinkedType? = null,
    val linkedId: Id? = null,
    val createdAt: Long = 0L
)

/** A free-form note, optionally attached to any record (Note is already a [LinkedType]). */
data class Note(
    val id: Id = NO_ID,
    val profileId: Id,
    val title: String,
    val body: String = "",
    val linkedType: LinkedType? = null,
    val linkedId: Id? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
) {
    val isLinked: Boolean get() = linkedType != null && linkedId != null
}

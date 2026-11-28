package com.abulkhair.wealthlab.data.db

import com.abulkhair.wealthlab.domain.export.ExportFrequency
import com.abulkhair.wealthlab.domain.export.ExportKind
import com.abulkhair.wealthlab.domain.export.ExportPeriod
import com.abulkhair.wealthlab.domain.export.ExportSchedule
import com.abulkhair.wealthlab.domain.model.BudgetType
import com.abulkhair.wealthlab.domain.model.GoalPeriod
import com.abulkhair.wealthlab.domain.model.LinkedType
import com.abulkhair.wealthlab.domain.model.Note
import com.abulkhair.wealthlab.domain.model.SavedCalculation

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.abulkhair.wealthlab.domain.model.*

/**
 * Room schema v2 (Section 9 of master prompt v1.13, field-for-field).
 * Rules: every foreign key is indexed (scale requirement), money is Long minor units,
 * rates are TEXT (BigDecimal serialised losslessly), timestamps are epoch millis.
 *
 * Deleting a profile cascades to every child table so a deleted space can never leave orphans;
 * users/profiles are always scoped in queries, which is what prevents cross-user leakage (F7).
 */

const val SCHEMA_VERSION = 2

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val avatarColor: Long,
    val pinHash: String? = null,
    val pinSalt: String? = null,
    val createdAt: Long,
    val isDemo: Boolean = false
) {
    fun toDomain() = User(id, name, avatarColor, pinHash, pinSalt, createdAt, isDemo)
    companion object { fun from(u: User) = UserEntity(u.id, u.name, u.avatarColor, u.pinHash, u.pinSalt, u.createdAt, u.isDemo) }
}

@Entity(
    tableName = "profiles",
    foreignKeys = [ForeignKey(entity = UserEntity::class, parentColumns = ["id"], childColumns = ["userId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("userId")]
)
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: Long,
    val name: String,
    val color: Long,
    val createdAt: Long,
    val themeId: String? = null
) {
    fun toDomain() = Profile(id, userId, name, color, createdAt, themeId)
    companion object { fun from(p: Profile) = ProfileEntity(p.id, p.userId, p.name, p.color, p.createdAt, p.themeId) }
}

@Entity(
    tableName = "accounts",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val type: String,
    val currencyCode: String,
    val openingBalanceMinor: Long,
    val archived: Boolean,
    val sortOrder: Int
) {
    fun toDomain() = Account(id, profileId, name, AccountType.valueOf(type), currencyCode, openingBalanceMinor, archived, sortOrder)
    companion object {
        fun from(a: Account) = AccountEntity(a.id, a.profileId, a.name, a.type.name, a.currencyCode, a.openingBalanceMinor, a.archived, a.sortOrder)
    }
}

@Entity(
    tableName = "categories",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("parentId"), Index("key")]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val parentId: Long? = null,
    val name: String,
    val nameAr: String? = null,
    val kind: String,
    val iconKey: String,
    val color: Long,
    val sortOrder: Int,
    val archived: Boolean = false,
    val key: String = "custom"
) {
    fun toDomain() = Category(id, profileId, parentId, name, nameAr, CategoryKind.valueOf(kind), iconKey, color, sortOrder, archived, key)
    companion object {
        fun from(c: Category) = CategoryEntity(c.id, c.profileId, c.parentId, c.name, c.nameAr, c.kind.name, c.iconKey, c.color, c.sortOrder, c.archived, c.key)
    }
}

@Entity(
    tableName = "tags",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index(value = ["profileId", "name"], unique = true)]
)
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String
) {
    fun toDomain() = Tag(id, profileId, name)
    companion object { fun from(t: Tag) = TagEntity(t.id, t.profileId, t.name) }
}

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [
        Index("profileId"), Index("accountId"), Index("categoryId"), Index("debtId"), Index("loanId"),
        Index("assetId"), Index("goalId"), Index("projectId"), Index("gameyaId"), Index("recurringRuleId"),
        Index("investmentId"), Index("dateMillis"), Index("type"),
        Index(value = ["profileId", "dateMillis"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val accountId: Long,
    val type: String,
    val amountMinor: Long,
    val currencyCode: String,
    /** BigDecimal serialised as plain string (never a float) */
    val rateToBase: String,
    val transferAccountId: Long? = null,
    val categoryId: Long? = null,
    val note: String = "",
    val dateMillis: Long,
    val debtId: Long? = null,
    val loanId: Long? = null,
    val assetId: Long? = null,
    val goalId: Long? = null,
    val projectId: Long? = null,
    val gameyaId: Long? = null,
    val recurringRuleId: Long? = null,
    val createdAt: Long,
    val investmentId: Long? = null,
    val budgetId: Long? = null,
    val goalAllocation: Boolean = false
) {
    fun toDomain(tagIds: List<Long> = emptyList()) = Transaction(
        id = id, profileId = profileId, accountId = accountId, type = TxType.valueOf(type),
        amountMinor = amountMinor, currencyCode = currencyCode,
        rateToBase = com.abulkhair.wealthlab.core.money.RateCodec.decode(rateToBase) ?: java.math.BigDecimal.ONE,
        transferAccountId = transferAccountId, categoryId = categoryId, note = note, dateMillis = dateMillis,
        debtId = debtId, loanId = loanId, assetId = assetId, goalId = goalId, projectId = projectId,
        gameyaId = gameyaId, recurringRuleId = recurringRuleId, createdAt = createdAt,
        investmentId = investmentId, budgetId = budgetId, tagIds = tagIds, goalAllocation = goalAllocation
    )
    companion object {
        fun from(t: Transaction) = TransactionEntity(
            id = t.id, profileId = t.profileId, accountId = t.accountId, type = t.type.name,
            amountMinor = t.amountMinor, currencyCode = t.currencyCode,
            rateToBase = com.abulkhair.wealthlab.core.money.RateCodec.encode(t.rateToBase),
            transferAccountId = t.transferAccountId, categoryId = t.categoryId, note = t.note,
            dateMillis = t.dateMillis, debtId = t.debtId, loanId = t.loanId, assetId = t.assetId,
            goalId = t.goalId, projectId = t.projectId, gameyaId = t.gameyaId,
            recurringRuleId = t.recurringRuleId, createdAt = t.createdAt, investmentId = t.investmentId,
            budgetId = t.budgetId, goalAllocation = t.goalAllocation
        )
    }
}

@Entity(
    tableName = "transaction_tags",
    primaryKeys = ["transactionId", "tagId"],
    foreignKeys = [
        ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TagEntity::class, parentColumns = ["id"], childColumns = ["tagId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("transactionId"), Index("tagId")]
)
data class TransactionTagEntity(val transactionId: Long, val tagId: Long)

@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(entity = TransactionEntity::class, parentColumns = ["id"], childColumns = ["transactionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("transactionId")]
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val filePath: String,
    val mimeType: String,
    val createdAt: Long
) {
    fun toDomain() = Attachment(id, transactionId, filePath, mimeType, createdAt)
    companion object { fun from(a: Attachment) = AttachmentEntity(a.id, a.transactionId, a.filePath, a.mimeType, a.createdAt) }
}

@Entity(
    tableName = "debts",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("direction"), Index("closed")]
)
data class DebtEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val counterparty: String,
    val direction: String,
    val principalMinor: Long,
    val remainingMinor: Long,
    val currencyCode: String,
    val startDateMillis: Long,
    val dueDateMillis: Long? = null,
    val note: String = "",
    val closed: Boolean = false,
    val installmentMinor: Long = 0,
    val rateToBase: String = "1"
) {
    fun toDomain() = Debt(id, profileId, counterparty, DebtDirection.valueOf(direction), principalMinor, remainingMinor,
        currencyCode, startDateMillis, dueDateMillis, note, closed, installmentMinor,
        com.abulkhair.wealthlab.core.money.RateCodec.decode(rateToBase) ?: java.math.BigDecimal.ONE)
    companion object {
        fun from(d: Debt) = DebtEntity(d.id, d.profileId, d.counterparty, d.direction.name, d.principalMinor, d.remainingMinor,
            d.currencyCode, d.startDateMillis, d.dueDateMillis, d.note, d.closed, d.installmentMinor,
            com.abulkhair.wealthlab.core.money.RateCodec.encode(d.rateToBase))
    }
}

@Entity(
    tableName = "assets",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("kind"), Index("closed")]
)
data class AssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val kind: String,
    val name: String,
    val manufacturer: String? = null,
    val gramsMilli: Long = 0,
    val karat: Int? = null,
    val gramPriceMinor: Long = 0,
    val workmanshipMinor: Long = 0,
    val quantityMilli: Long = 1000,
    val purchaseTotalMinor: Long,
    val currentValueMinor: Long,
    val currencyCode: String,
    val purchaseDateMillis: Long,
    val closed: Boolean = false,
    val closedDateMillis: Long? = null,
    val saleProceedsMinor: Long = 0,
    val note: String = ""
) {
    fun toDomain() = Asset(id, profileId, AssetKind.valueOf(kind), name, manufacturer, gramsMilli, karat, gramPriceMinor,
        workmanshipMinor, quantityMilli, purchaseTotalMinor, currentValueMinor, currencyCode, purchaseDateMillis,
        closed, closedDateMillis, saleProceedsMinor, note)
    companion object {
        fun from(a: Asset) = AssetEntity(a.id, a.profileId, a.kind.name, a.name, a.manufacturer, a.gramsMilli, a.karat,
            a.gramPriceMinor, a.workmanshipMinor, a.quantityMilli, a.purchaseTotalMinor, a.currentValueMinor,
            a.currencyCode, a.purchaseDateMillis, a.closed, a.closedDateMillis, a.saleProceedsMinor, a.note)
    }
}

@Entity(
    tableName = "investments",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val type: String,
    val costMinor: Long,
    val currentValueMinor: Long,
    val note: String,
    val realisedMinor: Long,
    val closed: Boolean
) {
    fun toDomain() = Investment(id, profileId, name, type, costMinor, currentValueMinor, note, realisedMinor, closed)
    companion object {
        fun from(i: Investment) = InvestmentEntity(i.id, i.profileId, i.name, i.type, i.costMinor, i.currentValueMinor, i.note, i.realisedMinor, i.closed)
    }
}

@Entity(
    tableName = "goals",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val targetMinor: Long,
    val savedMinor: Long,
    val deadlineMillis: Long? = null,
    val color: Long,
    val isSinkingFund: Boolean,
    val linkedCategoryId: Long? = null,
    val monthlySuggestionMinor: Long = 0,
    val archived: Boolean = false,
    // M9: goals gained a period, an explicit span, classification and a deposit plan
    val periodKind: String = "CUSTOM",
    val startDateMillis: Long? = null,
    val endDateMillis: Long? = null,
    val categoryId: Long? = null,
    val notes: String = "",
    val depositCount: Int? = null,
    val depositValueMinor: Long? = null,
    /** names the goal carries (M20 tags on a goal) */
    val tagIdsCsv: String = ""
) {
    fun toDomain() = Goal(
        id, profileId, name, targetMinor, savedMinor, deadlineMillis, color, isSinkingFund,
        linkedCategoryId, monthlySuggestionMinor, archived,
        GoalPeriod.valueOf(periodKind), startDateMillis, endDateMillis, categoryId, notes,
        depositCount, depositValueMinor,
        if (tagIdsCsv.isBlank()) emptyList() else tagIdsCsv.split(',').mapNotNull { it.toLongOrNull() }
    )

    companion object {
        fun from(g: Goal) = GoalEntity(
            g.id, g.profileId, g.name, g.targetMinor, g.savedMinor, g.deadlineMillis, g.color,
            g.isSinkingFund, g.linkedCategoryId, g.monthlySuggestionMinor, g.archived,
            g.periodKind.name, g.startDateMillis, g.endDateMillis, g.categoryId, g.notes,
            g.depositCount, g.depositValueMinor, g.tagIds.joinToString(",")
        )
    }
}

@Entity(
    tableName = "budgets",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("categoryId")]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val categoryId: Long,
    val periodKind: String,
    val amountMinor: Long,
    val startDateMillis: Long,
    val endDateMillis: Long? = null,
    val currencyCode: String,
    val alertAtPercent: Int,
    val archived: Boolean = false,
    // M6: a budget is nameable and can track any money type, not only expenses
    val name: String = "",
    val budgetType: String = "EXPENSE"
) {
    fun toDomain() = Budget(
        id, profileId, categoryId, BudgetPeriod.valueOf(periodKind), amountMinor, startDateMillis,
        endDateMillis, currencyCode, alertAtPercent, archived, name, BudgetType.valueOf(budgetType)
    )

    companion object {
        fun from(b: Budget) = BudgetEntity(
            b.id, b.profileId, b.categoryId, b.periodKind.name, b.amountMinor, b.startDateMillis,
            b.endDateMillis, b.currencyCode, b.alertAtPercent, b.archived, b.name, b.type.name
        )
    }
}

@Entity(
    tableName = "projects",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val note: String,
    val archived: Boolean
) {
    fun toDomain() = Project(id, profileId, name, note, archived)
    companion object { fun from(p: Project) = ProjectEntity(p.id, p.profileId, p.name, p.note, p.archived) }
}

@Entity(
    tableName = "gameyas",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class GameyaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val contributionMinor: Long,
    val memberCount: Int,
    val myPosition: Int,
    val startMonthMillis: Long,
    val active: Boolean,
    val note: String,
    val currencyCode: String,
    /** member names joined with '\n' — a small, ordered, local list */
    val memberNames: String = ""
) {
    fun memberList(): List<String> = if (memberNames.isBlank()) emptyList() else memberNames.split('\n')
    fun toDomain() = Gameya(id, profileId, name, contributionMinor, memberCount, myPosition, startMonthMillis, active, note, currencyCode, memberList())
    companion object {
        fun from(g: Gameya) = GameyaEntity(g.id, g.profileId, g.name, g.contributionMinor, g.memberCount, g.myPosition,
            g.startMonthMillis, g.active, g.note, g.currencyCode, g.memberNames.joinToString("\n"))
    }
}

@Entity(
    tableName = "gameya_rounds",
    foreignKeys = [ForeignKey(entity = GameyaEntity::class, parentColumns = ["id"], childColumns = ["gameyaId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("gameyaId"), Index("profileId")]
)
data class GameyaRoundEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val gameyaId: Long,
    val profileId: Long,
    val roundIndex: Int,
    val receiverName: String,
    val monthMillis: Long,
    val contributionPaid: Boolean,
    val payoutReceived: Boolean,
    val contributionTransactionId: Long? = null,
    val payoutTransactionId: Long? = null
) {
    fun toDomain() = GameyaRound(id, gameyaId, profileId, roundIndex, receiverName, monthMillis, contributionPaid, payoutReceived, contributionTransactionId, payoutTransactionId)
    companion object {
        fun from(r: GameyaRound) = GameyaRoundEntity(r.id, r.gameyaId, r.profileId, r.index, r.receiverName, r.monthMillis, r.contributionPaid, r.payoutReceived, r.contributionTransactionId, r.payoutTransactionId)
    }
}

@Entity(
    tableName = "recurring_rules",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("active")]
)
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val templateJson: String,
    val frequency: String,
    val interval: Int,
    val nextRunMillis: Long,
    val endDateMillis: Long? = null,
    val active: Boolean,
    val lastRunMillis: Long? = null,
    val runCount: Int,
    val title: String
) {
    fun toDomain() = RecurringRule(id, profileId, templateJson, Frequency.valueOf(frequency), interval, nextRunMillis, endDateMillis, active, lastRunMillis, runCount, title)
    companion object {
        fun from(r: RecurringRule) = RecurringRuleEntity(r.id, r.profileId, r.templateJson, r.frequency.name, r.interval, r.nextRunMillis, r.endDateMillis, r.active, r.lastRunMillis, r.runCount, r.title)
    }
}

@Entity(
    tableName = "reminders",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("triggerMillis"), Index("done")]
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val title: String,
    val body: String,
    val triggerMillis: Long,
    val linkedType: String? = null,
    val linkedId: Long? = null,
    val done: Boolean,
    val fired: Boolean
) {
    fun toDomain() = Reminder(id, profileId, title, body, triggerMillis, linkedType?.let { LinkedType.valueOf(it) }, linkedId, done, fired)
    companion object {
        fun from(r: Reminder) = ReminderEntity(r.id, r.profileId, r.title, r.body, r.triggerMillis, r.linkedType?.name, r.linkedId, r.done, r.fired)
    }
}

@Entity(
    tableName = "exchange_rates",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class ExchangeRateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val fromCode: String,
    val toCode: String,
    val rateDecimal: String,
    val updatedAt: Long
) {
    fun toDomain() = ExchangeRate(id, profileId, fromCode, toCode, com.abulkhair.wealthlab.core.money.RateCodec.decode(rateDecimal) ?: java.math.BigDecimal.ONE, updatedAt)
    companion object {
        fun from(r: ExchangeRate) = ExchangeRateEntity(r.id, r.profileId, r.fromCode, r.toCode, com.abulkhair.wealthlab.core.money.RateCodec.encode(r.rate), r.updatedAt)
    }
}

@Entity(
    tableName = "saved_filters",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class SavedFilterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val entityType: String,
    val name: String,
    val json: String,
    val createdAt: Long
) {
    fun toDomain() = SavedFilter(id, profileId, entityType, name, json, createdAt)
    companion object { fun from(f: SavedFilter) = SavedFilterEntity(f.id, f.profileId, f.entityType, f.name, f.json, f.createdAt) }
}

@Entity(
    tableName = "aliases",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")]
)
data class AliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val phrase: String,
    val categoryId: Long,
    val subCategoryId: Long? = null,
    val hits: Int = 0
) {
    fun toDomain() = AliasRule(id, profileId, phrase, categoryId, subCategoryId, hits)
    companion object { fun from(a: AliasRule) = AliasEntity(a.id, a.profileId, a.phrase, a.categoryId, a.subCategoryId, a.hits) }
}

@Entity(tableName = "user_settings", primaryKeys = ["key"])
data class UserSettingEntity(val key: String, val value: String)

// ---------------------------------------------------------------------------------------------
// v1.13 entities (SCHEMA_VERSION = 2). All four are profile-scoped and cascade with the profile, so
// deleting a local user space never leaves orphans (D9) and the Tracker/calculations/exports/notes
// travel with the profile they belong to.
// ---------------------------------------------------------------------------------------------

/** M29 — a named calculation the user kept. The expression is the source of truth, not the result. */
@Entity(
    tableName = "saved_calculations",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("linkedType", "linkedId")]
)
data class SavedCalculationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String? = null,
    val expression: String,
    val resultMinor: Long,
    val currencyCode: String? = null,
    val linkedType: String? = null,
    val linkedId: Long? = null,
    val createdAt: Long = 0
) {
    fun toDomain() = SavedCalculation(
        id, profileId, name, expression, resultMinor, currencyCode,
        // the column is a plain string so the DB stays readable; an unknown value degrades to null
        linkedType?.let { runCatching { LinkedType.valueOf(it) }.getOrNull() },
        linkedId, createdAt
    )
    companion object {
        fun from(c: SavedCalculation) = SavedCalculationEntity(
            c.id, c.profileId, c.name, c.expression, c.resultMinor, c.currencyCode,
            c.linkedType?.name, c.linkedId, c.createdAt
        )
    }
}

/** M30 — one row per scheduled export. Multiple schedules coexist (backup daily + PDF monthly + …). */
@Entity(
    tableName = "export_schedules",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("nextRunMillis")]
)
data class ExportScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val kind: String,
    val frequency: String,
    val periodKind: String,
    val folderUri: String,
    val keepCount: Int,
    val encrypt: Boolean,
    val active: Boolean,
    val nextRunMillis: Long,
    val exactAlarms: Boolean = false,
    val lastRunMillis: Long? = null,
    val plaintextWarningAcknowledged: Boolean = false,
    val name: String = ""
) {
    fun toDomain() = ExportSchedule(
        id, profileId, ExportKind.valueOf(kind), ExportFrequency.valueOf(frequency),
        ExportPeriod.valueOf(periodKind), folderUri, keepCount, encrypt, active, nextRunMillis,
        lastRunMillis, exactAlarms, plaintextWarningAcknowledged, name
    )

    companion object {
        fun from(s: ExportSchedule) = ExportScheduleEntity(
            s.id, s.profileId, s.kind.name, s.frequency.name, s.period.name, s.folderUri,
            s.keepCount, s.encrypt, s.active, s.nextRunMillis, s.exactAlarms, s.lastRunMillis,
            s.plaintextWarningAcknowledged, s.name
        )
    }
}

/** A free-form note, optionally attached to any record (R13 link matrix gains Note edges). */
@Entity(
    tableName = "notes",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("linkedType", "linkedId")]
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val title: String,
    val body: String = "",
    val linkedType: String? = null,
    val linkedId: Long? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
) {
    fun toDomain() = Note(
        id, profileId, title, body,
        linkedType?.let { runCatching { LinkedType.valueOf(it) }.getOrNull() },
        linkedId, createdAt, updatedAt
    )
    companion object {
        fun from(n: Note) = NoteEntity(
            n.id, n.profileId, n.title, n.body, n.linkedType?.name, n.linkedId, n.createdAt, n.updatedAt
        )
    }
}

/**
 * M26 — the append-only audit row. There is deliberately no @Update and no @Delete query for it in
 * [AuditEventDao]: the trail can only grow. [fieldChangesJson] is the serialized before/after list so
 * History tabs render even after the record itself changed again.
 */
@Entity(
    tableName = "audit_events",
    foreignKeys = [ForeignKey(entity = ProfileEntity::class, parentColumns = ["id"], childColumns = ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId"), Index("profileId", "module", "recordId"), Index("createdAt")]
)
data class AuditEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val userId: Long = 0,
    val module: String,
    val recordId: Long,
    val action: String,
    val actorKind: String,
    val fieldChangesJson: String = "",
    val note: String = "",
    val createdAt: Long = 0
) {
    fun toDomain(): com.abulkhair.wealthlab.domain.tracker.AuditEvent {
        val event = com.abulkhair.wealthlab.domain.tracker.AuditEvent(
            id = id, profileId = profileId, userId = userId, module = module, recordId = recordId,
            action = action,
            actorKind = runCatching { com.abulkhair.wealthlab.domain.tracker.ActorKind.valueOf(actorKind) }
                .getOrDefault(com.abulkhair.wealthlab.domain.tracker.ActorKind.USER),
            note = note, createdAt = createdAt
        )
        return com.abulkhair.wealthlab.domain.tracker.AuditEventCodec.withChanges(event, fieldChangesJson)
    }

    companion object {
        fun from(e: com.abulkhair.wealthlab.domain.tracker.AuditEvent) = AuditEventEntity(
            e.id, e.profileId, e.userId, e.module, e.recordId, e.action, e.actorKind.name,
            com.abulkhair.wealthlab.domain.tracker.AuditEventCodec.encodeChanges(e.changes), e.note, e.createdAt
        )
    }
}

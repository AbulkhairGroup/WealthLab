package com.abulkhair.wealthlab.data.db

import androidx.room.withTransaction
import com.abulkhair.wealthlab.domain.engine.AccountingStore
import com.abulkhair.wealthlab.domain.model.*
import kotlinx.coroutines.runBlocking

/**
 * [AccountingStore] on top of Room.
 *
 * The domain engine is deliberately SYNCHRONOUS (easy to read, easy to unit-test on a plain JVM).
 * Repositories call it from `Dispatchers.IO`; each engine operation maps to exactly one Room
 * transaction via [withTransaction], which is what makes R9 (atomic multi-row writes) real:
 * a failure anywhere inside rolls back the transaction, the debt, the asset and the goal together.
 */
class RoomAccountingStore(private val db: WealthLabDb) : AccountingStore {

    private fun <T> io(block: suspend () -> T): T = runBlocking { block() }

    // ---------------------------------------------------------------- reads
    override fun profile(profileId: Id): Profile? = io { db.profiles().byId(profileId)?.toDomain() }
    override fun accounts(profileId: Id): List<Account> = io { db.accounts().ofProfile(profileId).map { it.toDomain() } }
    override fun account(id: Id): Account? = io { db.accounts().byId(id)?.toDomain() }
    override fun categories(profileId: Id): List<Category> = io { db.categories().ofProfile(profileId).map { it.toDomain() } }
    override fun category(id: Id): Category? = io { db.categories().byId(id)?.toDomain() }
    override fun tags(profileId: Id): List<Tag> = io { db.tags().ofProfile(profileId).map { it.toDomain() } }

    override fun transactions(profileId: Id): List<Transaction> = io {
        val links = db.transactionTags().all().groupBy({ it.transactionId }, { it.tagId })
        db.transactions().ofProfile(profileId).map { it.toDomain(links[it.id] ?: emptyList()) }
    }

    override fun transactionsFor(accountId: Id): List<Transaction> = io {
        val acc = db.accounts().byId(accountId) ?: return@io emptyList()
        val links = db.transactionTags().all().groupBy({ it.transactionId }, { it.tagId })
        db.transactions().forAccount(acc.profileId, accountId).map { it.toDomain(links[it.id] ?: emptyList()) }
    }

    override fun transaction(id: Id): Transaction? = io {
        db.transactions().byId(id)?.let { t ->
            t.toDomain(db.transactionTags().forTransaction(id).map { it.tagId })
        }
    }

    override fun debts(profileId: Id): List<Debt> = io { db.debts().ofProfile(profileId).map { it.toDomain() } }
    override fun debt(id: Id): Debt? = io { db.debts().byId(id)?.toDomain() }
    override fun assets(profileId: Id): List<Asset> = io { db.assets().ofProfile(profileId).map { it.toDomain() } }
    override fun asset(id: Id): Asset? = io { db.assets().byId(id)?.toDomain() }
    override fun investments(profileId: Id): List<Investment> = io { db.investments().ofProfile(profileId).map { it.toDomain() } }
    override fun investment(id: Id): Investment? = io { db.investments().byId(id)?.toDomain() }
    override fun goals(profileId: Id): List<Goal> = io { db.goals().ofProfile(profileId).map { it.toDomain() } }
    override fun goal(id: Id): Goal? = io { db.goals().byId(id)?.toDomain() }
    override fun budgets(profileId: Id): List<Budget> = io { db.budgets().ofProfile(profileId).map { it.toDomain() } }
    override fun budget(id: Id): Budget? = io { db.budgets().byId(id)?.toDomain() }
    override fun projects(profileId: Id): List<Project> = io { db.projects().ofProfile(profileId).map { it.toDomain() } }
    override fun project(id: Id): Project? = io { db.projects().byId(id)?.toDomain() }
    override fun gameyas(profileId: Id): List<Gameya> = io { db.gameyas().ofProfile(profileId).map { it.toDomain() } }
    override fun gameya(id: Id): Gameya? = io { db.gameyas().byId(id)?.toDomain() }
    override fun rounds(gameyaId: Id): List<GameyaRound> = io { db.gameyaRounds().forGameya(gameyaId).map { it.toDomain() } }
    override fun round(id: Id): GameyaRound? = io { db.gameyaRounds().byId(id)?.toDomain() }
    override fun recurringRules(profileId: Id): List<RecurringRule> = io { db.recurringRules().ofProfile(profileId).map { it.toDomain() } }
    override fun reminders(profileId: Id): List<Reminder> = io { db.reminders().ofProfile(profileId).map { it.toDomain() } }
    override fun exchangeRates(profileId: Id): List<ExchangeRate> = io { db.exchangeRates().ofProfile(profileId).map { it.toDomain() } }
    override fun aliases(profileId: Id): List<AliasRule> = io { db.aliases().ofProfile(profileId).map { it.toDomain() } }

    // ---------------------------------------------------------------- writes
    override fun insertUser(u: User): Id = io { db.users().insert(UserEntity.from(u)) }
    override fun insertProfile(p: Profile): Id = io { db.profiles().insert(ProfileEntity.from(p)) }
    override fun insertAccount(a: Account): Id = io { db.accounts().insert(AccountEntity.from(a)) }
    override fun updateAccount(a: Account) = io { db.accounts().update(AccountEntity.from(a)) }
    override fun insertCategory(c: Category): Id = io { db.categories().insert(CategoryEntity.from(c)) }
    override fun updateCategory(c: Category) = io { db.categories().update(CategoryEntity.from(c)) }
    override fun insertTag(t: Tag): Id = io {
        val existing = db.tags().byName(t.profileId, t.name)
        existing?.id ?: db.tags().insert(TagEntity.from(t))
    }
    override fun updateTag(t: Tag) = io { db.tags().update(TagEntity.from(t)) }
    override fun deleteTag(id: Id) = io { db.tags().delete(id) }

    override fun insertTransaction(t: Transaction): Id = io {
        val id = db.transactions().insert(TransactionEntity.from(t))
        if (t.tagIds.isNotEmpty()) db.transactionTags().insertAll(t.tagIds.map { TransactionTagEntity(id, it) })
        id
    }

    override fun updateTransaction(t: Transaction) = io {
        db.transactions().update(TransactionEntity.from(t))
        db.transactionTags().clear(t.id)
        if (t.tagIds.isNotEmpty()) db.transactionTags().insertAll(t.tagIds.map { TransactionTagEntity(t.id, it) })
    }

    override fun deleteTransaction(id: Id) = io { db.transactions().delete(id) }

    override fun insertDebt(d: Debt): Id = io { db.debts().insert(DebtEntity.from(d)) }
    override fun updateDebt(d: Debt) = io { db.debts().update(DebtEntity.from(d)) }
    override fun insertAsset(a: Asset): Id = io { db.assets().insert(AssetEntity.from(a)) }
    override fun updateAsset(a: Asset) = io { db.assets().update(AssetEntity.from(a)) }
    override fun insertInvestment(i: Investment): Id = io { db.investments().insert(InvestmentEntity.from(i)) }
    override fun updateInvestment(i: Investment) = io { db.investments().update(InvestmentEntity.from(i)) }
    override fun insertGoal(g: Goal): Id = io { db.goals().insert(GoalEntity.from(g)) }
    override fun updateGoal(g: Goal) = io { db.goals().update(GoalEntity.from(g)) }
    override fun insertBudget(b: Budget): Id = io { db.budgets().insert(BudgetEntity.from(b)) }
    override fun updateBudget(b: Budget) = io { db.budgets().update(BudgetEntity.from(b)) }
    override fun insertProject(p: Project): Id = io { db.projects().insert(ProjectEntity.from(p)) }
    override fun updateProject(p: Project) = io { db.projects().update(ProjectEntity.from(p)) }
    override fun insertGameya(g: Gameya): Id = io { db.gameyas().insert(GameyaEntity.from(g)) }
    override fun updateGameya(g: Gameya) = io { db.gameyas().update(GameyaEntity.from(g)) }
    override fun insertRound(r: GameyaRound): Id = io { db.gameyaRounds().insert(GameyaRoundEntity.from(r)) }
    override fun updateRound(r: GameyaRound) = io { db.gameyaRounds().update(GameyaRoundEntity.from(r)) }
    override fun insertRecurringRule(r: RecurringRule): Id = io { db.recurringRules().insert(RecurringRuleEntity.from(r)) }
    override fun updateRecurringRule(r: RecurringRule) = io { db.recurringRules().update(RecurringRuleEntity.from(r)) }
    override fun insertReminder(r: Reminder): Id = io { db.reminders().insert(ReminderEntity.from(r)) }
    override fun updateReminder(r: Reminder) = io { db.reminders().update(ReminderEntity.from(r)) }
    override fun insertExchangeRate(r: ExchangeRate): Id = io { db.exchangeRates().insert(ExchangeRateEntity.from(r)) }
    override fun deleteExchangeRate(id: Id) = io { db.exchangeRates().delete(id) }
    override fun updateExchangeRate(r: ExchangeRate) = io { db.exchangeRates().update(ExchangeRateEntity.from(r)) }
    override fun insertAlias(a: AliasRule): Id = io { db.aliases().insert(AliasEntity.from(a)) }
    override fun deleteAlias(id: Id) = io { db.aliases().delete(id) }
    override fun updateAlias(a: AliasRule) = io { db.aliases().update(AliasEntity.from(a)) }

    // ---------- notes, saved calculations, export schedules (M9 / M29 / M30) ----------
    override fun notes(profileId: Id): List<Note> = io { db.notes().ofProfile(profileId).map { it.toDomain() } }
    override fun notesFor(profileId: Id, linkedType: LinkedType, linkedId: Id): List<Note> =
        io { db.notes().forRecord(profileId, linkedType.name, linkedId).map { it.toDomain() } }
    override fun insertNote(n: Note): Id = io { db.notes().insert(NoteEntity.from(n)) }
    override fun updateNote(n: Note) = io { db.notes().update(NoteEntity.from(n)) }
    override fun deleteNote(id: Id) = io { db.notes().delete(id) }

    override fun savedCalculations(profileId: Id): List<SavedCalculation> =
        io { db.savedCalculations().ofProfile(profileId).map { it.toDomain() } }
    override fun insertSavedCalculation(c: SavedCalculation): Id = io { db.savedCalculations().insert(SavedCalculationEntity.from(c)) }
    override fun deleteSavedCalculation(id: Id) = io { db.savedCalculations().delete(id) }

    override fun exportSchedules(profileId: Id): List<com.abulkhair.wealthlab.domain.export.ExportSchedule> =
        io { db.exportSchedules().ofProfile(profileId).map { it.toDomain() } }
    override fun insertExportSchedule(s: com.abulkhair.wealthlab.domain.export.ExportSchedule): Id =
        io { db.exportSchedules().insert(ExportScheduleEntity.from(s)) }
    override fun updateExportSchedule(s: com.abulkhair.wealthlab.domain.export.ExportSchedule) =
        io { db.exportSchedules().update(ExportScheduleEntity.from(s)) }
    override fun deleteExportSchedule(id: Id) = io { db.exportSchedules().delete(id) }

    override fun <T> atomic(block: () -> T): T = io {
        db.withTransaction { block() }
    }

    // ---------------------------------------------------------------- extras used by repositories
    fun insertAttachment(a: Attachment): Id = io { db.attachments().insert(AttachmentEntity.from(a)) }
    fun attachmentsFor(transactionId: Id): List<Attachment> = io { db.attachments().forTransaction(transactionId).map { it.toDomain() } }
    fun allAttachments(): List<Attachment> = io { db.attachments().all().map { it.toDomain() } }
    fun savedFilters(profileId: Id): List<SavedFilter> = io { db.savedFilters().all(profileId).map { it.toDomain() } }
    fun insertSavedFilter(f: SavedFilter): Id = io { db.savedFilters().insert(SavedFilterEntity.from(f)) }
    fun deleteSavedFilter(id: Id) = io { db.savedFilters().delete(id) }
    fun settings(): Map<String, String> = io { db.settings().all().associate { it.key to it.value } }
    fun putSetting(key: String, value: String) = io { db.settings().put(UserSettingEntity(key, value)) }
    fun putSettings(rows: Map<String, String>) = io { db.settings().putAll(rows.map { UserSettingEntity(it.key, it.value) }) }
    fun clearSettings() = io { db.settings().clear() }
    fun users(): List<User> = io { db.users().all().map { it.toDomain() } }
    fun updateUser(u: User) = io { db.users().update(UserEntity.from(u)) }
    fun profilesOf(userId: Id): List<Profile> = io { db.profiles().ofUser(userId).map { it.toDomain() } }
    fun updateProfile(p: Profile) = io { db.profiles().update(ProfileEntity.from(p)) }
    fun deleteProfileCascade(profileId: Id) = io {
        db.withTransaction {
            db.transactions().deleteAll(profileId); db.accounts().deleteAll(profileId); db.categories().deleteAll(profileId)
            db.tags().deleteAll(profileId); db.debts().deleteAll(profileId); db.assets().deleteAll(profileId)
            db.investments().deleteAll(profileId); db.goals().deleteAll(profileId); db.budgets().deleteAll(profileId)
            db.projects().deleteAll(profileId); db.gameyaRounds().deleteAll(profileId); db.gameyas().deleteAll(profileId)
            db.recurringRules().deleteAll(profileId); db.reminders().deleteAll(profileId); db.exchangeRates().deleteAll(profileId)
            db.aliases().deleteAll(profileId)
            db.notes().deleteAll(profileId); db.savedCalculations().deleteAll(profileId)
            db.exportSchedules().deleteAll(profileId); db.auditEvents().deleteAll(profileId)
            db.profiles().delete(ProfileEntity(id = profileId, userId = 0, name = "", color = 0, createdAt = 0))
        }
    }
    fun deleteUserCascade(userId: Id) = io {
        db.withTransaction {
            db.profiles().ofUser(userId).forEach { p -> deleteProfileCascade(p.id) }
            db.users().byId(userId)?.let { db.users().delete(it) }
        }
    }
    /** Wipe everything (used by restore — the user confirmed a full replacement). */
    fun wipeAll() = io {
        db.withTransaction {
            db.users().all().forEach { u -> deleteUserCascade(u.id) }
            db.settings().clear()
        }
    }
}

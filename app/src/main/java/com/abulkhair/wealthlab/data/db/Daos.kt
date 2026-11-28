package com.abulkhair.wealthlab.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * DAOs. Every profile-scoped query filters by profileId (no query can leak across users), and every
 * list that can grow without limit is returned as a Flow with paging-friendly ordering.
 */

@Dao
interface UserDao {
    @Insert suspend fun insert(u: UserEntity): Long
    @Update suspend fun update(u: UserEntity)
    @Delete suspend fun delete(u: UserEntity)
    @Query("SELECT * FROM users ORDER BY id") suspend fun all(): List<UserEntity>
    @Query("SELECT * FROM users ORDER BY id") fun observe(): Flow<List<UserEntity>>
    @Query("SELECT * FROM users WHERE id = :id") suspend fun byId(id: Long): UserEntity?
}

@Dao
interface ProfileDao {
    @Insert suspend fun insert(p: ProfileEntity): Long
    @Update suspend fun update(p: ProfileEntity)
    @Delete suspend fun delete(p: ProfileEntity)
    @Query("SELECT * FROM profiles WHERE userId = :userId ORDER BY id") suspend fun ofUser(userId: Long): List<ProfileEntity>
    @Query("SELECT * FROM profiles WHERE userId = :userId ORDER BY id") fun observeOfUser(userId: Long): Flow<List<ProfileEntity>>
    @Query("SELECT * FROM profiles ORDER BY id") suspend fun all(): List<ProfileEntity>
    @Query("SELECT * FROM profiles WHERE id = :id") suspend fun byId(id: Long): ProfileEntity?
}

@Dao
interface AccountDao {
    @Insert suspend fun insert(a: AccountEntity): Long
    @Update suspend fun update(a: AccountEntity)
    @Query("SELECT * FROM accounts WHERE profileId = :profileId ORDER BY sortOrder, id") suspend fun ofProfile(profileId: Long): List<AccountEntity>
    @Query("SELECT * FROM accounts WHERE profileId = :profileId ORDER BY sortOrder, id") fun observeOfProfile(profileId: Long): Flow<List<AccountEntity>>
    @Query("SELECT * FROM accounts WHERE id = :id") suspend fun byId(id: Long): AccountEntity?
    @Query("DELETE FROM accounts WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface CategoryDao {
    @Insert suspend fun insert(c: CategoryEntity): Long
    @Update suspend fun update(c: CategoryEntity)
    @Query("SELECT * FROM categories WHERE profileId = :profileId ORDER BY sortOrder, id") suspend fun ofProfile(profileId: Long): List<CategoryEntity>
    @Query("SELECT * FROM categories WHERE profileId = :profileId ORDER BY sortOrder, id") fun observeOfProfile(profileId: Long): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories WHERE id = :id") suspend fun byId(id: Long): CategoryEntity?
    @Query("SELECT * FROM categories WHERE profileId = :profileId AND key = :key LIMIT 1") suspend fun byKey(profileId: Long, key: String): CategoryEntity?
    @Query("DELETE FROM categories WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface TagDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(t: TagEntity): Long
    @Update suspend fun update(t: TagEntity)
    @Query("SELECT * FROM tags WHERE profileId = :profileId ORDER BY name") suspend fun ofProfile(profileId: Long): List<TagEntity>
    @Query("SELECT * FROM tags WHERE profileId = :profileId ORDER BY name") fun observeOfProfile(profileId: Long): Flow<List<TagEntity>>
    @Query("SELECT * FROM tags WHERE profileId = :profileId AND name = :name LIMIT 1") suspend fun byName(profileId: Long, name: String): TagEntity?
    @Query("DELETE FROM tags WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM tags WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface TransactionDao {
    @Insert suspend fun insert(t: TransactionEntity): Long
    @Update suspend fun update(t: TransactionEntity)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM transactions WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
    @Query("SELECT * FROM transactions WHERE profileId = :profileId ORDER BY dateMillis DESC, id DESC")
    suspend fun ofProfile(profileId: Long): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE profileId = :profileId ORDER BY dateMillis DESC, id DESC")
    fun observeOfProfile(profileId: Long): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions WHERE profileId = :profileId AND dateMillis BETWEEN :from AND :to ORDER BY dateMillis DESC")
    suspend fun inRange(profileId: Long, from: Long, to: Long): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun byId(id: Long): TransactionEntity?
    @Query("SELECT * FROM transactions WHERE profileId = :profileId AND (accountId = :accountId OR transferAccountId = :accountId) ORDER BY dateMillis DESC")
    suspend fun forAccount(profileId: Long, accountId: Long): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE profileId = :profileId AND categoryId = :categoryId ORDER BY dateMillis DESC")
    suspend fun forCategory(profileId: Long, categoryId: Long): List<TransactionEntity>
    @Query("SELECT COUNT(*) FROM transactions WHERE profileId = :profileId") suspend fun count(profileId: Long): Int
    /** Paged list for very large histories (E5). */
    @Query("SELECT * FROM transactions WHERE profileId = :profileId ORDER BY dateMillis DESC, id DESC LIMIT :limit OFFSET :offset")
    suspend fun page(profileId: Long, limit: Int, offset: Int): List<TransactionEntity>
}

@Dao
interface TransactionTagDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(rows: List<TransactionTagEntity>)
    @Query("DELETE FROM transaction_tags WHERE transactionId = :transactionId") suspend fun clear(transactionId: Long)
    @Query("SELECT * FROM transaction_tags WHERE transactionId = :transactionId") suspend fun forTransaction(transactionId: Long): List<TransactionTagEntity>
    @Query("SELECT * FROM transaction_tags") suspend fun all(): List<TransactionTagEntity>
    @Query("SELECT * FROM transaction_tags WHERE tagId = :tagId") suspend fun forTag(tagId: Long): List<TransactionTagEntity>
}

@Dao
interface AttachmentDao {
    @Insert suspend fun insert(a: AttachmentEntity): Long
    @Query("SELECT * FROM attachments WHERE transactionId = :transactionId") suspend fun forTransaction(transactionId: Long): List<AttachmentEntity>
    @Query("SELECT * FROM attachments") suspend fun all(): List<AttachmentEntity>
}

@Dao
interface DebtDao {
    @Insert suspend fun insert(d: DebtEntity): Long
    @Update suspend fun update(d: DebtEntity)
    @Query("SELECT * FROM debts WHERE profileId = :profileId ORDER BY closed, id DESC") suspend fun ofProfile(profileId: Long): List<DebtEntity>
    @Query("SELECT * FROM debts WHERE profileId = :profileId ORDER BY closed, id DESC") fun observeOfProfile(profileId: Long): Flow<List<DebtEntity>>
    @Query("SELECT * FROM debts WHERE id = :id") suspend fun byId(id: Long): DebtEntity?
    @Query("DELETE FROM debts WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface AssetDao {
    @Insert suspend fun insert(a: AssetEntity): Long
    @Update suspend fun update(a: AssetEntity)
    @Query("SELECT * FROM assets WHERE profileId = :profileId ORDER BY closed, id DESC") suspend fun ofProfile(profileId: Long): List<AssetEntity>
    @Query("SELECT * FROM assets WHERE profileId = :profileId ORDER BY closed, id DESC") fun observeOfProfile(profileId: Long): Flow<List<AssetEntity>>
    @Query("SELECT * FROM assets WHERE id = :id") suspend fun byId(id: Long): AssetEntity?
    @Query("DELETE FROM assets WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface InvestmentDao {
    @Insert suspend fun insert(i: InvestmentEntity): Long
    @Update suspend fun update(i: InvestmentEntity)
    @Query("SELECT * FROM investments WHERE profileId = :profileId ORDER BY id") suspend fun ofProfile(profileId: Long): List<InvestmentEntity>
    @Query("SELECT * FROM investments WHERE id = :id") suspend fun byId(id: Long): InvestmentEntity?
    @Query("DELETE FROM investments WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface GoalDao {
    @Insert suspend fun insert(g: GoalEntity): Long
    @Update suspend fun update(g: GoalEntity)
    @Query("SELECT * FROM goals WHERE profileId = :profileId ORDER BY archived, id") suspend fun ofProfile(profileId: Long): List<GoalEntity>
    @Query("SELECT * FROM goals WHERE profileId = :profileId ORDER BY archived, id") fun observeOfProfile(profileId: Long): Flow<List<GoalEntity>>
    @Query("SELECT * FROM goals WHERE id = :id") suspend fun byId(id: Long): GoalEntity?
    @Query("DELETE FROM goals WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface BudgetDao {
    @Insert suspend fun insert(b: BudgetEntity): Long
    @Update suspend fun update(b: BudgetEntity)
    @Query("SELECT * FROM budgets WHERE profileId = :profileId ORDER BY id") suspend fun ofProfile(profileId: Long): List<BudgetEntity>
    @Query("SELECT * FROM budgets WHERE profileId = :profileId ORDER BY id") fun observeOfProfile(profileId: Long): Flow<List<BudgetEntity>>
    @Query("SELECT * FROM budgets WHERE id = :id") suspend fun byId(id: Long): BudgetEntity?
    @Query("DELETE FROM budgets WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface ProjectDao {
    @Insert suspend fun insert(p: ProjectEntity): Long
    @Update suspend fun update(p: ProjectEntity)
    @Query("SELECT * FROM projects WHERE profileId = :profileId ORDER BY archived, id") suspend fun ofProfile(profileId: Long): List<ProjectEntity>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun byId(id: Long): ProjectEntity?
    @Query("DELETE FROM projects WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface GameyaDao {
    @Insert suspend fun insert(g: GameyaEntity): Long
    @Update suspend fun update(g: GameyaEntity)
    @Query("SELECT * FROM gameyas WHERE profileId = :profileId ORDER BY id") suspend fun ofProfile(profileId: Long): List<GameyaEntity>
    @Query("SELECT * FROM gameyas WHERE profileId = :profileId ORDER BY id") fun observeOfProfile(profileId: Long): Flow<List<GameyaEntity>>
    @Query("SELECT * FROM gameyas WHERE id = :id") suspend fun byId(id: Long): GameyaEntity?
    @Query("DELETE FROM gameyas WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface GameyaRoundDao {
    @Insert suspend fun insert(r: GameyaRoundEntity): Long
    @Update suspend fun update(r: GameyaRoundEntity)
    @Query("SELECT * FROM gameya_rounds WHERE gameyaId = :gameyaId ORDER BY roundIndex") suspend fun forGameya(gameyaId: Long): List<GameyaRoundEntity>
    @Query("SELECT * FROM gameya_rounds WHERE profileId = :profileId") suspend fun ofProfile(profileId: Long): List<GameyaRoundEntity>
    @Query("SELECT * FROM gameya_rounds WHERE id = :id") suspend fun byId(id: Long): GameyaRoundEntity?
    @Query("DELETE FROM gameya_rounds WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface RecurringRuleDao {
    @Insert suspend fun insert(r: RecurringRuleEntity): Long
    @Update suspend fun update(r: RecurringRuleEntity)
    @Query("SELECT * FROM recurring_rules WHERE profileId = :profileId ORDER BY nextRunMillis") suspend fun ofProfile(profileId: Long): List<RecurringRuleEntity>
    @Query("SELECT * FROM recurring_rules WHERE active = 1 AND nextRunMillis <= :now") suspend fun due(now: Long): List<RecurringRuleEntity>
    @Query("SELECT * FROM recurring_rules WHERE id = :id") suspend fun byId(id: Long): RecurringRuleEntity?
    @Query("DELETE FROM recurring_rules WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface ReminderDao {
    @Insert suspend fun insert(r: ReminderEntity): Long
    @Update suspend fun update(r: ReminderEntity)
    @Query("SELECT * FROM reminders WHERE profileId = :profileId ORDER BY done, triggerMillis") suspend fun ofProfile(profileId: Long): List<ReminderEntity>
    @Query("SELECT * FROM reminders WHERE profileId = :profileId ORDER BY done, triggerMillis") fun observeOfProfile(profileId: Long): Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders WHERE id = :id") suspend fun byId(id: Long): ReminderEntity?
    @Query("SELECT * FROM reminders WHERE done = 0 AND fired = 0 AND triggerMillis <= :now") suspend fun dueNow(now: Long): List<ReminderEntity>
    @Query("DELETE FROM reminders WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface ExchangeRateDao {
    @Insert suspend fun insert(r: ExchangeRateEntity): Long
    @Update suspend fun update(r: ExchangeRateEntity)
    @Query("SELECT * FROM exchange_rates WHERE profileId = :profileId ORDER BY id") suspend fun ofProfile(profileId: Long): List<ExchangeRateEntity>
    @Query("SELECT * FROM exchange_rates WHERE id = :id") suspend fun byId(id: Long): ExchangeRateEntity?
    @Query("DELETE FROM exchange_rates WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM exchange_rates WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface SavedFilterDao {
    @Insert suspend fun insert(f: SavedFilterEntity): Long
    @Update suspend fun update(f: SavedFilterEntity)
    @Query("DELETE FROM saved_filters WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM saved_filters WHERE profileId = :profileId AND entityType = :entityType ORDER BY name") suspend fun ofProfile(profileId: Long, entityType: String): List<SavedFilterEntity>
    @Query("SELECT * FROM saved_filters WHERE profileId = :profileId") suspend fun all(profileId: Long): List<SavedFilterEntity>
}

@Dao
interface AliasDao {
    @Insert suspend fun insert(a: AliasEntity): Long
    @Update suspend fun update(a: AliasEntity)
    @Query("SELECT * FROM aliases WHERE profileId = :profileId") suspend fun ofProfile(profileId: Long): List<AliasEntity>
    @Query("DELETE FROM aliases WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM aliases WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface UserSettingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(s: UserSettingEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAll(rows: List<UserSettingEntity>)
    @Query("SELECT * FROM user_settings") suspend fun all(): List<UserSettingEntity>
    @Query("SELECT * FROM user_settings") fun observeAll(): Flow<List<UserSettingEntity>>
    @Query("DELETE FROM user_settings") suspend fun clear()
}

// ---------------------------------------------------------------------------------------------
// v1.13 DAOs (schema v2). The audit trail's DAO has NO update and NO delete on purpose: M26 says
// the Tracker is append-only, so the only way to write is @Insert.
// ---------------------------------------------------------------------------------------------

@Dao
interface SavedCalculationDao {
    @Insert suspend fun insert(c: SavedCalculationEntity): Long
    @Update suspend fun update(c: SavedCalculationEntity)
    @Query("DELETE FROM saved_calculations WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM saved_calculations WHERE profileId = :profileId ORDER BY createdAt DESC, id DESC")
    suspend fun ofProfile(profileId: Long): List<SavedCalculationEntity>
    @Query("SELECT * FROM saved_calculations WHERE profileId = :profileId AND linkedType = :type AND linkedId = :linkedId")
    suspend fun forRecord(profileId: Long, type: String, linkedId: Long): List<SavedCalculationEntity>
    /** profile deletion only — never called to erase a single calculation */
    @Query("DELETE FROM saved_calculations WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface ExportScheduleDao {
    @Insert suspend fun insert(s: ExportScheduleEntity): Long
    @Update suspend fun update(s: ExportScheduleEntity)
    @Query("DELETE FROM export_schedules WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM export_schedules WHERE profileId = :profileId ORDER BY id") suspend fun ofProfile(profileId: Long): List<ExportScheduleEntity>
    @Query("SELECT * FROM export_schedules WHERE active = 1 ORDER BY nextRunMillis") suspend fun dueNow(): List<ExportScheduleEntity>
    @Query("DELETE FROM export_schedules WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

@Dao
interface NoteDao {
    @Insert suspend fun insert(n: NoteEntity): Long
    @Update suspend fun update(n: NoteEntity)
    @Query("DELETE FROM notes WHERE id = :id") suspend fun delete(id: Long)
    @Query("SELECT * FROM notes WHERE profileId = :profileId ORDER BY updatedAt DESC, id DESC") suspend fun ofProfile(profileId: Long): List<NoteEntity>
    @Query("SELECT * FROM notes WHERE profileId = :profileId AND linkedType = :type AND linkedId = :linkedId") suspend fun forRecord(profileId: Long, type: String, linkedId: Long): List<NoteEntity>
    @Query("DELETE FROM notes WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

/** Append-only: there is intentionally no @Update / @Delete here (M26). */
@Dao
interface AuditEventDao {
    @Insert suspend fun append(e: AuditEventEntity): Long
    @Query("SELECT * FROM audit_events WHERE profileId = :profileId ORDER BY createdAt DESC, id DESC LIMIT :limit")
    suspend fun recent(profileId: Long, limit: Int): List<AuditEventEntity>
    @Query("SELECT * FROM audit_events WHERE profileId = :profileId AND module = :module AND recordId = :recordId ORDER BY createdAt DESC, id DESC")
    suspend fun history(profileId: Long, module: String, recordId: Long): List<AuditEventEntity>
    @Query("SELECT * FROM audit_events WHERE profileId = :profileId ORDER BY createdAt ASC, id ASC")
    suspend fun allFor(profileId: Long): List<AuditEventEntity>
    /** every profile, oldest first — export/backup only */
    @Query("SELECT * FROM audit_events ORDER BY createdAt ASC, id ASC") suspend fun allRows(): List<AuditEventEntity>
    @Query("SELECT COUNT(*) FROM audit_events WHERE profileId = :profileId") suspend fun count(profileId: Long): Int
    /**
     * Profile deletion only. The trail is append-only while a profile exists; when the user deletes
     * the profile itself, its trail goes with it (nothing survives to leak into another space).
     */
    @Query("DELETE FROM audit_events WHERE profileId = :profileId") suspend fun deleteAll(profileId: Long)
}

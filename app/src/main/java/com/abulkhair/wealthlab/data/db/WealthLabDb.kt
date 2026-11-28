package com.abulkhair.wealthlab.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

/**
 * Room database, schema v1.
 *
 * Migration policy (D1, D9): every schema change MUST ship with
 *  1. a [Migration] in [MIGRATIONS] that preserves user data,
 *  2. a `MigrationTest` that opens the old schema and upgrades it, and
 *  3. the RESTORE DRILL (`BackupRestoreTest`) proving a backup taken before the update restores
 *     into the upgraded app with identical balances.
 *
 * Deleting a profile cascades to every module table, so a deleted local user space leaves no orphans.
 */
@Database(
    entities = [
        UserEntity::class, ProfileEntity::class, AccountEntity::class, CategoryEntity::class, TagEntity::class,
        TransactionEntity::class, TransactionTagEntity::class, AttachmentEntity::class, DebtEntity::class,
        AssetEntity::class, InvestmentEntity::class, GoalEntity::class, BudgetEntity::class, ProjectEntity::class,
        GameyaEntity::class, GameyaRoundEntity::class, RecurringRuleEntity::class, ReminderEntity::class,
        ExchangeRateEntity::class, SavedFilterEntity::class, AliasEntity::class, UserSettingEntity::class,
        SavedCalculationEntity::class, ExportScheduleEntity::class, NoteEntity::class, AuditEventEntity::class
    ],
    version = SCHEMA_VERSION,
    exportSchema = true
)
abstract class WealthLabDb : RoomDatabase() {
    abstract fun users(): UserDao
    abstract fun profiles(): ProfileDao
    abstract fun accounts(): AccountDao
    abstract fun categories(): CategoryDao
    abstract fun tags(): TagDao
    abstract fun transactions(): TransactionDao
    abstract fun transactionTags(): TransactionTagDao
    abstract fun attachments(): AttachmentDao
    abstract fun debts(): DebtDao
    abstract fun assets(): AssetDao
    abstract fun investments(): InvestmentDao
    abstract fun goals(): GoalDao
    abstract fun budgets(): BudgetDao
    abstract fun projects(): ProjectDao
    abstract fun gameyas(): GameyaDao
    abstract fun gameyaRounds(): GameyaRoundDao
    abstract fun recurringRules(): RecurringRuleDao
    abstract fun reminders(): ReminderDao
    abstract fun exchangeRates(): ExchangeRateDao
    abstract fun savedFilters(): SavedFilterDao
    abstract fun aliases(): AliasDao
    abstract fun settings(): UserSettingDao

    // ---- v1.13 (schema v2) ----
    abstract fun savedCalculations(): SavedCalculationDao
    abstract fun exportSchedules(): ExportScheduleDao
    abstract fun notes(): NoteDao
    abstract fun auditEvents(): AuditEventDao

    companion object {
        const val NAME = "wealthlab.db"

        /** Empty today (schema v1 is the first version). Add one entry per future version. */
        /**
         * v1 -> v2 (master prompt v1.13). Six ADDITIVE changes, no table is rebuilt and no column is
         * dropped, so a user's data survives the update untouched:
         *  - goals gained period/span/category/notes/deposit-plan columns (M9),
         *  - budgets gained a name and a money type (M6),
         *  - four new tables: saved_calculations (M29), export_schedules (M30), notes, audit_events (M26).
         * Every ALTER has a constant default so existing rows are valid immediately.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE goals ADD COLUMN periodKind TEXT NOT NULL DEFAULT 'CUSTOM'")
                db.execSQL("ALTER TABLE goals ADD COLUMN startDateMillis INTEGER")
                db.execSQL("ALTER TABLE goals ADD COLUMN endDateMillis INTEGER")
                db.execSQL("ALTER TABLE goals ADD COLUMN categoryId INTEGER")
                db.execSQL("ALTER TABLE goals ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE goals ADD COLUMN depositCount INTEGER")
                db.execSQL("ALTER TABLE goals ADD COLUMN depositValueMinor INTEGER")
                db.execSQL("ALTER TABLE goals ADD COLUMN tagIdsCsv TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE budgets ADD COLUMN name TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE budgets ADD COLUMN budgetType TEXT NOT NULL DEFAULT 'EXPENSE'")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_calculations` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` INTEGER NOT NULL, `name` TEXT, `expression` TEXT NOT NULL, " +
                        "`resultMinor` INTEGER NOT NULL, `currencyCode` TEXT, `linkedType` TEXT, " +
                        "`linkedId` INTEGER, `createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_calculations_profileId` ON `saved_calculations` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_calculations_linkedType_linkedId` ON `saved_calculations` (`linkedType`, `linkedId`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `export_schedules` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `frequency` TEXT NOT NULL, " +
                        "`periodKind` TEXT NOT NULL, `folderUri` TEXT NOT NULL, `keepCount` INTEGER NOT NULL, " +
                        "`encrypt` INTEGER NOT NULL, `active` INTEGER NOT NULL, `nextRunMillis` INTEGER NOT NULL, " +
                        "`exactAlarms` INTEGER NOT NULL, `lastRunMillis` INTEGER, " +
                        "`plaintextWarningAcknowledged` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_schedules_profileId` ON `export_schedules` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_export_schedules_nextRunMillis` ON `export_schedules` (`nextRunMillis`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `notes` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` INTEGER NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, " +
                        "`linkedType` TEXT, `linkedId` INTEGER, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_profileId` ON `notes` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_linkedType_linkedId` ON `notes` (`linkedType`, `linkedId`)")

                // append-only audit trail: no UPDATE/DELETE path exists in the DAO or the store
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `audit_events` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` INTEGER NOT NULL, `userId` INTEGER NOT NULL, `module` TEXT NOT NULL, " +
                        "`recordId` INTEGER NOT NULL, `action` TEXT NOT NULL, `actorKind` TEXT NOT NULL, " +
                        "`fieldChangesJson` TEXT NOT NULL, `note` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`profileId`) REFERENCES `profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_profileId` ON `audit_events` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_profileId_module_recordId` ON `audit_events` (`profileId`, `module`, `recordId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_events_createdAt` ON `audit_events` (`createdAt`)")
            }
        }

        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2)

        fun build(context: Context): WealthLabDb =
            Room.databaseBuilder(context.applicationContext, WealthLabDb::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                // Never fall back to destructive migration: losing a household's records silently is
                // exactly the failure mode D1 forbids. A missing migration must crash in CI, not ship.
                .build()
    }
}

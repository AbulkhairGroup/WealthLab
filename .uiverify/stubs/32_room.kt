@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.room

import kotlin.reflect.KClass
import androidx.room.migration.Migration

/** Annotations only — Room's code generation never runs in this check, but the source must compile. */
annotation class Entity(
    val tableName: String = "",
    val indices: Array<Index> = [],
    val foreignKeys: Array<ForeignKey> = [],
    val primaryKeys: Array<String> = []
)
annotation class Index(vararg val value: String, val unique: Boolean = false, val name: String = "")
annotation class PrimaryKey(val autoGenerate: Boolean = false)
annotation class ColumnInfo(val name: String = "", val defaultValue: String = "", val index: Boolean = false)
annotation class ForeignKey(
    val entity: KClass<*>,
    val parentColumns: Array<String> = [],
    val childColumns: Array<String> = [],
    val onDelete: Int = NO_ACTION,
    val onUpdate: Int = NO_ACTION
) {
    companion object {
        const val NO_ACTION = 1
        const val RESTRICT = 2
        const val SET_NULL = 3
        const val SET_DEFAULT = 4
        const val CASCADE = 5
    }
}
annotation class Embedded(val prefix: String = "")
annotation class TypeConverter
annotation class TypeConverters(vararg val value: KClass<*> = [])
annotation class Dao
annotation class Insert(val onConflict: Int = OnConflictStrategy.ABORT)
annotation class Update
annotation class Delete
annotation class Query(val value: String)
annotation class Transaction
annotation class Ignore
annotation class DatabaseView(val value: String)

object OnConflictStrategy {
    const val REPLACE = 1
    const val ROLLBACK = 2
    const val ABORT = 3
    const val FAIL = 4
    const val IGNORE = 5
}

annotation class Database(
    val entities: Array<KClass<*>> = [],
    val version: Int = 1,
    val exportSchema: Boolean = true,
    val views: Array<KClass<*>> = []
)

abstract class RoomDatabase {
    abstract fun close()
    open fun clearAllTables() {}
    open fun <R> runInTransaction(body: () -> R): R = body()
    open suspend fun <R> withTransaction(body: suspend () -> R): R = body()
}
object Room {
    @JvmStatic fun <T : RoomDatabase> databaseBuilder(context: Any?, klass: Class<T>, name: String?): Builder<T> =
        Builder()
    class Builder<T : RoomDatabase> internal constructor() {
        fun addMigrations(vararg migrations: androidx.room.migration.Migration): Builder<T> = this
        fun allowMainThreadQueries(): Builder<T> = this
        fun fallbackToDestructiveMigration(): Builder<T> = this
        fun setJournalMode(mode: Any?): Builder<T> = this
        /** real Room instantiates the generated subclass; the stub can only assert the type */
        @Suppress("UNCHECKED_CAST")
        fun build(): T = throw UnsupportedOperationException("stub")
    }
}
suspend fun <R> RoomDatabase.withTransaction(body: suspend () -> R): R = body()

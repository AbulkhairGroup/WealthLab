@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.room.migration

import androidx.sqlite.db.SupportSQLiteDatabase

/** Room migrations: version-to-version SQL. The stub compiles them; it does not run them. */
abstract class Migration(val startVersion: Int, val endVersion: Int) {
    abstract fun migrate(db: SupportSQLiteDatabase)
}

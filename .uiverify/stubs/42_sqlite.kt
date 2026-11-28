@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.sqlite.db

interface SupportSQLiteDatabase {
    fun execSQL(sql: String)
    fun execSQL(sql: String, bindArgs: Array<Any?>)
    fun query(query: String): SupportSQLiteStatement
    fun beginTransaction()
    fun setTransactionSuccessful()
    fun endTransaction()
    val version: Int
}
interface SupportSQLiteStatement { fun executeUpdateDelete(): Int }

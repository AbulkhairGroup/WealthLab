@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.datastore.preferences.core

interface Preferences {
    operator fun <T> get(key: Key<T>): T?
    class Key<T>
}
class MutablePreferences : Preferences {
    override fun <T> get(key: Preferences.Key<T>): T? = null
    operator fun <T> set(key: Preferences.Key<T>, value: T) {}
    fun <T> remove(key: Preferences.Key<T>): T? = null
    fun clear() {}
}
fun booleanPreferencesKey(name: String): Preferences.Key<Boolean> = Preferences.Key()
fun intPreferencesKey(name: String): Preferences.Key<Int> = Preferences.Key()
fun longPreferencesKey(name: String): Preferences.Key<Long> = Preferences.Key()
fun doublePreferencesKey(name: String): Preferences.Key<Double> = Preferences.Key()
fun stringPreferencesKey(name: String): Preferences.Key<String> = Preferences.Key()
fun stringSetPreferencesKey(name: String): Preferences.Key<Set<String>> = Preferences.Key()
fun byteArrayPreferencesKey(name: String): Preferences.Key<ByteArray> = Preferences.Key()

/** the extension the app calls as `dataStore.edit { it[key] = value }` */
suspend fun androidx.datastore.core.DataStore<Preferences>.edit(
    transform: suspend (MutablePreferences) -> Unit
): Preferences = MutablePreferences()

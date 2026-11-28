@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.datastore.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlin.properties.ReadOnlyProperty
import kotlin.reflect.KProperty

/** `private val Context.dataStore by preferencesDataStore(name = "…")` */
fun preferencesDataStore(name: String, produceMigrations: Any? = null): ReadOnlyProperty<Context, DataStore<Preferences>> =
    object : ReadOnlyProperty<Context, DataStore<Preferences>> {
        override fun getValue(thisRef: Context, property: KProperty<*>): DataStore<Preferences> =
            object {
                val store = object : DataStore<Preferences> {
                    override val data: kotlinx.coroutines.flow.Flow<Preferences> =
                        object : kotlinx.coroutines.flow.Flow<Preferences> {
                            override suspend fun collect(collector: kotlinx.coroutines.flow.FlowCollector<Preferences>) {}
                        }
                }
            }.store
    }

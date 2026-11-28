@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.datastore.core

import kotlinx.coroutines.flow.Flow

interface DataStore<T> { val data: Flow<T> }
abstract class DataStoreFactory
class Serializer<T>

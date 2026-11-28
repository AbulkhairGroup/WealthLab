@file:Suppress("unused", "UNUSED_PARAMETER")
package kotlinx.coroutines.flow

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** fun interface in the real library, so `flow.collect { }` lambda syntax resolves */
fun interface FlowCollector<in T> { suspend fun emit(value: T) }
interface Flow<out T> { suspend fun collect(collector: FlowCollector<T>) }
interface SharedFlow<out T> : Flow<T>
interface StateFlow<out T> : SharedFlow<T> { val value: T }
interface MutableStateFlow<T> : StateFlow<T> { override var value: T }

/** matches kotlinx.coroutines.flow.MutableStateFlow(value) */
fun <T> MutableStateFlow(value: T): MutableStateFlow<T> =
    object : MutableStateFlow<T> {
        override var value: T = value
        override suspend fun collect(collector: FlowCollector<T>) { collector.emit(value) }
    }

fun <T> StateFlow<T>.asStateFlow(): StateFlow<T> = this
fun <T> MutableStateFlow<T>.asStateFlow(): StateFlow<T> = this
fun <T> MutableStateFlow<T>.asMutableStateFlow(): MutableStateFlow<T> = this
fun <T> Flow<T>.asStateFlow(scope: CoroutineScope, initial: T): StateFlow<T> =
    object : StateFlow<T> { override val value: T = initial
        override suspend fun collect(collector: FlowCollector<T>) { this@asStateFlow.collect(collector) } }

fun <T, R> Flow<T>.map(transform: suspend (value: T) -> R): Flow<R> =
    object : Flow<R> { override suspend fun collect(collector: FlowCollector<R>) { this@map.collect { collector.emit(transform(it)) } } }
fun <T> Flow<T>.filter(predicate: suspend (T) -> Boolean): Flow<T> =
    object : Flow<T> { override suspend fun collect(collector: FlowCollector<T>) { this@filter.collect { if (predicate(it)) collector.emit(it) } } }
fun <T> Flow<T>.distinctUntilChanged(): Flow<T> = this
fun <T> Flow<T>.onEach(action: suspend (T) -> Unit): Flow<T> =
    object : Flow<T> { override suspend fun collect(collector: FlowCollector<T>) { this@onEach.collect { action(it); collector.emit(it) } } }
fun <T> Flow<T>.catch(action: suspend (Throwable) -> Unit): Flow<T> = this
fun <T> Flow<T>.flowOn(context: kotlinx.coroutines.CoroutineContext): Flow<T> = this
suspend fun <T> Flow<T>.first(): T = throw NoSuchElementException("stub")
suspend fun <T> Flow<T>.first(predicate: suspend (T) -> Boolean): T = throw NoSuchElementException("stub")
suspend fun <T> Flow<T>.collect(collector: suspend (T) -> Unit) { collect(object : FlowCollector<T> { override suspend fun emit(value: T) = collector(value) }) }
fun <T> flow(block: suspend FlowCollector<T>.() -> Unit): Flow<T> =
    object : Flow<T> { override suspend fun collect(collector: FlowCollector<T>) {} }
fun <T> Flow<T>.stateIn(scope: CoroutineScope, started: Any? = null, initial: T): StateFlow<T> =
    object : StateFlow<T> { override val value: T = initial
        override suspend fun collect(collector: FlowCollector<T>) {} }
fun <T> CoroutineScope.launchIn(flow: Flow<T>): kotlinx.coroutines.Job = launch { flow.collect {} }

@file:Suppress("unused", "UNUSED_PARAMETER")
package kotlinx.coroutines

/**
 * Minimal coroutines surface: just enough structure for Android code that declares scopes, launches
 * work and awaits suspend functions to type-check. Nothing here runs.
 */
interface CoroutineContext {
    fun <E : CoroutineContext.Element> get(key: Key<E>): E?
    /** `a + b` — a member of the real interface, so it needs no import */
    operator fun plus(context: CoroutineContext): CoroutineContext = this
    interface Key<E> { }
    interface Element : CoroutineContext {
        val key: Key<*>
        override fun <E : Element> get(key: Key<E>): E? = if (this.key == key) @Suppress("UNCHECKED_CAST") (this as E) else null
    }
}

object EmptyCoroutineContext : CoroutineContext {
    override fun <E : CoroutineContext.Element> get(key: CoroutineContext.Key<E>): E? = null
}


interface Job : CoroutineContext.Element {
    val isActive: Boolean
    fun cancel()
    override val key: CoroutineContext.Key<*> get() = Key
    object Key : CoroutineContext.Key<Job>
}

open class JobImpl(parent: Job? = null) : Job {
    override val isActive: Boolean = true
    override fun cancel() {}
}

fun Job(parent: Job? = null): Job = JobImpl(parent)
class SupervisorJob : JobImpl()

abstract class CoroutineDispatcher : CoroutineContext.Element {
    override val key: CoroutineContext.Key<*> get() = Key
    object Key : CoroutineContext.Key<CoroutineDispatcher>
    /** Dispatchers.Main.immediate */
    open val immediate: CoroutineDispatcher get() = this
}

object Dispatchers {
    @JvmStatic val Default: CoroutineDispatcher = object : CoroutineDispatcher() {}
    @JvmStatic val IO: CoroutineDispatcher = object : CoroutineDispatcher() {}
    @JvmStatic val Main: CoroutineDispatcher = object : CoroutineDispatcher() {
        override val immediate: CoroutineDispatcher get() = this
    }
    @JvmStatic val Unconfined: CoroutineDispatcher = object : CoroutineDispatcher() {}
}

interface CoroutineScope { val coroutineContext: CoroutineContext }

fun CoroutineScope(
    context: CoroutineContext = EmptyCoroutineContext
): CoroutineScope = object : CoroutineScope {
    override val coroutineContext: CoroutineContext = context
}

fun CoroutineScope.launch(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.() -> Unit
): Job = JobImpl()

fun CoroutineScope.async(
    context: CoroutineContext = EmptyCoroutineContext,
    block: suspend CoroutineScope.() -> Unit
): Job = JobImpl()

suspend fun <T> withContext(context: CoroutineContext, block: suspend CoroutineScope.() -> T): T =
    CoroutineScope().block()

fun <T> runBlocking(context: CoroutineContext = EmptyCoroutineContext, block: suspend CoroutineScope.() -> T): T =
    throw UnsupportedOperationException("stub")

suspend fun delay(timeMillis: Long) {}
fun CoroutineScope.cancel() {}

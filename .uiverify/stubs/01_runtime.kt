@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.runtime

@Target(AnnotationTarget.FUNCTION, AnnotationTarget.TYPE)
annotation class Composable
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER)
annotation class ReadOnlyComposable
annotation class Immutable
annotation class Stable
annotation class NonRestartableComposable

interface State<T> { val value: T }
interface MutableState<T> : State<T> { override var value: T }

fun <T> mutableStateOf(value: T): MutableState<T> = object : MutableState<T> { override var value: T = value }

typealias ProvidableCompositionLocal<T> = CompositionLocal<T>

interface CompositionLocal<T> {
    /** set by CompositionLocalProvider; may be null outside a provided scope */
    val current: T
}
class ProvidedValue<T>
fun <T> staticCompositionLocalOf(defaultFactory: () -> T): CompositionLocal<T> =
    object : CompositionLocal<T> { override val current: T get() = defaultFactory() }
fun <T> compositionLocalOf(policy: Any? = null, defaultFactory: () -> T): CompositionLocal<T> =
    object : CompositionLocal<T> { override val current: T get() = defaultFactory() }
infix fun <T> CompositionLocal<T>.provides(value: T): ProvidedValue<T> = ProvidedValue()
fun CompositionLocalProvider(vararg values: Any?, content: () -> Unit) {}

fun <T> remember(calculation: () -> T): T = calculation()
fun <T> remember(key1: Any?, calculation: () -> T): T = calculation()
fun <T> remember(key1: Any?, key2: Any?, calculation: () -> T): T = calculation()
fun <T> remember(key1: Any?, key2: Any?, key3: Any?, calculation: () -> T): T = calculation()
fun <T> remember(vararg keys: Any?, calculation: () -> T): T = calculation()
fun <T> mutableStateListOf(vararg values: T): MutableList<T> = values.toMutableList()
fun <T> derivedStateOf(calculation: () -> T): State<T> = object : State<T> { override val value: T get() = calculation() }
fun <T> rememberUpdatedState(newValue: T): State<T> = mutableStateOf(newValue)
class DisposableEffectResult { fun onDispose(onDisposeEffect: () -> Unit) {} }
fun DisposableEffect(key1: Any?, effect: DisposableEffectResult.() -> Unit): DisposableEffectResult = DisposableEffectResult()
fun LaunchedEffect(key1: Any?, block: suspend () -> Unit) {}
fun LaunchedEffect(vararg keys: Any?, block: suspend () -> Unit) {}
fun SideEffect(effect: () -> Unit) {}


/** `val x by remember { … }` / `var y by remember { mutableStateOf(…) }` — Compose's own delegates. */
operator fun <T> State<T>.getValue(thisObj: Any?, property: Any?): T = value
operator fun <T> MutableState<T>.setValue(thisObj: Any?, property: Any?, value: T) { this.value = value }

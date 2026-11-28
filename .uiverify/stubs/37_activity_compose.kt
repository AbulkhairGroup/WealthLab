@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.lifecycle.compose

import androidx.compose.runtime.State
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.StateFlow

/** `val state by vm.state.collectAsStateWithLifecycle()` */
fun <T> StateFlow<T>.collectAsStateWithLifecycle(
    initialValue: T? = null,
    lifecycle: Lifecycle? = null,
    minActiveState: Int = 0
): State<T> = throw UnsupportedOperationException("stub")

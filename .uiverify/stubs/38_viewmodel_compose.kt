@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.lifecycle.viewmodel.compose

import androidx.lifecycle.ViewModel

/** `val vm: AppViewModel = viewModel()` */
inline fun <reified VM : ViewModel> viewModel(
    viewModelStoreOwner: Any? = null,
    key: String? = null,
    factory: Any? = null,
    extras: Any? = null
): VM = throw UnsupportedOperationException("stub")

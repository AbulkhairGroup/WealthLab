@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.text

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType

/** foundation.text re-exports the keyboard options the app imports for search/chat fields. */
typealias KeyboardOptions = androidx.compose.ui.text.input.KeyboardOptions

/** IME actions wired to "send" on the assistant field. */
class KeyboardActions(
    val onDone: (Any) -> Unit = {},
    val onGo: (Any) -> Unit = {},
    val onNext: (Any) -> Unit = {},
    val onPrevious: (Any) -> Unit = {},
    val onSearch: (Any) -> Unit = {},
    val onSend: (Any) -> Unit = {}
)

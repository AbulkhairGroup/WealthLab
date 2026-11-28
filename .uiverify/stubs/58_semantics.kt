@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui.semantics

import androidx.compose.ui.Modifier

/** Accessibility semantics used for screen-reader labels on icon-only buttons. */
class SemanticsPropertyReceiver
fun Modifier.semantics(mergeDescendants: Boolean = false, properties: SemanticsPropertyReceiver.() -> Unit): Modifier = this
var SemanticsPropertyReceiver.contentDescription: String
    get() = ""
    set(value) {}

@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

class ScrollState { var value: Int = 0 }
@Composable fun rememberScrollState(initial: Int = 0): ScrollState = ScrollState()
class BorderStroke(val width: androidx.compose.ui.unit.Dp, val brush: Any?)
class MutableInteractionSource
class Indication

@Composable fun Modifier.background(color: Color): Modifier = this
@Composable fun Modifier.background(color: Color, shape: Shape): Modifier = this
@Composable fun Modifier.border(width: androidx.compose.ui.unit.Dp, color: Color, shape: Shape): Modifier = this
@Composable fun Modifier.border(stroke: BorderStroke, shape: Shape): Modifier = this
@Composable fun Modifier.clickable(enabled: Boolean = true, onClickLabel: String? = null, role: Any? = null, onClick: () -> Unit): Modifier = this
@Composable fun Modifier.clickable(onClick: () -> Unit): Modifier = this
@Composable fun Modifier.clickable(interactionSource: Any?, indication: Any?, enabled: Boolean = true, onClickLabel: String? = null, role: Any? = null, onClick: () -> Unit): Modifier = this
@Composable fun Modifier.combinedClickable(onClick: () -> Unit, onLongClick: (() -> Unit)? = null): Modifier = this
@Composable fun Modifier.selectable(selected: Boolean, enabled: Boolean = true, role: Any? = null, onClick: () -> Unit): Modifier = this
@Composable fun Modifier.verticalScroll(state: ScrollState, enabled: Boolean = true, flingBehavior: Any? = null, reverseScrolling: Boolean = false): Modifier = this
@Composable fun Modifier.horizontalScroll(state: ScrollState, enabled: Boolean = true): Modifier = this
@Composable fun Modifier.indication(interactionSource: Any?, indication: Any?): Modifier = this

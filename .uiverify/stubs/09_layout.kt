@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize

annotation class ExperimentalLayoutApi

interface ColumnScope { fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier; fun Modifier.align(alignment: Alignment.Horizontal): Modifier }
interface RowScope { fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier; fun Modifier.align(alignment: Alignment.Vertical): Modifier }
interface BoxScope { fun Modifier.align(alignment: Alignment): Modifier; fun Modifier.matchParentSize(): Modifier }

class Arrangement {
    interface Vertical
    interface Horizontal
    object Top : Vertical
    object Bottom : Vertical
    object Center : Vertical, Horizontal
    object Start : Horizontal
    object End : Horizontal
    object CenterHorizontally : Horizontal
    object SpaceBetween : Horizontal
    class spacedBy(spacing: Dp) : Vertical, Horizontal
}

@Composable fun Column(modifier: Modifier = Modifier, verticalArrangement: Arrangement.Vertical = Arrangement.Top, horizontalAlignment: Alignment.Horizontal = Alignment.Start, content: ColumnScope.() -> Unit) {}
@Composable fun Row(modifier: Modifier = Modifier, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalAlignment: Alignment.Vertical = Alignment.Top, content: RowScope.() -> Unit) {}
@Composable fun Box(modifier: Modifier = Modifier, contentAlignment: Alignment = Alignment.TopStart, propagateMinConstraints: Boolean = false, content: BoxScope.() -> Unit) {}
/** the content-less Box overload real Compose provides (e.g. a colour swatch) */
@Composable fun Box(modifier: Modifier) {}
@Composable fun Spacer(modifier: Modifier) {}
@Composable fun FlowRow(modifier: Modifier = Modifier, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalArrangement: Arrangement.Vertical = Arrangement.Top, maxItemsInEachRow: Int = Int.MAX_VALUE, content: RowScope.() -> Unit) {}

class PaddingValues { companion object { val Zero: PaddingValues = PaddingValues() } }
fun PaddingValues(all: Dp): PaddingValues = PaddingValues()
fun PaddingValues(horizontal: Dp = Dp.Unspecified, vertical: Dp = Dp.Unspecified): PaddingValues = PaddingValues()
fun PaddingValues(start: Dp = Dp.Unspecified, top: Dp = Dp.Unspecified, end: Dp = Dp.Unspecified, bottom: Dp = Dp.Unspecified): PaddingValues = PaddingValues()

fun Modifier.padding(all: Dp): Modifier = this
fun Modifier.padding(horizontal: Dp = Dp.Unspecified, vertical: Dp = Dp.Unspecified): Modifier = this
fun Modifier.padding(start: Dp = Dp.Unspecified, top: Dp = Dp.Unspecified, end: Dp = Dp.Unspecified, bottom: Dp = Dp.Unspecified): Modifier = this
fun Modifier.padding(paddingValues: PaddingValues): Modifier = this
fun Modifier.size(size: Dp): Modifier = this
fun Modifier.size(width: Dp, height: Dp): Modifier = this
fun Modifier.size(size: DpSize): Modifier = this
fun Modifier.width(width: Dp): Modifier = this
fun Modifier.height(height: Dp): Modifier = this
fun Modifier.widthIn(min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Modifier = this
fun Modifier.heightIn(min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Modifier = this
fun Modifier.sizeIn(minWidth: Dp = Dp.Unspecified, minHeight: Dp = Dp.Unspecified, maxWidth: Dp = Dp.Unspecified, maxHeight: Dp = Dp.Unspecified): Modifier = this
fun Modifier.fillMaxWidth(fraction: Float = 1f): Modifier = this
fun Modifier.fillMaxHeight(fraction: Float = 1f): Modifier = this
fun Modifier.fillMaxSize(fraction: Float = 1f): Modifier = this
fun Modifier.wrapContentWidth(): Modifier = this
fun Modifier.wrapContentHeight(): Modifier = this
fun Modifier.aspectRatio(ratio: Float, matchHeightConstraintsFirst: Boolean = false): Modifier = this
fun Modifier.offset(x: Dp = Dp.Unspecified, y: Dp = Dp.Unspecified): Modifier = this
fun Modifier.defaultMinSize(minWidth: Dp = Dp.Unspecified, minHeight: Dp = Dp.Unspecified): Modifier = this
fun Modifier.navigationBarsPadding(): Modifier = this
fun Modifier.statusBarsPadding(): Modifier = this
fun Modifier.systemBarsPadding(): Modifier = this
fun Modifier.imePadding(): Modifier = this

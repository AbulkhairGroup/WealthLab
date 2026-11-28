@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.lazy.grid

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class GridCells { companion object { fun Fixed(count: Int): GridCells = GridCells(); fun Adaptive(minSize: androidx.compose.ui.unit.Dp): GridCells = GridCells() } }
class LazyGridScope {
    fun <T> items(items: List<T>, key: ((item: T) -> Any)? = null, span: ((item: T) -> Any)? = null, contentType: ((item: T) -> Any?)? = null, itemContent: (item: T) -> Unit) {}
    fun items(count: Int, key: ((index: Int) -> Any)? = null, span: ((index: Int) -> Any)? = null, itemContent: (index: Int) -> Unit) {}
    fun item(key: Any? = null, span: Any? = null, content: () -> Unit) {}
}
@Composable fun LazyVerticalGrid(columns: GridCells, modifier: Modifier = Modifier, state: Any? = null, contentPadding: PaddingValues = PaddingValues.Zero, reverseLayout: Boolean = false, verticalArrangement: Arrangement.Vertical = Arrangement.Top, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, flingBehavior: Any? = null, userScrollEnabled: Boolean = true, content: LazyGridScope.() -> Unit) {}

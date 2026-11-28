@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.lazy

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class LazyListScope {
    fun item(key: Any? = null, contentType: Any? = null, content: () -> Unit) {}
    fun items(count: Int, key: ((index: Int) -> Any)? = null, contentType: (index: Int) -> Any? = { null }, itemContent: (index: Int) -> Unit) {}
    fun <T> items(items: List<T>, key: ((item: T) -> Any)? = null, contentType: ((item: T) -> Any?)? = null, itemContent: (item: T) -> Unit) {}
    fun item(content: () -> Unit) {}
}
@Composable fun LazyColumn(modifier: Modifier = Modifier, state: Any? = null, contentPadding: PaddingValues = PaddingValues.Zero, reverseLayout: Boolean = false, verticalArrangement: Arrangement.Vertical = Arrangement.Top, horizontalAlignment: androidx.compose.ui.Alignment.Horizontal = androidx.compose.ui.Alignment.Start, flingBehavior: Any? = null, userScrollEnabled: Boolean = true, content: LazyListScope.() -> Unit) {}
@Composable fun LazyRow(modifier: Modifier = Modifier, state: Any? = null, contentPadding: PaddingValues = PaddingValues.Zero, reverseLayout: Boolean = false, horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, verticalAlignment: androidx.compose.ui.Alignment.Vertical = androidx.compose.ui.Alignment.Top, flingBehavior: Any? = null, userScrollEnabled: Boolean = true, content: LazyListScope.() -> Unit) {}
class LazyListState
@Composable fun rememberLazyListState(): LazyListState = LazyListState()

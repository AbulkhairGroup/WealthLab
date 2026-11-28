@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.lazy.grid

import androidx.compose.runtime.Composable

/** `items(list) { }` inside LazyVerticalGrid (theme/space pickers). LazyGridScope itself is in 13. */
fun <T> LazyGridScope.items(items: List<T>, key: ((item: T) -> Any)? = null, itemContent: @Composable (item: T) -> Unit) {}
fun LazyGridScope.items(count: Int, itemContent: @Composable (index: Int) -> Unit) {}
fun LazyGridScope.item(content: @Composable () -> Unit) {}

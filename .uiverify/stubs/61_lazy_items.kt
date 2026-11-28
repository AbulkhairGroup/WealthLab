@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.lazy

import androidx.compose.runtime.Composable

/** `items(list) { }` / `itemsIndexed(list) { }` inside LazyColumn/LazyRow. */
fun <T> LazyListScope.items(items: List<T>, key: ((item: T) -> Any)? = null, itemContent: @Composable (item: T) -> Unit) {}
fun <T> LazyListScope.itemsIndexed(items: List<T>, itemContent: @Composable (index: Int, item: T) -> Unit) {}
fun LazyListScope.items(count: Int, itemContent: @Composable (index: Int) -> Unit) {}

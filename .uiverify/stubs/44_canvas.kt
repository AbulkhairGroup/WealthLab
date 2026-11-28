@file:Suppress("unused")
package androidx.compose.foundation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope

/** `Canvas(Modifier.fillMaxSize()) { … }` — the draw block receives a DrawScope. */
@Composable
fun Canvas(modifier: Modifier = Modifier, onDraw: DrawScope.() -> Unit) {}

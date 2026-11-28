@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui.draw

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale

/** `Modifier.clip(shape)` and friends from androidx.compose.ui.draw. */
fun Modifier.clip(shape: Shape): Modifier = this
fun Modifier.clipToBounds(): Modifier = this
fun Modifier.alpha(alpha: Float): Modifier = this
fun Modifier.rotate(degrees: Float): Modifier = this
fun Modifier.scale(scale: Float): Modifier = this
fun Modifier.blur(radius: Any): Modifier = this
fun Modifier.drawBehind(onDraw: DrawScope.() -> Unit): Modifier = this
fun Modifier.drawWithContent(onDraw: DrawScope.() -> Unit): Modifier = this
fun Modifier.shadow(elevation: Any, shape: Shape): Modifier = this

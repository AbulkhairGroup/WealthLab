@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui

import androidx.compose.runtime.Composable

interface Modifier {
    fun then(other: Modifier): Modifier = other
    operator fun plus(other: Modifier): Modifier = other
    companion object : Modifier
}
fun Modifier.composed(factory: Any): Modifier = this

class Alignment(val v: Int) {
    class Horizontal(val v: Int) { companion object { val Start = Horizontal(0); val End = Horizontal(1); val CenterHorizontally = Horizontal(2) } }
    class Vertical(val v: Int) { companion object { val Top = Vertical(0); val Bottom = Vertical(1); val CenterVertically = Vertical(2) } }
    companion object {
        val TopStart = Alignment(0); val TopCenter = Alignment(1); val TopEnd = Alignment(2)
        val CenterStart = Alignment(3); val Center = Alignment(4); val CenterEnd = Alignment(5)
        val BottomStart = Alignment(6); val BottomCenter = Alignment(7); val BottomEnd = Alignment(8)
        val Start = Horizontal.Start; val End = Horizontal.End; val CenterHorizontally = Horizontal.CenterHorizontally
        val Top = Vertical.Top; val Bottom = Vertical.Bottom; val CenterVertically = Vertical.CenterVertically
    }
}

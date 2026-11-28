@file:Suppress("unused")
package androidx.compose.ui.unit

class Dp(val value: Float) {
    operator fun plus(other: Dp): Dp = Dp(value + other.value)
    operator fun minus(other: Dp): Dp = Dp(value - other.value)
    operator fun times(other: Float): Dp = Dp(value * other)
    fun coerceAtLeast(minimum: Dp): Dp = Dp(maxOf(value, minimum.value))
    companion object { val Unspecified = Dp(Float.NaN); val Zero = Dp(0f) }
}
class Sp(val value: Float) { companion object { val Unspecified = Sp(Float.NaN) } }
class TextUnit(val value: Float) { companion object { val Unspecified = TextUnit(Float.NaN) } }
class DpSize(val width: Dp, val height: Dp)
class IntSize(val width: Int, val height: Int)
val Int.dp: Dp get() = Dp(this.toFloat())
val Double.dp: Dp get() = Dp(this.toFloat())
val Float.dp: Dp get() = Dp(this)
val Int.sp: TextUnit get() = TextUnit(this.toFloat())
val Float.sp: TextUnit get() = TextUnit(this)
val Double.sp: TextUnit get() = TextUnit(this.toFloat())
val Int.percent: Float get() = this.toFloat()
val Float.percent: Float get() = this
class Density

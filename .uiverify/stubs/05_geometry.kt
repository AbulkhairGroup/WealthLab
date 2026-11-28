@file:Suppress("unused")
package androidx.compose.ui.geometry

data class Offset(val x: Float, val y: Float) {
    companion object { @JvmField val Zero = Offset(0f, 0f) }
    operator fun plus(other: Offset) = Offset(x + other.x, y + other.y)
    operator fun minus(other: Offset) = Offset(x - other.x, y - other.y)
}

data class Size(val width: Float, val height: Float) {
    val minDimension: Float get() = kotlin.math.min(width, height)
    val maxDimension: Float get() = kotlin.math.max(width, height)
    val center: Offset get() = Offset(width / 2f, height / 2f)
    companion object { @JvmField val Zero = Size(0f, 0f) }
}

data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    companion object { @JvmField val Zero = Rect(0f, 0f, 0f, 0f) }
}

data class CornerRadius(val x: Float, val y: Float = x)

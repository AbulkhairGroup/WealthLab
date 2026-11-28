@file:Suppress("unused")
package androidx.compose.ui.graphics

class Color(val value: Long) {
    fun copy(alpha: Float = 1f): Color = this
    companion object {
        val White: Color get() = Color(0L)
        val Black: Color get() = Color(0L)
        val Transparent: Color get() = Color(0L)
        val Unspecified: Color get() = Color(0L)
    }
}
/** packed ARGB back to the platform int (real Compose exposes this as an extension) */
fun Color.toArgb(): Int = value.toInt()

interface Shape
interface Path {
    fun moveTo(x: Float, y: Float)
    fun lineTo(x: Float, y: Float)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float)
    fun addPath(path: Path)
    fun close()
    fun reset()
}
fun Path(): Path = throw UnsupportedOperationException()
interface Brush
interface PathEffect {
    companion object { @JvmStatic fun dashPathEffect(intervals: FloatArray, phase: Float = 0f): PathEffect = object : PathEffect {} }
}
interface ImageBitmap
class BlendMode
class FilterQuality
enum class StrokeCap { Butt, Round, Square }
enum class StrokeJoin { Miter, Round, Bevel }
interface DrawScope

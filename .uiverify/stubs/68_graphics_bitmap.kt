@file:Suppress("unused", "UNUSED_PARAMETER")
package android.graphics

/** Bitmaps are only handed to RemoteViews for the widget preview; nothing is drawn here. */
open class Bitmap {
    val width: Int get() = 0
    val height: Int get() = 0
    companion object {
        @JvmStatic fun createBitmap(width: Int, height: Int, config: Config): Bitmap = Bitmap()
    }
    enum class Config { ARGB_8888, RGB_565, ALPHA_8 }
}
class Canvas { fun drawColor(color: Int) {} }
class Paint
class Color

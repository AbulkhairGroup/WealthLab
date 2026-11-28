@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui.text.font

/** Real Compose: FontFamily is a sealed-ish class with a vararg Font constructor. */
class FontFamily(vararg fonts: Font) {
    companion object {
        val Default: FontFamily get() = FontFamily()
        val SansSerif: FontFamily get() = FontFamily()
        val Serif: FontFamily get() = FontFamily()
        val Monospace: FontFamily get() = FontFamily()
    }
}

/**
 * A resource-backed font face. In real Compose this is created by the `Font(...)` factory, but a
 * factory function with the same signature as the constructor makes `Font(...)` calls ambiguous, so
 * the stub exposes a plain class with defaulted parameters instead — call sites compile identically.
 */
class Font(val resId: Int, val weight: FontWeight? = null, val style: FontStyle? = null)
class Typeface

enum class FontWeight(val weight: Int) { Thin(100), Light(300), Normal(400), Medium(500), SemiBold(600), Bold(700), ExtraBold(800), Black(900) }
enum class FontStyle { Normal, Italic }

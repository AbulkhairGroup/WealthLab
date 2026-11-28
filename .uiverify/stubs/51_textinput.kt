@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui.text.input

/** Soft-keyboard configuration for amount/PIN/search fields. */
enum class KeyboardType {
    Text, Ascii, Number, Phone, Uri, Email, Password, NumberPassword, Decimal
}
class ImeAction private constructor() {
    companion object {
        @JvmField val Default = ImeAction()
        @JvmField val None = ImeAction()
        @JvmField val Go = ImeAction()
        @JvmField val Search = ImeAction()
        @JvmField val Send = ImeAction()
        @JvmField val Done = ImeAction()
        @JvmField val Next = ImeAction()
        @JvmField val Previous = ImeAction()
    }
}
class KeyboardOptions(
    val capitalization: Any? = null,
    val autoCorrect: Boolean = true,
    val keyboardType: KeyboardType = KeyboardType.Text,
    val imeAction: ImeAction = ImeAction.Default
) {
    fun copy(
        capitalization: Any? = this.capitalization,
        autoCorrect: Boolean = this.autoCorrect,
        keyboardType: KeyboardType = this.keyboardType,
        imeAction: ImeAction = this.imeAction
    ): KeyboardOptions = KeyboardOptions(capitalization, autoCorrect, keyboardType, imeAction)
}

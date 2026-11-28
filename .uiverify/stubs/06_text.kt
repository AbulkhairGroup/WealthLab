@file:Suppress("unused")
package androidx.compose.ui.text

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontFamily

enum class TextAlign { Left, Right, Center, Justify, Start, End }
enum class TextOverflow { Clip, Ellipsis, Visible }
interface Font
class TextStyle(
    val color: Color = Color(0),
    val fontSize: TextUnit = TextUnit.Unspecified,
    val fontWeight: FontWeight? = null,
    val fontStyle: FontStyle? = null,
    val fontFamily: FontFamily? = null,
    val letterSpacing: TextUnit = TextUnit.Unspecified,
    val textAlign: TextAlign? = null,
    val lineHeight: TextUnit = TextUnit.Unspecified
)
class TextFieldValue(val text: String = "", val selection: TextRange = TextRange(0))
class TextRange(val start: Int, val end: Int = start)
class AnnotatedString(val text: String)
enum class TextDirection { Ltr, Rtl }

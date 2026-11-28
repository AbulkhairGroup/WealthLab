@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.foundation.shape
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Shape
@Suppress("FunctionName") fun RoundedCornerShape(size: androidx.compose.ui.unit.Dp): Shape = object : Shape {}
fun RoundedCornerShape(percent: Int): Shape = object : Shape {}
fun RoundedCornerShape(topStart: Int = 0, topEnd: Int = 0, bottomEnd: Int = 0, bottomStart: Int = 0): Shape = object : Shape {}
fun CircleShape(): Shape = object : Shape {}

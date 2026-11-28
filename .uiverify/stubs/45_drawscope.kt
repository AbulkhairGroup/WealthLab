@file:Suppress("unused", "UNUSED_PARAMETER")
package androidx.compose.ui.graphics.drawscope

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect

abstract class DrawScope {
    abstract val size: Size

    fun drawArc(
        color: Color,
        startAngle: Float,
        sweepAngle: Float,
        useCenter: Boolean,
        topLeft: Offset = Offset.Zero,
        size: Size = this.size,
        style: DrawStyle = Fill
    ) {}

    fun drawLine(
        color: Color,
        start: Offset,
        end: Offset,
        strokeWidth: Float = 0f,
        cap: StrokeCap = StrokeCap.Butt,
        pathEffect: PathEffect? = null
    ) {}

    fun drawCircle(
        color: Color,
        radius: Float = this.size.minDimension / 2f,
        center: Offset = Offset.Zero,
        style: DrawStyle = Fill
    ) {}

    fun drawPath(path: Path, color: Color, style: DrawStyle = Fill, alpha: Float = 1f) {}

    fun drawRoundRect(
        color: Color,
        topLeft: Offset = Offset.Zero,
        size: Size = this.size,
        cornerRadius: Float = 0f,
        style: DrawStyle = Fill
    ) {}

    fun drawRoundRect(
        color: Color,
        topLeft: Offset = Offset.Zero,
        size: Size = this.size,
        cornerRadius: androidx.compose.ui.geometry.CornerRadius = androidx.compose.ui.geometry.CornerRadius(0f),
        style: DrawStyle = Fill
    ) {}

    fun drawRect(color: Color, topLeft: Offset = Offset.Zero, size: Size = this.size, style: DrawStyle = Fill) {}
}

/** DrawStyle family: Fill is the default, Stroke outlines. */
interface DrawStyle
object Fill : DrawStyle
data class Stroke(val width: Float = 0f, val cap: StrokeCap = StrokeCap.Butt) : DrawStyle

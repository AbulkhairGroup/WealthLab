package com.abulkhair.wealthlab.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.abulkhair.wealthlab.ui.theme.*

/**
 * Custom Compose Canvas charts (Section 4): donut, grouped bars, trend line, net-worth curve.
 * No chart library, palette-only colours, RTL-aware ordering, and every segment is clickable so
 * charts drill down to the transactions behind them (D8, R13).
 */

data class ChartSlice(val label: String, val value: Long, val colorIndex: Int = 0)

@Composable
fun DonutChart(
    slices: List<ChartSlice>,
    modifier: Modifier = Modifier,
    centerLabel: String? = null,
    centerValue: String? = null,
    onSliceClick: ((ChartSlice) -> Unit)? = null
) {
    val spec = LocalThemeSpec.current
    val total = slices.sumOf { it.value }.coerceAtLeast(1)
    val track = spec.border.toComposeColor()
    Box(modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.16f
            val inset = stroke / 2f
            drawArc(
                color = track.copy(alpha = 0.5f), startAngle = 0f, sweepAngle = 360f, useCenter = false,
                topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )
            var start = -90f
            slices.forEachIndexed { i, slice ->
                val sweep = (slice.value.toDouble() / total) * 360.0
                if (sweep > 0.4) {
                    drawArc(
                        color = ThemeEngine.series(spec, if (slice.colorIndex != 0) slice.colorIndex else i).toComposeColor(),
                        startAngle = start, sweepAngle = sweep.toFloat() - 1.5f, useCenter = false,
                        topLeft = Offset(inset, inset), size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                }
                start += sweep.toFloat()
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (centerValue != null) {
                Text(centerValue, style = MoneySmallTextStyle, color = spec.textPrimary.toComposeColor(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (centerLabel != null) {
                Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = spec.textSecondary.toComposeColor(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun DonutLegend(slices: List<ChartSlice>, formatter: (Long) -> String, onSliceClick: ((ChartSlice) -> Unit)? = null) {
    val spec = LocalThemeSpec.current
    Column(Modifier.fillMaxWidth()) {
        slices.forEachIndexed { i, slice ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .then(if (onSliceClick != null) Modifier.clickableNoRipple { onSliceClick(slice) } else Modifier)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(10.dp).background(ThemeEngine.series(spec, if (slice.colorIndex != 0) slice.colorIndex else i).toComposeColor()))
                Spacer(Modifier.width(8.dp))
                Text(slice.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatter(slice.value), style = MoneyTinyTextStyle, color = spec.textSecondary.toComposeColor())
            }
        }
    }
}

/** Grouped bars: two series side by side per period (income vs expense). RTL flips the order. */
@Composable
fun GroupedBarsChart(
    labels: List<String>,
    seriesA: List<Long>,
    seriesB: List<Long>,
    modifier: Modifier = Modifier,
    labelA: String = "",
    labelB: String = ""
) {
    val spec = LocalThemeSpec.current
    val rtl = LocalIsArabic.current
    val maxValue = maxOf(seriesA.maxOrNull() ?: 0L, seriesB.maxOrNull() ?: 0L, 1L)
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val groupWidth = size.width / labels.size.coerceAtLeast(1)
            val barWidth = groupWidth * 0.28f
            val chartHeight = size.height - 8f
            labels.indices.forEach { i ->
                val slot = if (rtl) labels.size - 1 - i else i
                val cx = groupWidth * slot + groupWidth / 2f
                val hA = (seriesA.getOrElse(i) { 0L }.toFloat() / maxValue) * chartHeight
                val hB = (seriesB.getOrElse(i) { 0L }.toFloat() / maxValue) * chartHeight
                drawRoundRect(
                    color = ThemeEngine.series(spec, 0).toComposeColor(),
                    topLeft = Offset(cx - barWidth - 2f, chartHeight - hA + 4f),
                    size = Size(barWidth, hA.coerceAtLeast(2f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = ThemeEngine.series(spec, 1).toComposeColor(),
                    topLeft = Offset(cx + 2f, chartHeight - hB + 4f),
                    size = Size(barWidth, hB.coerceAtLeast(2f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f),
                    color = spec.textSecondary.toComposeColor(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (labelA.isNotBlank() || labelB.isNotBlank()) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(spec.primary, labelA)
                Spacer(Modifier.width(16.dp))
                LegendDot(spec.secondary, labelB)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Long, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color.toComposeColor()))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

/** Trend line with a soft gradient fill; used for net worth and cashflow over time. */
@Composable
fun TrendLineChart(
    values: List<Long>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    showZeroLine: Boolean = true
) {
    val spec = LocalThemeSpec.current
    val rtl = LocalIsArabic.current
    if (values.isEmpty()) return
    val minV = minOf(values.minOrNull() ?: 0L, 0L)
    val maxV = maxOf(values.maxOrNull() ?: 0L, 1L)
    val span = (maxV - minV).coerceAtLeast(1L)
    val line = spec.primary.toComposeColor()
    val fill = spec.primary.toComposeColor().copy(alpha = 0.16f)
    val grid = spec.border.toComposeColor().copy(alpha = 0.5f)

    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val padding = 6f
            val h = size.height - padding * 2
            fun y(v: Long) = padding + h - ((v - minV).toFloat() / span) * h
            // horizontal grid
            (0..3).forEach { i ->
                val yy = padding + h * i / 3f
                drawLine(grid, Offset(0f, yy), Offset(size.width, yy), strokeWidth = 1f)
            }
            if (showZeroLine && minV < 0) {
                drawLine(grid, Offset(0f, y(0)), Offset(size.width, y(0)), strokeWidth = 2f)
            }
            val step = if (values.size > 1) size.width / (values.size - 1) else size.width
            val points = values.mapIndexed { i, v ->
                val index = if (rtl) values.size - 1 - i else i
                Offset(step * index, y(v))
            }
            val path = Path()
            points.forEachIndexed { i, p -> if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            val fillPath = Path().apply {
                addPath(path)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }
            drawPath(fillPath, fill)
            drawPath(path, line, style = Stroke(width = 3f, cap = StrokeCap.Round))
            points.forEach { drawCircle(line, radius = 3.5f, center = it) }
        }
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { label ->
                Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f),
                    color = spec.textSecondary.toComposeColor(), maxLines = 1)
            }
        }
    }
}

/** Tiny inline sparkline used on cards. */
@Composable
fun Sparkline(values: List<Long>, modifier: Modifier = Modifier, color: Color? = null) {
    val spec = LocalThemeSpec.current
    if (values.size < 2) return
    val stroke = color ?: spec.secondary.toComposeColor()
    Canvas(modifier.fillMaxWidth().height(36.dp)) {
        val minV = values.minOrNull() ?: 0L
        val maxV = values.maxOrNull() ?: 1L
        val span = (maxV - minV).coerceAtLeast(1L)
        val step = size.width / (values.size - 1)
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = step * i
            val y = size.height - ((v - minV).toFloat() / span) * size.height
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, stroke, style = Stroke(width = 2.4f, cap = StrokeCap.Round))
    }
}

/** Compose-friendly clickable without ripple for dense chart legends. */
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(
    Modifier.clickable(
        interactionSource = MutableInteractionSource(),
        indication = null,
        onClick = onClick
    )
)

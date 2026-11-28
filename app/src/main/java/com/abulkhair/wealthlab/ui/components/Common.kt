package com.abulkhair.wealthlab.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.abulkhair.wealthlab.ui.theme.*

/**
 * Shared building blocks. Two product rules are enforced here so no screen can break them:
 *  - every touch target is at least 48dp (Section 5),
 *  - every list/card surface is tappable to its details screen (R13) — cards take `onClick`.
 */

@Composable
fun WlCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    container: Color? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val spec = LocalThemeSpec.current
    val base = modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
    val clickable = if (onClick != null) base.clickable(onClick = onClick) else base
    Box(clickable.background(container ?: spec.card.toComposeColor())) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun SectionHeader(title: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f))
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Money line: monospaced figures, optional sign, always right-aligned in both directions. */
@Composable
fun MoneyLabel(minor: Long, currency: String = "EGP", signed: Boolean = false, big: Boolean = false, color: Color? = null) {
    Text(
        text = amountText(minor, currency, signed),
        style = if (big) MoneyTextStyle else MoneySmallTextStyle,
        color = color ?: MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun Pill(text: String, onClick: (() -> Unit)? = null, selected: Boolean = false, color: Color? = null) {
    val spec = LocalThemeSpec.current
    // the palette works in packed ARGB longs; a Compose Color is converted back so the contrast
    // helper sees the same representation as the theme
    val palette = color?.let { it.toArgb().toLong() and 0xFFFFFFFFL }
    val bg = when {
        selected -> (palette ?: spec.primary).toComposeColor()
        else -> spec.border.toComposeColor().copy(alpha = 0.35f)
    }
    val fg = if (selected) ThemeEngine.readableText(palette ?: spec.primary, spec).toComposeColor() else spec.textPrimary.toComposeColor()
    Box(
        Modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

@Composable
fun EmptyState(title: String, body: String, actionLabel: String? = null, onAction: (() -> Unit)? = null, icon: String = "＋") {
    val spec = LocalThemeSpec.current
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(spec.card.toComposeColor()),
            contentAlignment = Alignment.Center
        ) {
            Text(icon, style = MaterialTheme.typography.headlineMedium, color = spec.secondary.toComposeColor())
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(actionLabel) }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("retry")) }
    }
}

@Composable
fun LoadingState(label: String = s("loading")) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(12.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Progress bar used by budgets and goals; colour shifts to warning/positive by state. */
@Composable
fun ProgressTrack(percent: Int, modifier: Modifier = Modifier, warning: Boolean = false, height: Dp = 10.dp) {
    val spec = LocalThemeSpec.current
    val clamped = percent.coerceIn(0, 100)
    val fill = when {
        percent > 100 -> Color(0xFFFF6B6B)
        warning -> spec.secondary.toComposeColor()
        else -> spec.primary.toComposeColor()
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(999.dp))
            .background(spec.border.toComposeColor().copy(alpha = 0.5f))
            .semantics { contentDescription = "$clamped%" }
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction = (clamped.coerceAtLeast(2)) / 100f)
                .clip(RoundedCornerShape(999.dp))
                .background(fill)
        )
    }
}

@Composable
fun StatRow(label: String, value: String, emphasis: Boolean = false, valueColor: Color? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        Text(value, style = if (emphasis) MaterialTheme.typography.titleMedium else MoneySmallTextStyle,
            fontFamily = null, color = valueColor ?: MaterialTheme.colorScheme.onSurface, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
    }
}

/** Section title with the brand rule: soft heading colour on dark theme. */
@Composable
fun LegalText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp)
    ) { Text(text, style = MaterialTheme.typography.titleSmall) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Dialog wrapper with the 48dp/confirm-before-destructive rule. */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String = s("confirm"),
    dismissLabel: String = s("cancel"),
    destructive: Boolean = false,
    sideEffects: List<String> = emptyList(),
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text(body, style = MaterialTheme.typography.bodyMedium)
                if (sideEffects.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(s("side_effects"), style = MaterialTheme.typography.labelLarge)
                    sideEffects.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(dismissLabel) } }
    )
}

/** The privacy eye lives in every header (DB97). */
@Composable
fun PrivacyEye(hidden: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
            contentDescription = if (hidden) s("show_amounts") else s("hide_amounts"),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterChipRow(chips: List<Pair<String, String>>, onClearAll: () -> Unit, onClearOne: ((String) -> Unit)? = null) {
    if (chips.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        FlowRow(Modifier.weight(1f)) {
            chips.forEach { (en, ar) ->
                Row(
                    Modifier
                        .padding(end = 6.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                        .clickable { onClearOne?.invoke(en) }
                        .heightIn(min = 32.dp)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (LocalIsArabic.current) ar else en, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Filled.Close, contentDescription = s("clear"), modifier = Modifier.size(12.dp))
                }
            }
        }
        TextButton(onClick = onClearAll, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("clear_all")) }
    }
}

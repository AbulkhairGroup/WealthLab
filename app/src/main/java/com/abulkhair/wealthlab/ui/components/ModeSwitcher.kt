package com.abulkhair.wealthlab.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.abulkhair.wealthlab.domain.modes.InterfaceMode
import com.abulkhair.wealthlab.domain.modes.InterfaceModes
import com.abulkhair.wealthlab.domain.modes.InterfacePolicy
import com.abulkhair.wealthlab.ui.theme.s

/**
 * M27 — the mode picker, used in Settings, in the home overflow and in onboarding.
 *
 * It is a pure control: the caller decides what happens on selection, and the change is a
 * presentation preference (one small string), never a data migration.
 *
 * [compact] renders the one-line variant for the home overflow; the settings/onboarding variant
 * shows what each mode changes, including the honest sentence that hidden features keep running.
 */
@Composable
fun ModeSwitcher(
    current: InterfaceMode,
    onSelect: (InterfaceMode) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (compact) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InterfaceMode.entries.forEach { mode ->
                val selected = mode == current
                Box(
                    Modifier.heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        )
                        .clickable { onSelect(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(s("mode_${mode.key}"), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            InterfaceMode.entries.forEach { mode ->
                val selected = mode == current
                WlCard(
                    onClick = { onSelect(mode) },
                    container = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else null
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s("mode_${mode.key}"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (selected) Text("✓", style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    Text(s("mode_${mode.key}_sub"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // what the mode actually changes, so the choice is informed rather than a guess
                    Text(policySummary(InterfacePolicy.forMode(mode)), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mode != InterfaceMode.FULL) {
                        val hidden = InterfaceModes.hiddenButRunning(mode)
                        if (hidden.isNotEmpty()) {
                            Text(s("mode_hidden_running") + ": " + hidden.joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** One-line, bilingual description of the presentation knobs a policy flips. */
private fun policySummary(policy: InterfacePolicy): String = listOfNotNull(
    if (policy.minTouchTargetDp != 48) "${policy.minTouchTargetDp}dp" else null,
    if (policy.advancedFieldsCollapsed) s("mode_summary_collapsed") else s("mode_summary_full_fields"),
    if (policy.quickAddAlwaysVisible) s("mode_summary_quickadd") else null,
    if (policy.assistantFirstHome) s("mode_summary_assistant_home") else null,
    if (policy.hideUnusedModules) s("mode_summary_hide_unused") else null
).joinToString(" · ")

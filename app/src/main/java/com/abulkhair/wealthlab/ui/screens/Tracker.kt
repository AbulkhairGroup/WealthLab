package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.tracker.ActorKind
import com.abulkhair.wealthlab.domain.tracker.AuditEvent
import com.abulkhair.wealthlab.domain.tracker.TrackerFilter
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M26 — the global Tracker feed.
 *
 * Append-only by construction: this screen only ever reads. There is no edit, no delete and no
 * "clear history" control anywhere in the UI, because the DAO has no such path either.
 *
 * Filters follow M24's vocabulary (module, action, actor, date) and each entry shows the acting user,
 * the module + record, the action, and the changed fields with before → after.
 */
@Composable
fun TrackerScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var module by remember { mutableStateOf<String?>(null) }
    var actor by remember { mutableStateOf<ActorKind?>(null) }
    var text by remember { mutableStateOf("") }
    var lastWeekOnly by remember { mutableStateOf(false) }

    val filter = remember(module, actor, text, lastWeekOnly) {
        TrackerFilter(
            modules = module?.let { setOf(it) } ?: emptySet(),
            actors = actor?.let { setOf(it) } ?: emptySet(),
            text = text,
            fromMillis = if (lastWeekOnly) System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 else null
        )
    }
    val feed = remember(filter, state.transactions, state.debts, state.assets, state.goals, state.budgets) {
        vm.trackerFeed(filter)
    }

    SubScreen("tracker", nav) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                LegalText(s("tracker_sub"))
                Spacer(Modifier.height(8.dp))
                FilledField(text, { text = it }, s("search"), supporting = s("tracker_search_sub"))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    Pill(s("all"), selected = module == null, onClick = { module = null })
                    Spacer(Modifier.width(6.dp))
                    com.abulkhair.wealthlab.domain.tracker.AuditModule.entries.forEach { m ->
                        Pill(m.key.replace('_', ' '), selected = module == m.key,
                            onClick = { module = if (module == m.key) null else m.key })
                        Spacer(Modifier.width(6.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    ActorKind.entries.forEach { a ->
                        Pill(actorKey(a), selected = actor == a, onClick = { actor = if (actor == a) null else a })
                        Spacer(Modifier.width(6.dp))
                    }
                    Pill(s("last_7_days"), selected = lastWeekOnly, onClick = { lastWeekOnly = !lastWeekOnly })
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    composeDigits(feed.events.size.toString()) + " " + s("events"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            if (feed.events.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp)) {
                    EmptyState(s("tracker_empty"), s("tracker_empty_sub"), icon = "≡")
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(feed.events, key = { it.id }) { e -> TrackerRow(e, state, nav) }
                }
            }
        }
    }
}

@Composable
private fun TrackerRow(event: AuditEvent, state: AppViewModel.UiState, nav: NavHostController) {
    WlCard(onClick = { routeFor(event)?.let { nav.navigate(it) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                event.action.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = when (event.action) {
                    "delete" -> MaterialTheme.colorScheme.error
                    "create" -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.width(8.dp))
            Text(
                event.module.replace('_', ' '),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f), maxLines = 1
            )
            Text(
                WlTime.formatDateTime(event.createdAt, state.arabic, state.prefs.easternDigits),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Row {
            LegalText(actorKey(event.actorKind))
            if (event.userId != 0L) {
                val user = state.users.firstOrNull { it.id == event.userId }
                LegalText(" · " + (user?.name ?: composeDigits(event.userId.toString())))
            }
            LegalText(" · #" + composeDigits(event.recordId.toString()))
        }
        // before → after for every changed field: the trail must be readable, not a black box
        event.changes.take(6).forEach { c ->
            Text(
                c.field + ": " + (c.before ?: "—") + " → " + (c.after ?: "—"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (event.note.isNotBlank()) LegalText(event.note)
    }
}

/** Tapping a feed entry opens the record it belongs to (R13's link matrix). */
private fun routeFor(event: AuditEvent): String? = when (event.module) {
    "transaction" -> "transaction/${event.recordId}"
    "debt" -> "debt/${event.recordId}"
    "asset" -> "asset/${event.recordId}"
    "goal" -> "goal/${event.recordId}"
    "budget" -> "budget/${event.recordId}"
    "project" -> "project/${event.recordId}"
    "gameya" -> "gameya/${event.recordId}"
    "note" -> "notes"
    "export_schedule" -> "exports"
    else -> null
}

private fun actorKey(actor: ActorKind): String = when (actor) {
    ActorKind.USER -> s("actor_user")
    ActorKind.ASSISTANT -> s("actor_assistant")
    ActorKind.SYSTEM -> s("actor_system")
}

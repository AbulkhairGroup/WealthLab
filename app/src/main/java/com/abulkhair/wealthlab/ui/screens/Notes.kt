package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.model.Id
import com.abulkhair.wealthlab.domain.model.LinkedType
import com.abulkhair.wealthlab.domain.model.NO_ID
import com.abulkhair.wealthlab.domain.model.Note
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M9/M20 — notes: a first-class object type that can be attached to any record (Note is itself a
 * [LinkedType], so it joins the link matrix instead of being a dead end).
 *
 * Deleting a note is a data change like any other, so it goes through the store (and the engine's
 * trail when the write comes from the assistant path).
 */
@Composable
fun NotesScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var notes by remember { mutableStateOf(vm.notes()) }
    var editing by remember { mutableStateOf<Note?>(null) }

    SubScreen("notes", nav, floatingAction = {
        ExtendedFloatingActionButton(
            onClick = { editing = Note(profileId = state.prefs.activeProfileId, title = "") },
            text = { Text(s("new_note")) }
        )
    }) { pad ->
        if (notes.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(24.dp)) {
                EmptyState(s("no_notes"), s("no_notes_sub"), s("new_note"), { editing = Note(profileId = state.prefs.activeProfileId, title = "") }, icon = "▤")
            }
        } else {
            LazyColumn(
                Modifier.padding(pad).fillMaxSize(),
                contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(notes, key = { it.id }) { n ->
                    WlCard(onClick = { editing = n }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(n.title.ifBlank { s("note") }, style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            if (n.isLinked) {
                                Text(
                                    (n.linkedType?.name ?: "").lowercase() + " #" + composeDigits((n.linkedId ?: 0).toString()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (n.body.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(n.body, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                        }
                        Spacer(Modifier.height(4.dp))
                        LegalText(WlTime.formatDateTime(if (n.updatedAt > 0L) n.updatedAt else n.createdAt, state.arabic, state.prefs.easternDigits))
                    }
                }
            }
        }
    }

    val draft = editing
    if (draft != null) {
        var title by remember(draft.id) { mutableStateOf(draft.title) }
        var body by remember(draft.id) { mutableStateOf(draft.body) }
        var linkType by remember(draft.id) { mutableStateOf(draft.linkedType) }
        var linkId by remember(draft.id) { mutableStateOf(draft.linkedId?.let { it.toString() } ?: "") }

        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (draft.id == NO_ID) s("new_note") else s("edit_note")) },
            text = {
                Column {
                    FilledField(title, { title = it }, s("title"))
                    Spacer(Modifier.height(8.dp))
                    FilledField(body, { body = it }, s("body"), singleLine = false)
                    Spacer(Modifier.height(8.dp))
                    PickerField(
                        label = s("attach_to"),
                        options = listOf<Pair<LinkedType?, String>>(null to s("none")) +
                            LinkedType.entries.map { it to it.name.lowercase() },
                        selected = linkType,
                        onSelect = { linkType = it }
                    )
                    if (linkType != null) {
                        Spacer(Modifier.height(8.dp))
                        FilledField(linkId, { linkId = it.filter { c -> c.isDigit() } }, s("record_id"),
                            keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val note = draft.copy(
                        title = title.ifBlank { s("note") },
                        body = body,
                        linkedType = linkType,
                        linkedId = linkId.toLongOrNull()
                    )
                    vm.saveNote(note)
                    notes = vm.notes()
                    editing = null
                }) { Text(s("save")) }
            },
            dismissButton = {
                Row {
                    if (draft.id != NO_ID) {
                        TextButton(onClick = { vm.deleteNote(draft.id); notes = vm.notes(); editing = null }) {
                            Text(s("delete"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { editing = null }) { Text(s("cancel")) }
                }
            }
        )
    }
}

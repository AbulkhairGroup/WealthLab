package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.export.*
import com.abulkhair.wealthlab.domain.model.NO_ID
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M30 — scheduled local exports.
 *
 * Every sentence the prompt demands is on this screen, not in a manual:
 *  - a restorable encrypted backup vs. a readable export, with «للقراءة مش للاسترجاع» next to the
 *    readable kinds,
 *  - the Doze warning (periodic work can run late) shown before a schedule is saved,
 *  - the estimated file size,
 *  - an optional exact-alarms toggle that says it costs battery and defaults to OFF.
 */
@Composable
fun ScheduledExportsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf<ExportSchedule?>(null) }
    var schedules by remember { mutableStateOf(vm.exportSchedules()) }

    SubScreen("exports", nav, floatingAction = {
        ExtendedFloatingActionButton(
            onClick = {
                editing = ExportSchedule(
                    profileId = state.prefs.activeProfileId,
                    kind = ExportKind.BACKUP,
                    frequency = ExportFrequency.DAILY,
                    folderUri = state.prefs.autoBackupFolderUri,
                    keepCount = ExportScheduler.DEFAULT_KEEP,
                    encrypt = true
                )
            },
            text = { Text(s("new_schedule")) }
        )
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LegalText(s("exports_sub"))
            WlCard {
                // the two kinds are never conflated
                Text(s("export_kind_backup"), style = MaterialTheme.typography.titleSmall)
                LegalText(s("export_kind_backup_sub"))
                Spacer(Modifier.height(8.dp))
                Text(s("export_kind_readable"), style = MaterialTheme.typography.titleSmall)
                LegalText(s("export_kind_readable_sub"))
            }

            if (schedules.isEmpty()) {
                WlCard { EmptyState(s("no_schedules"), s("no_schedules_sub"), icon = "⇩") }
            }

            schedules.forEach { sc ->
                WlCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                sc.name.ifBlank { s("export_kind_" + sc.kind.key) },
                                style = MaterialTheme.typography.titleSmall
                            )
                            LegalText(
                                s("freq_" + sc.frequency.key) + " · " +
                                    (if (sc.isRestorable) s("restorable") else s("readable_only"))
                            )
                        }
                        Switch(checked = sc.active, onCheckedChange = { on ->
                            val updated = sc.copy(active = on)
                            vm.saveExportSchedule(updated); schedules = schedules.map { if (it.id == sc.id) updated else it }
                        })
                    }
                    Spacer(Modifier.height(6.dp))
                    LegalText(
                        s("next_run") + ": " +
                            (if (sc.nextRunMillis == 0L) "—" else WlTime.formatDateTime(sc.nextRunMillis, state.arabic, state.prefs.easternDigits))
                    )
                    sc.lastRunMillis?.let { LegalText(s("last_run") + ": " + WlTime.formatDateTime(it, state.arabic, state.prefs.easternDigits)) }
                    if (sc.folderUri.isBlank()) LegalText(s("folder_not_set"))
                    Spacer(Modifier.height(8.dp))
                    Row {
                        TextButton(onClick = { vm.runExportNow(sc) }) { Text(s("run_now")) }
                        TextButton(onClick = { editing = sc }) { Text(s("edit")) }
                        TextButton(onClick = { vm.deleteExportSchedule(sc.id); schedules = schedules.filterNot { it.id == sc.id } }) {
                            Text(s("delete"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val draft = editing
    if (draft != null) {
        ScheduleEditor(vm, state, draft, onDismiss = { editing = null }, onSaved = { saved ->
            schedules = vm.exportSchedules()
            editing = null
        })
    }
}

@Composable
private fun ScheduleEditor(
    vm: AppViewModel,
    state: AppViewModel.UiState,
    initial: ExportSchedule,
    onDismiss: () -> Unit,
    onSaved: (ExportSchedule) -> Unit
) {
    var kind by remember { mutableStateOf(initial.kind) }
    var frequency by remember { mutableStateOf(initial.frequency) }
    var period by remember { mutableStateOf(initial.period) }
    var keep by remember { mutableStateOf(initial.keepCount.toString()) }
    var encrypt by remember { mutableStateOf(initial.encrypt) }
    var exact by remember { mutableStateOf(initial.exactAlarms) }
    var acknowledged by remember { mutableStateOf(initial.plaintextWarningAcknowledged) }
    var name by remember { mutableStateOf(initial.name) }

    val engine = remember { ExportScheduler(object : ExportWriter {
        override fun write(folderUri: String, fileName: String, bytes: ByteArray): Long = bytes.size.toLong()
        override fun list(folderUri: String): List<String> = emptyList()
        override fun delete(folderUri: String, fileName: String) {}
    }) }
    val estimate = remember(kind) {
        engine.estimateBytes(state.activeProfile?.name ?: "profile", kind, state.transactions.size, state.assets.size)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == NO_ID) s("new_schedule") else s("edit_schedule")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledField(name, { name = it }, s("name_optional"))
                Text(s("export_kind"), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(s("export_kind"), ExportKind.entries.map { it.key to s("export_kind_${it.key}") }, kind.key) { key ->
                    kind = ExportKind.ofKey(key)
                }
                // readable kinds carry the "not restorable" sentence every time they are chosen
                if (kind.readableOnly) {
                    Text(s("readable_only"), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error)
                }
                Text(s("frequency"), style = MaterialTheme.typography.labelLarge)
                ChoiceRow(s("frequency"), ExportFrequency.entries.map { it.key to s("freq_${it.key}") }, frequency.key) { key ->
                    frequency = ExportFrequency.ofKey(key)
                }
                if (kind.readableOnly) {
                    Text(s("period"), style = MaterialTheme.typography.labelLarge)
                    ChoiceRow(s("period"), ExportPeriod.entries.map { it.key to s("period_${it.key}") }, period.key) { key ->
                        period = ExportPeriod.entries.firstOrNull { it.key == key } ?: period
                    }
                }
                FilledField(keep, { keep = it.filter { c -> c.isDigit() } }, s("keep_last_n"),
                    supporting = s("keep_last_n_sub"))
                ToggleRow(s("encrypt_exports"), s("encrypt_exports_sub"), encrypt) { encrypt = it }
                if (!encrypt && kind.readableOnly && !acknowledged) {
                    // sensitivity warning: shown once per schedule, acknowledgement is stored
                    LegalText(s("plaintext_warning"))
                    TextButton(onClick = { acknowledged = true }) { Text(s("i_understand")) }
                }
                HorizontalDivider()
                ToggleRow(s("exact_alarms"), s("exact_alarms_sub"), exact) { exact = it }
                if (exact) {
                    LegalText(s("exact_alarms_battery"))
                    LegalText(s("exact_alarms_permission"))
                }
                // Doze warning is always visible: the app never promises a sharp time
                LegalText(s("export_doze_disclaimer"))
                LegalText(s("estimated_size") + ": " + humanBytes(estimate))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val saved = initial.copy(
                    kind = kind, frequency = frequency, period = period,
                    keepCount = keep.toIntOrNull()?.coerceAtLeast(1) ?: ExportScheduler.DEFAULT_KEEP,
                    encrypt = encrypt, exactAlarms = exact, name = name,
                    plaintextWarningAcknowledged = acknowledged,
                    nextRunMillis = engine.nextRunAfter(initial.copy(frequency = frequency, kind = kind, period = period))
                )
                vm.saveExportSchedule(saved)
                onSaved(saved)
            }) { Text(s("save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s("cancel")) } }
    )
}

/** Bytes as the user thinks of them; exact for small files, one decimal for large ones. */
private fun humanBytes(bytes: Long): String = when {
    bytes < 1024 -> composeDigits("$bytes") + " B"
    bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f", bytes / 1024.0).let { composeDigits(it) } + " KB"
    else -> String.format(java.util.Locale.US, "%.1f", bytes / (1024.0 * 1024.0)).let { composeDigits(it) } + " MB"
}

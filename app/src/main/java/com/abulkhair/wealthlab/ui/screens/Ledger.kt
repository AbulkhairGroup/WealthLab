package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.clickable as foundationClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.domain.model.TxType
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M3 Ledger: the full transaction list with a filter bar (M24) and a live totals strip over the
 * filtered set only. Grouped by day, newest first, and every row drills into details (R13).
 */
@Composable
fun LedgerScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var search by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf(false) }
    val filtered = remember(state.filter, state.transactions, pending) { vm.filteredTransactions() }
    val chips = remember(state.filter) { vm.filterChips() }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate("tx/new") },
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            ) { Icon(Icons.Filled.Add, contentDescription = s("add_transaction")) }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { SectionHeader(s("nav_ledger"), s("filters")) { nav.navigate("filters") } }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text(s("search_ledger")) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { nav.navigate("filters") }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Filled.Tune, contentDescription = s("filters"))
                        }
                    }
                )
            }

            item {
                FilterChipRow(chips, onClearAll = { vm.clearFilter() }) { }
            }

            item {
                // live totals over exactly the filtered rows (M24)
                WlCard(container = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(s("filtered_total"), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(amountText(filtered.totalMinor, state.prefs.baseCurrency), style = MoneySmallTextStyle)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(s("filtered_count"), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(composeDigits(filtered.count.toString()), style = MoneySmallTextStyle)
                        }
                    }
                    if (filtered.byType.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            filtered.byType.entries.joinToString(" · ") { (k, v) -> s(typeKey(k)) + " " + amountText(v, state.prefs.baseCurrency) },
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val rows = filtered.items.filter { t ->
                search.isBlank() || t.note.contains(search, true) ||
                    (state.categories.firstOrNull { it.id == t.categoryId }?.let { c ->
                        c.name.contains(search, true) || (c.nameAr ?: "").contains(search, true)
                    } == true)
            }
            if (rows.isEmpty()) {
                item {
                    EmptyState(
                        s("empty_generic_title"),
                        if (chips.isEmpty()) s("add_first_transaction") else s("no_filter_matches"),
                        s("add_transaction"), { nav.navigate("tx/new") }
                    )
                }
            } else {
                val grouped = rows.groupBy { com.abulkhair.wealthlab.core.time.WlTime.toLocalDate(it.dateMillis).toString() }
                grouped.forEach { (day, dayRows) ->
                    item(key = "h-$day") {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text(dateText(dayRows.first().dateMillis), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(amountText(dayRows.sumOf { if (it.type.isOutflow) -it.amountMinor else it.amountMinor }, state.prefs.baseCurrency, signed = true),
                                style = MoneyTinyTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    items(dayRows, key = { it.id }) { t -> TransactionRow(vm, state, t, nav) }
                }
            }
        }
    }
}

/**
 * M24 filter surface. Fields come from FilterEngine so the UI can never offer a filter the engine
 * cannot honour; chips are tap-to-toggle and the result count updates live.
 */
@Composable
fun FilterScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var saveName by remember { mutableStateOf("") }
    var showSave by remember { mutableStateOf(false) }
    val preview = remember(state.filter) { vm.filteredTransactions() }

    SubScreen("filters", nav) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WlCard {
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(s("filtered_total"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(amountText(preview.totalMinor, state.prefs.baseCurrency), style = MoneySmallTextStyle)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(s("filtered_count"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(composeDigits(preview.count.toString()), style = MoneySmallTextStyle)
                    }
                }
            }
            vm.filterEngineFields().forEach { field ->
                val elements = remember(field, state.filter) { vm.filterElements(field) }
                if (elements.isNotEmpty()) {
                    WlCard {
                        Text(fieldLabel(field), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(8.dp))
                        // FlowRow of chips: 48dp tall, tap toggles, multi-select within a field (OR)
                        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            elements.take(30).forEach { el ->
                                Pill(
                                    if (state.arabic) el.labelAr else el.labelEn,
                                    selected = state.filter.isSelected(field, el.value),
                                    onClick = { vm.toggleFilterValue(field, el.value) }
                                )
                            }
                        }
                    }
                }
            }
            Row {
                SecondaryButton(s("clear_all"), onClick = { vm.clearFilter() }, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                PrimaryButton(s("save_filter"), onClick = { showSave = true }, modifier = Modifier.weight(1f))
            }
            if (state.savedFilters.isNotEmpty()) {
                WlCard {
                    Text(s("saved_filters"), style = MaterialTheme.typography.labelLarge)
                    state.savedFilters.forEach { preset ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).foundationClickable { vm.applySavedFilter(preset) }
                            .padding(horizontal = 4.dp)) {
                            Text(preset.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (showSave) {
        var name by remember { mutableStateOf(saveName) }
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text(s("save_filter")) },
            text = { FilledField(name, { name = it }, s("filter_name")) },
            confirmButton = {
                TextButton(onClick = { vm.saveCurrentFilter(name.ifBlank { "Filter" }); showSave = false }) { Text(s("save")) }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text(s("cancel")) } }
        )
    }
}

@Composable
fun fieldLabel(field: String): String = when (field) {
    "type" -> s("field_type")
    "category" -> s("field_category")
    "subcategory" -> s("field_subcategory")
    "tag" -> s("field_tag")
    "account" -> s("field_account")
    "project" -> s("field_project")
    "goal" -> s("field_goal")
    "debt" -> s("field_debt")
    "asset" -> s("field_asset")
    "amount" -> s("field_amount")
    "currency" -> s("field_currency")
    "date" -> s("field_date")
    "note" -> s("field_note")
    "hasReceipt" -> s("field_receipt")
    "recurring" -> s("field_recurring")
    else -> field
}

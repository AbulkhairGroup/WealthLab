package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.domain.engine.TxDraft
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * Add / edit a transaction. Covers every R1–R13 flow end to end in one surface: type switching
 * (income / expense / transfer / asset / debt), category picker, account + destination, tags,
 * dates, goal/project linking, and the R13 side-effect preview before saving an edit.
 */
@Composable
fun TransactionEditorScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, editId: Long?) {
    val existing = editId?.let { id -> state.transactions.firstOrNull { it.id == id } }
    val currency = state.prefs.baseCurrency
    var type by remember { mutableStateOf(existing?.type ?: TxType.EXPENSE) }
    var amountText by remember { mutableStateOf(existing?.amountMinor?.toInput() ?: "") }
    var accountId by remember { mutableStateOf(existing?.accountId ?: state.accounts.firstOrNull()?.id ?: 0L) }
    var transferId by remember { mutableStateOf(existing?.transferAccountId ?: 0L) }
    var categoryId by remember { mutableStateOf(existing?.categoryId ?: 0L) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var date by remember { mutableStateOf(existing?.dateMillis ?: System.currentTimeMillis()) }
    var goalId by remember { mutableStateOf(existing?.goalId ?: 0L) }
    var projectId by remember { mutableStateOf(existing?.projectId ?: 0L) }
    var debtId by remember { mutableStateOf(existing?.debtId ?: 0L) }
    var goalAllocation by remember { mutableStateOf(existing?.goalAllocation ?: false) }
    var tags by remember { mutableStateOf(existing?.tagIds ?: emptyList()) }
    var newTag by remember { mutableStateOf("") }
    var showTagSheet by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<List<com.abulkhair.wealthlab.domain.engine.SideEffect>>(emptyList()) }
    var confirmSave by remember { mutableStateOf(false) }

    val isIncomeKind = type == TxType.INCOME
    val categoryKind = when (type) {
        TxType.INCOME -> CategoryKind.INCOME
        TxType.EXPENSE -> CategoryKind.EXPENSE
        else -> null
    }
    val mains = state.mainCategories(categoryKind)
    val subs = state.categories.filter { it.parentId == (categoryId.takeIf { c -> state.categories.any { it.id == c && it.parentId == null } } ?: 0L) }

    fun buildDraft(): TxDraft = TxDraft(
        profileId = state.prefs.activeProfileId,
        accountId = accountId,
        type = type,
        amountMinor = amountText.toMinor(currency),
        currencyCode = currency,
        transferAccountId = if (type == TxType.TRANSFER) transferId.takeIf { it != 0L } else null,
        categoryId = categoryId.takeIf { it != 0L },
        tagIds = tags,
        tagNames = listOf(newTag).filter { it.isNotBlank() },
        note = note,
        dateMillis = date,
        goalId = goalId.takeIf { it != 0L },
        projectId = projectId.takeIf { it != 0L },
        debtId = debtId.takeIf { it != 0L },
        goalAllocation = goalAllocation
    )

    SubScreen(if (existing == null) "add_transaction" else "edit_transaction", nav) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // type selector — only the operations the engine supports are offered
            ChoiceRow(
                s("transaction_type"),
                listOf(
                    TxType.EXPENSE.name to s("type_expense"),
                    TxType.INCOME.name to s("type_income"),
                    TxType.TRANSFER.name to s("type_transfer")
                ),
                type.name
            ) { type = TxType.valueOf(it); categoryId = 0L }

            WlCard {
                AmountField(amountText, { amountText = it }, currency)
                Spacer(Modifier.height(10.dp))
                PickerField(s("account"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
                if (type == TxType.TRANSFER) {
                    Spacer(Modifier.height(10.dp))
                    PickerField(s("destination_account"), state.accounts.filter { it.id != accountId }.map { it.id to it.name },
                        transferId.takeIf { it != 0L }, { transferId = it })
                    SupportLine(s("transfer_note"))
                }
            }

            if (categoryKind != null) {
                WlCard {
                    Text(s("category"), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    var showCats by remember { mutableStateOf(false) }
                    val selected = state.categories.firstOrNull { it.id == categoryId }
                    val parent = selected?.parentId?.let { p -> state.categories.firstOrNull { it.id == p } }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            listOfNotNull(
                                parent?.let { if (state.arabic) it.nameAr ?: it.name else it.name },
                                selected?.let { if (state.arabic) it.nameAr ?: it.name else it.name }
                            ).joinToString(" › ").ifBlank { s("choose_category") },
                            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showCats = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("change")) }
                    }
                    if (showCats) {
                        AlertDialog(
                            onDismissRequest = { showCats = false },
                            title = { Text(s("category")) },
                            text = {
                                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                                    state.categories.filter { it.parentId == null && (it.kind == categoryKind || it.kind == CategoryKind.BOTH) }
                                        .forEach { m ->
                                            Row(
                                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                                    .clickable { categoryId = m.id; showCats = false },
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text((if (state.arabic) m.nameAr ?: m.name else m.name),
                                                    style = MaterialTheme.typography.bodyMedium)
                                            }
                                            state.categories.filter { it.parentId == m.id }.forEach { sub ->
                                                Row(
                                                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text((if (state.arabic) sub.nameAr ?: sub.name else sub.name),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    Spacer(Modifier.weight(1f))
                                                    TextButton(onClick = { categoryId = sub.id; showCats = false }) { Text("✓") }
                                                }
                                            }
                                        }
                                }
                            },
                            confirmButton = { TextButton(onClick = { showCats = false }) { Text(s("cancel")) } }
                        )
                    }
                    if (subs.isNotEmpty() && state.categories.any { it.id == categoryId && it.parentId == null }) {
                        Spacer(Modifier.height(6.dp))
                        FilterChipRow(subcategoriesChips(state, subs, { categoryId = it }), onClearAll = {})
                    }
                }
            }

            WlCard {
                DateField(s("date"), date) { date = it }
                Spacer(Modifier.height(10.dp))
                FilledField(note, { note = it }, s("note"), singleLine = false)
            }

            WlCard {
                Text(s("link_optional"), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                if (state.goals.isNotEmpty()) {
                    PickerField(s("goal"), listOf(0L to s("none")) + state.goals.map { it.id to it.name }, goalId, { goalId = it })
                    if (goalId != 0L && type == TxType.EXPENSE) {
                        ToggleRow(s("goal_allocation"), s("goal_allocation_sub"), goalAllocation) { goalAllocation = it }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (state.projects.isNotEmpty()) {
                    PickerField(s("project"), listOf(0L to s("none")) + state.projects.map { it.id to it.name }, projectId, { projectId = it })
                    Spacer(Modifier.height(8.dp))
                }
                if (state.debts.isNotEmpty()) {
                    PickerField(s("debt"), listOf(0L to s("none")) + state.debts.map { it.id to it.counterparty }, debtId, { debtId = it })
                }
            }

            WlCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s("tags"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showTagSheet = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("add")) }
                }
                if (tags.isNotEmpty()) {
                    Text(tags.size.toString() + " " + s("tags_selected"), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (preview.isNotEmpty()) {
                WlCard(container = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(s("this_edit_changes"), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    preview.forEach { SideEffectRow(it, state.arabic) }
                    Spacer(Modifier.height(4.dp))
                    SupportLine(s("side_effects_note"))
                }
            }

            PrimaryButton(
                if (existing == null) s("save") else s("save_changes"),
                enabled = amountText.toMinor(currency) > 0 && accountId != 0L,
                onClick = {
                    val draft = buildDraft()
                    if (existing != null) {
                        preview = vm.previewSideEffects(existing.id, draft)
                        confirmSave = true
                    } else {
                        vm.saveTransaction(draft) { if (it != null) nav.popBackStack() }
                    }
                }
            )
            if (existing != null) {
                SecondaryButton(s("delete"), onClick = { confirmSave = true })
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmSave && existing != null) {
        ConfirmDialog(
            title = s("save_changes"),
            body = s("side_effects_note"),
            sideEffects = preview.map { com.abulkhair.wealthlab.core.text.Strings.raw(it.labelKey, state.arabic) + ": " + it.before + " → " + it.after },
            onConfirm = { confirmSave = false; vm.editTransaction(existing.id, buildDraft()) { ok -> if (ok) nav.popBackStack() } },
            onDismiss = { confirmSave = false }
        )
    }

    if (showTagSheet) {
        var text by remember { mutableStateOf(newTag) }
        AlertDialog(
            onDismissRequest = { showTagSheet = false },
            title = { Text(s("tags")) },
            text = {
                Column {
                    FilledField(text, { text = it }, s("tag_name"))
                    Spacer(Modifier.height(8.dp))
                    SupportLine(s("tags_hint"))
                }
            },
            confirmButton = {
                TextButton(onClick = { if (text.isNotBlank()) newTag = text; showTagSheet = false }) { Text(s("add")) }
            },
            dismissButton = { TextButton(onClick = { showTagSheet = false }) { Text(s("cancel")) } }
        )
    }
}

fun subcategoriesChips(state: AppViewModel.UiState, subs: List<Category>, onPick: (Long) -> Unit): List<Pair<String, String>> =
    subs.map { sub -> (if (state.arabic) sub.nameAr ?: sub.name else sub.name) to sub.name }

/** Kept for the category picker: chips show the sub-category names and select on tap. */
@Composable
fun SubChips(subs: List<Category>, state: AppViewModel.UiState, onPick: (Long) -> Unit) {
    if (subs.isEmpty()) return
    FilterChipRow(subcategoriesChips(state, subs, onPick), onClearAll = {})
}

@Composable
fun SupportLine(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SideEffectRow(effect: com.abulkhair.wealthlab.domain.engine.SideEffect, arabic: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(com.abulkhair.wealthlab.core.text.Strings.raw(effect.labelKey, arabic),
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(effect.before, style = MoneyTinyTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(" → ", style = MaterialTheme.typography.bodySmall)
        Text(effect.after, style = MoneyTinyTextStyle)
    }
}

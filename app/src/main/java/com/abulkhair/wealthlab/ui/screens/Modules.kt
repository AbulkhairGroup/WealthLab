package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*
import java.math.BigDecimal

/**
 * Module screens (M4–M21). Each one is: list of the profile's entities, an add/edit form in a modal
 * sheet, and a drill-down to details. Nothing here calculates money — every figure comes from the
 * engine so rules R1–R13 keep holding after an edit.
 */

// ------------------------------------------------------------------ budgets (M9)

@Composable
fun BudgetsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf<Budget?>(null) }
    val snapshot = state.snapshot
    SubScreen("budgets", nav, floatingAction = { AddFab { editing = Budget(profileId = state.prefs.activeProfileId, categoryId = 0, amountMinor = 0, startDateMillis = System.currentTimeMillis(), currencyCode = state.prefs.baseCurrency) } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LegalText(s("budgets_sub")) }
            if (snapshot == null || snapshot.budgets.isEmpty()) {
                item { EmptyState(s("budgets"), s("budgets_empty"), s("add"), { editing = Budget(profileId = state.prefs.activeProfileId, categoryId = 0, amountMinor = 0, startDateMillis = System.currentTimeMillis()) }) }
            } else {
                items(snapshot.budgets, key = { it.budget.id }) { b ->
                    val cat = state.categories.firstOrNull { it.id == b.budget.categoryId }
                    WlCard(onClick = { editing = b.budget }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(if (state.arabic) cat?.nameAr ?: cat?.name ?: "-" else cat?.name ?: "-",
                                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("${b.percent}%", style = MoneySmallTextStyle,
                                color = if (b.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.height(8.dp))
                        ProgressTrack(b.percent, warning = b.percent >= b.budget.alertAtPercent)
                        Spacer(Modifier.height(6.dp))
                        Row {
                            Text(amountText(b.spentMinor, b.budget.currencyCode), style = MoneyTinyTextStyle)
                            Text(" / " + amountText(b.budget.amountMinor, b.budget.currencyCode), style = MoneyTinyTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (b.over) {
                            Spacer(Modifier.height(4.dp))
                            Text(s("budget_over"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                        }
                        if (b.transactionIds.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(s("tap_to_drill") + " · " + b.transactionIds.size, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
    editing?.let { budget ->
        var amount by remember(budget.id) { mutableStateOf(budget.amountMinor.toInput()) }
        var categoryId by remember(budget.id) { mutableStateOf(budget.categoryId) }
        var period by remember(budget.id) { mutableStateOf(budget.periodKind.name) }
        var alert by remember(budget.id) { mutableStateOf(budget.alertAtPercent.toString()) }
        ModalSheet(onDismiss = { editing = null }, title = s(if (budget.id == NO_ID) "new_budget" else "edit_budget")) {
            AmountField(amount, { amount = it }, state.prefs.baseCurrency)
            Spacer(Modifier.height(10.dp))
            PickerField(s("category"), state.categories.filter { it.parentId == null && it.kind != CategoryKind.INCOME }
                .map { it.id to (if (state.arabic) it.nameAr ?: it.name else it.name) }, categoryId, { categoryId = it })
            ChoiceRow(s("period"), listOf("MONTHLY" to s("period_month"), "CUSTOM" to s("period_custom")), period) { period = it }
            FilledField(alert, { alert = it }, s("alert_at"), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = amount.toMinor(state.prefs.baseCurrency) > 0 && categoryId != 0L, onClick = {
                vm.saveBudget(budget.copy(
                    categoryId = categoryId,
                    amountMinor = amount.toMinor(state.prefs.baseCurrency),
                    periodKind = BudgetPeriod.valueOf(period),
                    alertAtPercent = alert.toIntOrNull() ?: 80
                ))
                editing = null
            })
            if (budget.id != NO_ID) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(s("archive"), onClick = { vm.deleteBudget(budget.id); editing = null })
            }
        }
    }
}

// ------------------------------------------------------------------ goals (M10)

@Composable
fun GoalsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf<Goal?>(null) }
    var allocating by remember { mutableStateOf<Goal?>(null) }
    val snapshot = state.snapshot
    SubScreen("goals", nav, floatingAction = {
        AddFab { editing = Goal(profileId = state.prefs.activeProfileId, name = "", targetMinor = 0) }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LegalText(s("goals_sub")) }
            val goals = snapshot?.goals ?: emptyList()
            if (goals.isEmpty()) item { EmptyState(s("goals"), s("goals_none"), s("add"), { editing = Goal(profileId = state.prefs.activeProfileId, name = "", targetMinor = 0) }) }
            items(goals, key = { gp -> gp.goal.id }) { gp ->
                val g = gp
                WlCard(onClick = { nav.navigate("details/goal/${g.goal.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.goal.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                amountText(g.goal.savedMinor, state.prefs.baseCurrency) + " / " +
                                    amountText(g.goal.targetMinor, state.prefs.baseCurrency),
                                style = MoneyTinyTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("${g.percent}%", style = MoneySmallTextStyle)
                    }
                    Spacer(Modifier.height(8.dp))
                    ProgressTrack(g.percent)
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s("monthly_needed") + ": " + amountText(g.monthlyNeededMinor, state.prefs.baseCurrency),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = { allocating = g.goal }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("allocate")) }
                        TextButton(onClick = { editing = g.goal }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("edit")) }
                    }
                    // the row-level buttons must not open details by accident:
                    // they consume the tap, which is why they are real buttons inside the card
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
    editing?.let { goal ->
        var name by remember(goal.id) { mutableStateOf(goal.name) }
        var target by remember(goal.id) { mutableStateOf(goal.targetMinor.toInput()) }
        var sinking by remember(goal.id) { mutableStateOf(goal.isSinkingFund) }
        var deadline by remember(goal.id) { mutableStateOf(goal.deadlineMillis ?: System.currentTimeMillis()) }
        var useDeadline by remember(goal.id) { mutableStateOf(goal.deadlineMillis != null) }
        ModalSheet({ editing = null }, s(if (goal.id == NO_ID) "new_goal" else "edit_goal")) {
            FilledField(name, { name = it }, s("goal_name"))
            Spacer(Modifier.height(10.dp))
            AmountField(target, { target = it }, state.prefs.baseCurrency, s("target_amount"))
            ToggleRow(s("sinking_fund"), s("sinking_fund_sub"), sinking) { sinking = it }
            ToggleRow(s("has_deadline"), null, useDeadline) { useDeadline = it }
            if (useDeadline) DateField(s("deadline"), deadline) { deadline = it }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank() && target.toMinor(state.prefs.baseCurrency) > 0, onClick = {
                vm.saveGoal(goal.copy(name = name, targetMinor = target.toMinor(state.prefs.baseCurrency),
                    isSinkingFund = sinking, deadlineMillis = if (useDeadline) deadline else null))
                editing = null
            })
        }
    }
    allocating?.let { goal ->
        var amount by remember(goal.id) { mutableStateOf("") }
        var accountId by remember(goal.id) { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
        ModalSheet({ allocating = null }, s("allocate") + " · " + goal.name) {
            AmountField(amount, { amount = it }, state.prefs.baseCurrency)
            Spacer(Modifier.height(10.dp))
            PickerField(s("account"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
            Spacer(Modifier.height(6.dp))
            SupportLine(s("allocate_note"))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("allocate"), enabled = amount.toMinor(state.prefs.baseCurrency) > 0 && accountId != 0L, onClick = {
                vm.allocateToGoal(goal.id, accountId, amount.toMinor(state.prefs.baseCurrency), "")
                allocating = null
            })
        }
    }
}

// ------------------------------------------------------------------ debts (M13)

@Composable
fun DebtsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var tab by remember { mutableStateOf(DebtDirection.OWE.name) }
    var showBorrow by remember { mutableStateOf(false) }
    var showLend by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf<Debt?>(null) }
    val list = state.debts.filter { it.direction.name == tab && !it.closed }

    SubScreen("debts", nav, floatingAction = {
        AddFab { if (tab == DebtDirection.OWE.name) showBorrow = true else showLend = true }
    }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                ChoiceRow(s("direction"), listOf(
                    DebtDirection.OWE.name to s("i_owe"),
                    DebtDirection.OWED.name to s("owed_to_me")
                ), tab) { tab = it }
            }
            item {
                WlCard {
                    Text(s("total") + ": " + amountText(list.sumOf { it.remainingMinor }, state.prefs.baseCurrency),
                        style = MoneySmallTextStyle)
                    Spacer(Modifier.height(4.dp))
                    LegalText(s("debt_rules_note"))
                }
            }
            if (list.isEmpty()) item { EmptyState(s("debts"), s("debts_none"), s("add"), { if (tab == DebtDirection.OWE.name) showBorrow = true else showLend = true }) }
            items(list, key = { it.id }) { d ->
                WlCard(onClick = { nav.navigate("details/debt/${d.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.counterparty, style = MaterialTheme.typography.titleSmall)
                            d.dueDateMillis?.let {
                                Text(s("debt_due") + ": " + dateText(it), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(amountText(d.remainingMinor, d.currencyCode), style = MoneySmallTextStyle)
                            Text(s("of") + " " + amountText(d.principalMinor, d.currencyCode),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row {
                        if (d.direction == DebtDirection.OWE) {
                            TextButton(onClick = { paying = d }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("repay")) }
                        } else {
                            TextButton(onClick = { nav.navigate("details/debt/${d.id}") }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("receive_payment")) }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }
    }
    if (showBorrow || showLend) {
        val borrow = showBorrow
        var amount by remember { mutableStateOf("") }
        var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
        var counterparty by remember { mutableStateOf("") }
        var due by remember { mutableStateOf(System.currentTimeMillis() + 30L * 86_400_000L) }
        var useDue by remember { mutableStateOf(borrow) }
        ModalSheet({ showBorrow = false; showLend = false }, s(if (borrow) "borrow" else "lend")) {
            SupportLine(s(if (borrow) "borrow_note" else "lend_note"))
            Spacer(Modifier.height(10.dp))
            AmountField(amount, { amount = it }, state.prefs.baseCurrency)
            Spacer(Modifier.height(10.dp))
            FilledField(counterparty, { counterparty = it }, s("counterparty"))
            Spacer(Modifier.height(10.dp))
            PickerField(if (borrow) s("deposit_to") else s("pay_from"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
            if (borrow) {
                ToggleRow(s("has_due_date"), null, useDue) { useDue = it }
                if (useDue) DateField(s("debt_due"), due) { due = it }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = amount.toMinor(state.prefs.baseCurrency) > 0 &&
                counterparty.isNotBlank() && accountId != 0L, onClick = {
                val minor = amount.toMinor(state.prefs.baseCurrency)
                if (borrow) vm.borrow(accountId, minor, counterparty, "", if (useDue) due else null)
                else vm.lend(accountId, minor, counterparty, "")
                showBorrow = false; showLend = false
            })
        }
    }
    paying?.let { debt ->
        var amount by remember(debt.id) { mutableStateOf(debt.remainingMinor.coerceAtMost(debt.installmentMinor.takeIf { it > 0 } ?: debt.remainingMinor).toInput()) }
        var accountId by remember(debt.id) { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
        ModalSheet({ paying = null }, s("repay") + " · " + debt.counterparty) {
            AmountField(amount, { amount = it }, debt.currencyCode)
            Spacer(Modifier.height(10.dp))
            PickerField(s("pay_from"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
            Spacer(Modifier.height(6.dp))
            SupportLine(s("repay_note"))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("repay"), enabled = amount.toMinor(debt.currencyCode) > 0 && accountId != 0L, onClick = {
                vm.repayDebt(debt.id, accountId, amount.toMinor(debt.currencyCode), "")
                paying = null
            })
        }
    }
}

// ------------------------------------------------------------------ assets + gold (M12)

@Composable
fun AssetsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val assets = state.assets.filter { !it.closed && !it.isGold }
    val gold = com.abulkhair.wealthlab.domain.engine.Gold.holdings(state.assets, vm.goldPricesNow())
    SubScreen("assets", nav) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                WlCard(onClick = { nav.navigate("gold") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s("gold"), style = MaterialTheme.typography.titleSmall)
                            Text(gold.size.toString() + " " + s("pieces"), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(amountText(gold.sumOf { it.currentValueMinor }, state.prefs.baseCurrency), style = MoneySmallTextStyle)
                    }
                }
            }
            if (assets.isEmpty()) item { EmptyState(s("assets"), s("assets_empty"), null, null) }
            items(assets, key = { it.id }) { a ->
                WlCard(onClick = { nav.navigate("details/asset/${a.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleSmall)
                            Text(s("buy_price") + ": " + amountText(a.purchaseTotalMinor, a.currencyCode),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(amountText(a.currentValueMinor, a.currencyCode), style = MoneySmallTextStyle)
                            Text(dateText(a.purchaseDateMillis), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                WlCard(onClick = { nav.navigate("investments") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s("investments_line"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(amountText(state.investments.filter { !it.closed }.sumOf { it.currentValueMinor }, state.prefs.baseCurrency),
                            style = MoneySmallTextStyle)
                    }
                }
            }
            item {
                WlCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s("projects"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { nav.navigate("projects") }) { Text(s("view_all")) }
                    }
                }
            }
        }
    }
}

@Composable
fun GoldScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var buying by remember { mutableStateOf(false) }
    var selling by remember { mutableStateOf<com.abulkhair.wealthlab.domain.engine.Gold.Holding?>(null) }
    var editingPrices by remember { mutableStateOf(false) }
    val prices = vm.goldPricesNow()
    val holdings = com.abulkhair.wealthlab.domain.engine.Gold.holdings(state.assets, prices)
    val totals = com.abulkhair.wealthlab.domain.engine.Gold.totals(state.assets, prices)
    SubScreen("gold", nav, floatingAction = { AddFab { buying = true } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                WlCard {
                    Text(s("gold_value"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(amountText(totals.valueMinor, state.prefs.baseCurrency), style = MoneyTextStyle)
                    Spacer(Modifier.height(6.dp))
                    Row {
                        StatRow(s("cost_basis"), amountText(totals.costMinor, state.prefs.baseCurrency))
                    }
                    Text(amountText(totals.profitMinor, state.prefs.baseCurrency, signed = true) + " (" + totals.profitPct + "%)",
                        style = MoneySmallTextStyle,
                        color = if (totals.profitMinor >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(6.dp))
                    LegalText(s("gold_cost_note"))
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(s("edit_gold_prices"), onClick = { editingPrices = true })
                }
            }
            if (holdings.isEmpty()) item { EmptyState(s("gold"), s("gold_empty"), s("add_gold"), { buying = true }) }
            items(holdings, key = { it.asset.id }) { h ->
                WlCard(onClick = { selling = h }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.asset.name, style = MaterialTheme.typography.titleSmall)
                            Text(h.gramsText() + " g · " + h.karat + "K", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(amountText(h.currentValueMinor, h.asset.currencyCode), style = MoneySmallTextStyle)
                            Text(amountText(h.profitMinor, h.asset.currencyCode, signed = true), style = MaterialTheme.typography.labelSmall,
                                color = if (h.profitMinor >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    if (buying) {
        GoldBuySheet(vm, state) { buying = false }
    }
    selling?.let { h ->
        var amount by remember(h.asset.id) { mutableStateOf(h.currentValueMinor.toInput()) }
        var accountId by remember(h.asset.id) { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
        ModalSheet({ selling = null }, s("sell_gold") + " · " + h.asset.name) {
            AmountField(amount, { amount = it }, h.asset.currencyCode, s("proceeds"))
            Spacer(Modifier.height(10.dp))
            PickerField(s("deposit_to"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
            Spacer(Modifier.height(6.dp))
            SupportLine(s("sell_gold_note"))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("sell"), enabled = accountId != 0L, onClick = {
                vm.sellAsset(h.asset.id, accountId, amount.toMinor(h.asset.currencyCode))
                selling = null
            })
        }
    }
    if (editingPrices) {
        ModalSheet({ editingPrices = false }, s("gold_prices")) {
            SupportLine(s("gold_price_note"))
            Spacer(Modifier.height(10.dp))
            listOf(24, 21, 18).forEach { karat ->
                var text by remember(karat) { mutableStateOf((prices[karat] ?: 0L).toInput()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$karat K", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp))
                    Box(Modifier.weight(1f)) {
                        AmountField(text, { text = it }, state.prefs.baseCurrency, s("gram_price"))
                    }
                }
                Spacer(Modifier.height(8.dp))
                LaunchedEffect(text) {
                    val v = text.toMinor(state.prefs.baseCurrency)
                    if (v > 0) vm.setGoldPrice(karat, v)
                }
            }
            Spacer(Modifier.height(8.dp))
            PrimaryButton(s("done"), onClick = { editingPrices = false })
        }
    }
}

@Composable
private fun GoldBuySheet(vm: AppViewModel, state: AppViewModel.UiState, onDismiss: () -> Unit) {
    var kind by remember { mutableStateOf(AssetKind.GOLD_BAR.name) }
    var name by remember { mutableStateOf("") }
    var grams by remember { mutableStateOf("") }
    var karat by remember { mutableStateOf("21") }
    var gramPrice by remember { mutableStateOf("") }
    var workmanship by remember { mutableStateOf("") }
    var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
    ModalSheet(onDismiss, s("add_gold")) {
        ChoiceRow(s("gold_kind"), listOf(
            AssetKind.GOLD_BAR.name to s("gold_bar"),
            AssetKind.GOLD_COIN.name to s("gold_coin"),
            AssetKind.GOLD_SCRAP.name to s("gold_scrap")
        ), kind) { kind = it }
        FilledField(name, { name = it }, s("asset_name"))
        Spacer(Modifier.height(10.dp))
        FilledField(grams, { grams = it }, s("grams"), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal, suffix = "g")
        Spacer(Modifier.height(10.dp))
        ChoiceRow(s("karat"), listOf("18" to "18K", "21" to "21K", "24" to "24K"), karat) { karat = it }
        AmountField(gramPrice, { gramPrice = it }, state.prefs.baseCurrency, s("gram_price"))
        Spacer(Modifier.height(10.dp))
        AmountField(workmanship, { workmanship = it }, state.prefs.baseCurrency, s("workmanship"))
        Spacer(Modifier.height(10.dp))
        PickerField(s("pay_from"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
        Spacer(Modifier.height(6.dp))
        SupportLine(s("gold_cost_note"))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(s("save"), enabled = accountId != 0L && grams.toDoubleOrNull() != null, onClick = {
            val gramsMilli = ((grams.toDoubleOrNull() ?: 0.0) * 1000).toLong()
            val price = gramPrice.toMinor(state.prefs.baseCurrency)
            val labour = workmanship.toMinor(state.prefs.baseCurrency)
            val k = karat.toInt()
            val total = gramsMilli * price / 1000 + labour
            val asset = Asset(
                profileId = state.prefs.activeProfileId,
                kind = AssetKind.valueOf(kind),
                name = name.ifBlank { "$k K" },
                gramsMilli = gramsMilli,
                karat = k,
                gramPriceMinor = price,
                workmanshipMinor = labour,
                purchaseTotalMinor = total,
                currentValueMinor = total,
                currencyCode = state.prefs.baseCurrency,
                purchaseDateMillis = System.currentTimeMillis()
            )
            vm.buyGold(accountId, asset)
            onDismiss()
        })
    }
}

@Composable
fun InvestmentsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf(false) }
    SubScreen("investments", nav, floatingAction = { AddFab { editing = true } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LegalText(s("investments_sub")) }
            if (state.investments.isEmpty()) item { EmptyState(s("investments_line"), s("investments_empty"), s("add"), { editing = true }) }
            items(state.investments, key = { it.id }) { inv ->
                WlCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(inv.name, style = MaterialTheme.typography.titleSmall)
                            Text(inv.type, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(amountText(inv.currentValueMinor, state.prefs.baseCurrency), style = MoneySmallTextStyle)
                            Text(amountText(inv.currentValueMinor - inv.costMinor, inv.currencyOrBase(), signed = true),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (inv.currentValueMinor >= inv.costMinor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    if (editing) {
        var name by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("stock") }
        var cost by remember { mutableStateOf("") }
        var value by remember { mutableStateOf("") }
        ModalSheet({ editing = false }, s("new_investment")) {
            FilledField(name, { name = it }, s("asset_name"))
            ChoiceRow(s("type"), listOf("stock" to s("inv_stock"), "fund" to s("inv_fund"), "crypto" to s("inv_crypto"), "other" to s("inv_other")), type) { type = it }
            AmountField(cost, { cost = it }, state.prefs.baseCurrency, s("cost"))
            Spacer(Modifier.height(10.dp))
            AmountField(value, { value = it }, state.prefs.baseCurrency, s("current_value"))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank(), onClick = {
                vm.saveInvestment(Investment(profileId = state.prefs.activeProfileId, name = name, type = type,
                    costMinor = cost.toMinor(state.prefs.baseCurrency), currentValueMinor = value.toMinor(state.prefs.baseCurrency)))
                editing = false
            })
        }
    }
}

private fun Investment.currencyOrBase(): String = "EGP"

// ------------------------------------------------------------------ projects (M11) + gameya (M16)

@Composable
fun ProjectsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf(false) }
    SubScreen("projects", nav, floatingAction = { AddFab { editing = true } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LegalText(s("projects_sub")) }
            if (state.projects.isEmpty()) item { EmptyState(s("projects"), s("projects_empty"), s("add"), { editing = true }) }
            items(state.projects, key = { it.id }) { p ->
                val pl = vm.projectPL(p.id)
                WlCard(onClick = { nav.navigate("details/project/${p.id}") }) {
                    Text(p.name, style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    StatRow(s("spent"), amountText(pl.first, state.prefs.baseCurrency))
                    StatRow(s("earned"), amountText(pl.second, state.prefs.baseCurrency))
                    StatRow(s("net"), amountText(pl.second - pl.first, state.prefs.baseCurrency, signed = true), emphasis = true)
                }
            }
        }
    }
    if (editing) {
        var name by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        ModalSheet({ editing = false }, s("new_project")) {
            FilledField(name, { name = it }, s("project_name"))
            FilledField(note, { note = it }, s("note"), singleLine = false)
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank(), onClick = {
                vm.saveProject(Project(profileId = state.prefs.activeProfileId, name = name, note = note))
                editing = false
            })
        }
    }
}

@Composable
fun GameyaScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var creating by remember { mutableStateOf(false) }
    SubScreen("gameya", nav, floatingAction = { AddFab { creating = true } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                WlCard {
                    Text(s("gameya"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    LegalText(s("gameya_note"))
                }
            }
            if (state.gameyas.isEmpty()) item { EmptyState(s("gameya"), s("gameya_empty"), s("new_gameya"), { creating = true }) }
            items(state.gameyas, key = { it.id }) { g ->
                val rounds = state.rounds.filter { it.gameyaId == g.id }.sortedBy { it.index }
                WlCard(onClick = { nav.navigate("details/gameya/${g.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.name, style = MaterialTheme.typography.titleSmall)
                            Text(g.memberCount.toString() + " " + s("members") + " · " + amountText(g.contributionMinor, g.currencyCode),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(amountText(g.payoutMinor, g.currencyCode), style = MoneySmallTextStyle)
                    }
                    Spacer(Modifier.height(8.dp))
                    rounds.take(4).forEach { r ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${r.index + 1}. ${r.receiverName}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            if (!r.contributionPaid) {
                                TextButton(onClick = { vm.payGameyaRound(r.id, state.accounts.firstOrNull()?.id ?: 0L) }) { Text(s("pay_round")) }
                            } else if (!r.payoutReceived && r.index == g.myPosition - 1) {
                                TextButton(onClick = { vm.receiveGameyaPayout(r.id, state.accounts.firstOrNull()?.id ?: 0L) }) { Text(s("receive_payout")) }
                            } else {
                                Text("✓", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        var contribution by remember { mutableStateOf("") }
        var members by remember { mutableStateOf("8") }
        var position by remember { mutableStateOf("1") }
        var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
        ModalSheet({ creating = false }, s("new_gameya")) {
            SupportLine(s("gameya_note"))
            Spacer(Modifier.height(10.dp))
            FilledField(name, { name = it }, s("gameya_name"))
            Spacer(Modifier.height(10.dp))
            AmountField(contribution, { contribution = it }, state.prefs.baseCurrency, s("contribution"))
            Spacer(Modifier.height(10.dp))
            FilledField(members, { members = it }, s("members"), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            FilledField(position, { position = it }, s("my_position"), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            Spacer(Modifier.height(10.dp))
            PickerField(s("account"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank() && (contribution.toMinor(state.prefs.baseCurrency)) > 0 &&
                (members.toIntOrNull() ?: 0) > 1, onClick = {
                val count = members.toIntOrNull() ?: 2
                vm.createGameya(Gameya(
                    profileId = state.prefs.activeProfileId,
                    name = name,
                    contributionMinor = contribution.toMinor(state.prefs.baseCurrency),
                    memberCount = count,
                    myPosition = (position.toIntOrNull() ?: 1).coerceIn(1, count),
                    startMonthMillis = com.abulkhair.wealthlab.core.time.WlTime.monthRange(
                        com.abulkhair.wealthlab.core.time.WlTime.monthOf(System.currentTimeMillis()), com.abulkhair.wealthlab.core.time.WlTime.zone()
                    ).first,
                    currencyCode = state.prefs.baseCurrency
                ), (1..count).map { if (it == (position.toIntOrNull() ?: 1)) (state.activeUser?.name ?: "Me") else "M$it" })
                creating = false
            })
        }
    }
}

// ------------------------------------------------------------------ recurring + reminders (M14, M15)

@Composable
fun RecurringScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var creating by remember { mutableStateOf(false) }
    SubScreen("recurring", nav, floatingAction = { AddFab { creating = true } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                WlCard {
                    Text(s("recurring"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    LegalText(s("recurring_sub"))
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(s("run_due_now"), onClick = { vm.runRecurringNow() })
                }
            }
            if (state.recurring.isEmpty()) item { EmptyState(s("recurring"), s("recurring_empty"), s("new_rule"), { creating = true }) }
            items(state.recurring, key = { it.id }) { rule ->
                WlCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rule.title.ifBlank { s("recurring") }, style = MaterialTheme.typography.titleSmall)
                            Text(s("next_run") + ": " + dateText(rule.nextRunMillis) + " · " + rule.frequency.name,
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(composeDigits(rule.runCount.toString()), style = MoneySmallTextStyle)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row {
                        TextButton(onClick = { vm.saveRecurring(rule.copy(active = !rule.active)) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (rule.active) s("pause") else s("resume"))
                        }
                    }
                }
            }
        }
    }
    if (creating) {
        var title by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var type by remember { mutableStateOf(TxType.EXPENSE.name) }
        var frequency by remember { mutableStateOf(Frequency.MONTHLY.name) }
        var interval by remember { mutableStateOf("1") }
        var day by remember { mutableStateOf("1") }
        var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
        var categoryId by remember { mutableStateOf(0L) }
        ModalSheet({ creating = false }, s("new_rule")) {
            FilledField(title, { title = it }, s("rule_title"))
            ChoiceRow(s("transaction_type"), listOf(
                TxType.EXPENSE.name to s("type_expense"),
                TxType.INCOME.name to s("type_income"),
                TxType.TRANSFER.name to s("type_transfer")
            ), type) { type = it }
            AmountField(amount, { amount = it }, state.prefs.baseCurrency)
            Spacer(Modifier.height(10.dp))
            ChoiceRow(s("frequency"), listOf(
                Frequency.WEEKLY.name to s("freq_weekly"),
                Frequency.MONTHLY.name to s("freq_monthly"),
                Frequency.YEARLY.name to s("freq_yearly")
            ), frequency) { frequency = it }
            FilledField(interval, { interval = it }, s("every_n"), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            if (frequency == Frequency.MONTHLY.name) {
                FilledField(day, { day = it }, s("day_of_month"), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
            }
            PickerField(s("account"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
            PickerField(s("category"), listOf(0L to s("none")) + state.categories.filter { it.parentId == null }
                .map { it.id to (if (state.arabic) it.nameAr ?: it.name else it.name) }, categoryId, { categoryId = it })
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = amount.toMinor(state.prefs.baseCurrency) > 0 && accountId != 0L, onClick = {
                val template = com.abulkhair.wealthlab.domain.recurring.RecurringEngine.Template(
                    type = TxType.valueOf(type),
                    amountMinor = amount.toMinor(state.prefs.baseCurrency),
                    accountId = accountId,
                    currencyCode = state.prefs.baseCurrency,
                    categoryId = categoryId.takeIf { it != 0L },
                    note = title
                )
                val next = com.abulkhair.wealthlab.domain.recurring.RecurringEngine.nextRun(
                    System.currentTimeMillis(), Frequency.valueOf(frequency), interval.toIntOrNull() ?: 1
                )
                vm.saveRecurring(RecurringRule(
                    profileId = state.prefs.activeProfileId,
                    templateJson = template.toJson(),
                    frequency = Frequency.valueOf(frequency),
                    interval = interval.toIntOrNull() ?: 1,
                    nextRunMillis = next,
                    title = title
                ))
                creating = false
            })
        }
    }
}

@Composable
fun RemindersScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var creating by remember { mutableStateOf(false) }
    val open = state.reminders.filter { !it.done }.sortedBy { it.triggerMillis }
    SubScreen("reminders", nav, floatingAction = { AddFab { creating = true } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LegalText(s("reminders_sub")) }
            if (open.isEmpty()) item { EmptyState(s("reminders"), s("reminders_empty"), s("new_reminder"), { creating = true }) }
            items(open, key = { it.id }) { r ->
                WlCard(onClick = { r.linkedType?.let { t -> r.linkedId?.let { id -> nav.navigate("details/${t.name.lowercase()}/$id") } } }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title, style = MaterialTheme.typography.titleSmall)
                            Text(dateText(r.triggerMillis) + if (r.body.isNotBlank()) " · " + r.body else "",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Checkbox(checked = false, onCheckedChange = { vm.completeReminder(r.id) },
                            modifier = Modifier.size(48.dp))
                    }
                }
            }
        }
    }
    if (creating) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        var whenMillis by remember { mutableStateOf(System.currentTimeMillis() + 86_400_000L) }
        ModalSheet({ creating = false }, s("new_reminder")) {
            FilledField(title, { title = it }, s("title"))
            FilledField(body, { body = it }, s("note"), singleLine = false)
            DateField(s("date"), whenMillis) { whenMillis = it }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = title.isNotBlank(), onClick = {
                vm.saveReminder(Reminder(
                    profileId = state.prefs.activeProfileId,
                    title = title,
                    body = body,
                    triggerMillis = whenMillis
                ))
                com.abulkhair.wealthlab.work.ReminderScheduler.schedule(vm.getApplication(), title, body, whenMillis)
                creating = false
            })
        }
    }
}

// ------------------------------------------------------------------ small shared bits

@Composable
fun AddFab(onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick, containerColor = MaterialTheme.colorScheme.primary, modifier = Modifier.size(60.dp)) {
        Icon(Icons.Filled.Add, contentDescription = s("add"))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModalSheet(onDismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp).verticalScrollAll(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

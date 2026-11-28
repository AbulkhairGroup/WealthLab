package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

/**
 * R13: every list row and every chart segment opens a details screen that shows exactly what makes
 * up the number, with the transactions behind it and the actions that are legal for that entity.
 * No dead ends: a detail screen can always edit, archive or drill further.
 */
@Composable
fun DetailsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, type: String, id: Long) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackRow(s("nav_back")) { nav.popBackStack() }
        when (type) {
            "transaction" -> TransactionDetails(vm, state, nav, id)
            "debt" -> DebtDetails(vm, state, nav, id)
            "asset" -> AssetDetails(vm, state, nav, id)
            "goal" -> GoalDetails(vm, state, nav, id)
            "project" -> ProjectDetails(vm, state, nav, id)
            "gameya" -> GameyaDetails(vm, state, nav, id)
            "category" -> CategoryDetails(vm, state, nav, id)
            "account" -> AccountDetails(vm, state, nav, id)
            "budget" -> BudgetDetails(vm, state, nav, id)
            else -> EmptyState(s("nothing_here"), s("nothing_here_body"), s("back"), { nav.popBackStack() })
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun DetailHeader(title: String, subtitle: String? = null, amount: String? = null, amountColor: androidx.compose.ui.graphics.Color? = null) {
    Text(title, style = MaterialTheme.typography.headlineSmall)
    if (subtitle != null) LegalText(subtitle)
    if (amount != null) Text(amount, style = MoneyTextStyle, color = amountColor ?: MaterialTheme.colorScheme.onBackground)
}

@Composable
private fun TransactionDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val t = state.transactions.firstOrNull { it.id == id }
    var confirmDelete by remember { mutableStateOf(false) }
    if (t == null) { EmptyState(s("nothing_here"), s("nothing_here_body"), s("back"), { nav.popBackStack() }); return }
    val cat = state.categories.firstOrNull { it.id == t.categoryId }
    val main = cat?.parentId?.let { p -> state.categories.firstOrNull { it.id == p } } ?: cat
    val account = state.accounts.firstOrNull { it.id == t.accountId }
    val isOut = t.type.isOutflow
    DetailHeader(
        (if (state.arabic) main?.nameAr ?: main?.name else main?.name) ?: s(typeKey(t.type)),
        s(typeKey(t.type)) + " · " + dateText(t.dateMillis),
        (if (isOut) "−" else "+") + amountText(t.amountMinor, t.currencyCode),
        if (isOut) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.primary
    )
    WlCard {
        StatRow(s("account"), account?.name ?: "-")
        StatRow(s("category"), listOfNotNull(
            main?.let { if (state.arabic) it.nameAr ?: it.name else it.name },
            cat?.takeIf { it.id != main?.id }?.let { if (state.arabic) it.nameAr ?: it.name else it.name }
        ).joinToString(" › "))
        StatRow(s("date"), dateText(t.dateMillis))
        StatRow(s("rate_to_base"), t.rateToBase.toPlainString())
        StatRow(s("base_amount"), amountText(t.baseMinor(state.prefs.baseCurrency), state.prefs.baseCurrency))
        if (t.note.isNotBlank()) StatRow(s("note"), t.note)
        if (t.goalId != null) StatRow(s("goal"), state.goals.firstOrNull { it.id == t.goalId }?.name ?: "-")
        if (t.projectId != null) StatRow(s("project"), state.projects.firstOrNull { it.id == t.projectId }?.name ?: "-")
        if (t.tagIds.isNotEmpty()) StatRow(s("tags"), t.tagIds.size.toString())
        if (t.recurringRuleId != null) StatRow(s("recurring"), s("yes"))
    }
    WlCard {
        Text(s("what_this_affects"), style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        LegalText(s(bucketExplainKey(t.type)))
        if (t.goalAllocation) { Spacer(Modifier.height(4.dp)); LegalText(s("goal_allocation_note")) }
    }
    Row {
        PrimaryButton(s("edit"), onClick = { nav.navigate("tx/edit/${t.id}") }, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        SecondaryButton(s("delete"), onClick = { confirmDelete = true }, modifier = Modifier.weight(1f))
    }
    SecondaryButton(s("duplicate"), onClick = {
        vm.saveTransaction(
            com.abulkhair.wealthlab.domain.engine.TxDraft(
                profileId = t.profileId, accountId = t.accountId, type = t.type, amountMinor = t.amountMinor,
                currencyCode = t.currencyCode, transferAccountId = t.transferAccountId, categoryId = t.categoryId,
                tagIds = t.tagIds, note = t.note, dateMillis = System.currentTimeMillis(), goalId = t.goalId,
                projectId = t.projectId, debtId = t.debtId, goalAllocation = t.goalAllocation
            )
        ) { if (it != null) nav.popBackStack() }
    })
    if (confirmDelete) {
        val result = vm.deletePreview(t.id)
        ConfirmDialog(
            title = s("delete"),
            body = s("confirm_delete_body"),
            destructive = true,
            sideEffects = result.map { com.abulkhair.wealthlab.core.text.Strings.raw(it.labelKey, state.arabic) + ": " + it.before + " → " + it.after },
            onConfirm = { confirmDelete = false; vm.deleteTransaction(t.id); nav.popBackStack() },
            onDismiss = { confirmDelete = false }
        )
    }
}

fun bucketExplainKey(type: TxType): String = when (type) {
    TxType.EXPENSE -> "explain_expense"
    TxType.INCOME -> "explain_income"
    TxType.TRANSFER -> "explain_transfer"
    TxType.ASSET_PURCHASE -> "explain_asset_buy"
    TxType.ASSET_SALE -> "explain_asset_sell"
    TxType.DEBT_PRINCIPAL_PAYMENT -> "explain_principal"
    TxType.FINANCING_COST -> "explain_financing"
    TxType.LOAN_GIVEN -> "explain_loan_given"
    TxType.LOAN_REPAYMENT_RECEIVED -> "explain_loan_in"
}

@Composable
private fun DebtDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val d = state.debts.firstOrNull { it.id == id } ?: run {
        EmptyState(s("nothing_here"), s("nothing_here_body"), s("back"), { nav.popBackStack() }); return
    }
    val related = state.transactions.filter { it.debtId == d.id }
    DetailHeader(
        d.counterparty,
        (if (d.direction == DebtDirection.OWE) s("i_owe") else s("owed_to_me")) + " · " + dateText(d.startDateMillis),
        amountText(d.remainingMinor, d.currencyCode)
    )
    WlCard {
        StatRow(s("principal"), amountText(d.principalMinor, d.currencyCode))
        StatRow(s("remaining"), amountText(d.remainingMinor, d.currencyCode), emphasis = true)
        StatRow(s("paid"), amountText(d.principalMinor - d.remainingMinor, d.currencyCode))
        if (d.installmentMinor > 0) StatRow(s("installment"), amountText(d.installmentMinor, d.currencyCode))
        d.dueDateMillis?.let { StatRow(s("debt_due"), dateText(it)) }
        if (d.note.isNotBlank()) StatRow(s("note"), d.note)
    }
    if (related.isNotEmpty()) {
        WlCard {
            Text(s("payments"), style = MaterialTheme.typography.labelLarge)
            related.sortedByDescending { it.dateMillis }.forEach { t ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { nav.navigate("details/transaction/${t.id}") },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(dateText(t.dateMillis), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(amountText(t.amountMinor, t.currencyCode), style = MoneyTinyTextStyle)
                }
            }
        }
    }
    LegalText(s("debt_detail_note"))
}

@Composable
private fun AssetDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val a = state.assets.firstOrNull { it.id == id } ?: return
    val gold = com.abulkhair.wealthlab.domain.engine.Gold.holdings(listOf(a), vm.goldPricesNow()).firstOrNull()
    DetailHeader(a.name, dateText(a.purchaseDateMillis), amountText(gold?.currentValueMinor ?: a.currentValueMinor, a.currencyCode))
    WlCard {
        if (a.isGold) {
            StatRow(s("grams"), gold?.gramsText() ?: "-")
            StatRow(s("karat"), (a.karat ?: 0).toString())
            StatRow(s("gram_price"), amountText(a.gramPriceMinor, a.currencyCode))
            StatRow(s("workmanship"), amountText(a.workmanshipMinor, a.currencyCode))
        }
        StatRow(s("buy_price"), amountText(a.purchaseTotalMinor, a.currencyCode))
        StatRow(s("current_value"), amountText(gold?.currentValueMinor ?: a.currentValueMinor, a.currencyCode), emphasis = true)
        if (gold != null) StatRow(s("profit"), amountText(gold.profitMinor, a.currencyCode, signed = true))
    }
    LegalText(s("gold_cost_note"))
    SecondaryButton(s("sell"), onClick = { nav.navigate("gold") })
}

@Composable
private fun GoalDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val g = state.snapshot?.goals?.firstOrNull { it.goal.id == id } ?: run {
        EmptyState(s("nothing_here"), "—", s("back"), { nav.popBackStack() }); return
    }
    val history = state.transactions.filter { it.goalId == id }
    DetailHeader(g.goal.name, s("goal_detail_sub"), amountText(g.goal.savedMinor, state.prefs.baseCurrency))
    WlCard {
        ProgressTrack(g.percent)
        Spacer(Modifier.height(8.dp))
        StatRow(s("target"), amountText(g.goal.targetMinor, state.prefs.baseCurrency))
        StatRow(s("saved"), amountText(g.goal.savedMinor, state.prefs.baseCurrency))
        StatRow(s("remaining"), amountText(g.remainingMinor, state.prefs.baseCurrency))
        StatRow(s("monthly_needed"), amountText(g.monthlyNeededMinor, state.prefs.baseCurrency))
        g.monthsLeft?.let { StatRow(s("months_left"), composeDigits(it.toString())) }
        g.etaMonths?.let { StatRow(s("eta"), composeDigits(it.toString()) + " " + s("months")) }
        g.goal.deadlineMillis?.let { StatRow(s("deadline"), dateText(it)) }
    }
    if (history.isNotEmpty()) {
        WlCard {
            Text(s("history"), style = MaterialTheme.typography.labelLarge)
            history.sortedByDescending { it.dateMillis }.take(20).forEach { t ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { nav.navigate("details/transaction/${t.id}") },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(dateText(t.dateMillis), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(amountText(t.amountMinor, t.currencyCode), style = MoneyTinyTextStyle)
                }
            }
        }
    }
    LegalText(s("goal_detail_note"))
}

@Composable
private fun ProjectDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val p = state.projects.firstOrNull { it.id == id } ?: return
    val pl = vm.projectPL(p.id)
    val txs = state.transactions.filter { it.projectId == id }
    DetailHeader(p.name, dateText(txs.minOfOrNull { it.dateMillis } ?: System.currentTimeMillis()),
        amountText(pl.second - pl.first, state.prefs.baseCurrency, signed = true))
    WlCard {
        StatRow(s("spent"), amountText(pl.first, state.prefs.baseCurrency))
        StatRow(s("earned"), amountText(pl.second, state.prefs.baseCurrency))
        StatRow(s("net"), amountText(pl.second - pl.first, state.prefs.baseCurrency, signed = true), emphasis = true)
    }
    WlCard {
        Text(s("entries"), style = MaterialTheme.typography.labelLarge)
        txs.sortedByDescending { it.dateMillis }.forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { nav.navigate("details/transaction/${t.id}") },
                verticalAlignment = Alignment.CenterVertically) {
                Text(dateText(t.dateMillis), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text((if (t.type.isOutflow) "−" else "+") + amountText(t.amountMinor, t.currencyCode), style = MoneyTinyTextStyle)
            }
        }
    }
}

@Composable
private fun GameyaDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val g = state.gameyas.firstOrNull { it.id == id } ?: return
    val rounds = state.rounds.filter { it.gameyaId == id }.sortedBy { it.index }
    DetailHeader(g.name, s("gameya_detail_sub"), amountText(g.payoutMinor, g.currencyCode))
    WlCard {
        StatRow(s("contribution"), amountText(g.contributionMinor, g.currencyCode))
        StatRow(s("members"), composeDigits(g.memberCount.toString()))
        StatRow(s("my_position"), composeDigits(g.myPosition.toString()))
        StatRow(s("payout"), amountText(g.payoutMinor, g.currencyCode))
    }
    WlCard {
        Text(s("rounds"), style = MaterialTheme.typography.labelLarge)
        rounds.forEach { r ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${r.index + 1}. ${r.receiverName}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(dateText(r.monthMillis), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(if (r.contributionPaid) "✓" else "…", style = MaterialTheme.typography.bodyMedium,
                    color = if (r.contributionPaid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    LegalText(s("gameya_note"))
}

@Composable
private fun CategoryDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val cat = state.categories.firstOrNull { it.id == id } ?: return
    val zone = WlTime.zone()
    val range = WlTime.monthRange(WlTime.monthOf(System.currentTimeMillis()), zone)
    val total = vm.spendForCategory(range, cat.id)
    val txs = vm.transactionsIn(range, cat.id)
    DetailHeader(if (state.arabic) cat.nameAr ?: cat.name else cat.name, s("category_detail_sub"),
        amountText(total, state.prefs.baseCurrency))
    WlCard {
        StatRow(s("this_month"), amountText(total, state.prefs.baseCurrency), emphasis = true)
        StatRow(s("entries"), composeDigits(txs.size.toString()))
        StatRow(s("kind"), cat.kind.name)
    }
    WlCard {
        txs.sortedByDescending { it.dateMillis }.forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { nav.navigate("details/transaction/${t.id}") },
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.note.ifBlank { s(typeKey(t.type)) }, style = MaterialTheme.typography.bodySmall)
                    Text(dateText(t.dateMillis), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(amountText(t.amountMinor, t.currencyCode), style = MoneyTinyTextStyle)
            }
        }
    }
}

@Composable
private fun AccountDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val a = state.accounts.firstOrNull { it.id == id } ?: return
    val balance = state.snapshot?.accountBalances?.get(a.id) ?: a.openingBalanceMinor
    val txs = state.transactions.filter { it.accountId == a.id || it.transferAccountId == a.id }
    DetailHeader(a.name, a.type.name + " · " + a.currencyCode, amountText(balance, a.currencyCode))
    WlCard {
        StatRow(s("opening_balance"), amountText(a.openingBalanceMinor, a.currencyCode))
        StatRow(s("current_balance"), amountText(balance, a.currencyCode), emphasis = true)
        StatRow(s("entries"), composeDigits(txs.size.toString()))
    }
    WlCard {
        txs.sortedByDescending { it.dateMillis }.take(50).forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { nav.navigate("details/transaction/${t.id}") },
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s(typeKey(t.type)), style = MaterialTheme.typography.bodySmall)
                    Text(dateText(t.dateMillis), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(amountText(t.amountMinor, t.currencyCode), style = MoneyTinyTextStyle)
            }
        }
    }
}

@Composable
private fun BudgetDetails(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, id: Long) {
    val status = state.snapshot?.budgets?.firstOrNull { it.budget.id == id } ?: return
    val cat = state.categories.firstOrNull { it.id == status.budget.categoryId }
    val txs = status.transactionIds.mapNotNull { tid -> state.transactions.firstOrNull { it.id == tid } }
    DetailHeader(if (state.arabic) cat?.nameAr ?: cat?.name ?: "-" else cat?.name ?: "-", s("budget_detail_sub"),
        amountText(status.spentMinor, status.budget.currencyCode))
    WlCard {
        ProgressTrack(status.percent, warning = status.percent >= status.budget.alertAtPercent)
        Spacer(Modifier.height(8.dp))
        StatRow(s("budget_amount"), amountText(status.budget.amountMinor, status.budget.currencyCode))
        StatRow(s("spent"), amountText(status.spentMinor, status.budget.currencyCode))
        StatRow(s("remaining"), amountText((status.budget.amountMinor - status.spentMinor), status.budget.currencyCode))
        StatRow(s("alert_at"), status.budget.alertAtPercent.toString() + "%")
    }
    WlCard {
        Text(s("entries"), style = MaterialTheme.typography.labelLarge)
        txs.sortedByDescending { it.dateMillis }.forEach { t ->
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { nav.navigate("details/transaction/${t.id}") },
                verticalAlignment = Alignment.CenterVertically) {
                Text(dateText(t.dateMillis), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                Text(amountText(t.amountMinor, t.currencyCode), style = MoneyTinyTextStyle)
            }
        }
    }
}

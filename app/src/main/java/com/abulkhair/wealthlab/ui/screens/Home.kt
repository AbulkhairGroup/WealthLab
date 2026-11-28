package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.Gold
import com.abulkhair.wealthlab.domain.engine.ProfileSnapshot
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.domain.model.Id
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M2 Home. Every card is tappable to its details screen (R13) and the numbers come from
 * InsightsEngine only. Borrowed money is always a SEPARATE badge (C2, R7).
 */
@Composable
fun HomeScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val snapshot = state.snapshot
    val spec = LocalThemeSpec.current
    var showQuickAdd by remember { mutableStateOf(false) }
    val recent = state.transactions.take(5)
    // M27 AI mode: the assistant IS the home surface. The dashboard stays one tap below it, and the
    // data behind both is identical (same records, same engine).
    val policy = state.prefs.interfacePolicy()
    val assistantFirst = policy.assistantFirstHome

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showQuickAdd = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = ThemeEngine.readableText(spec.primary, spec).toComposeColor(),
                modifier = Modifier.size(64.dp)
            ) { Icon(Icons.Filled.Add, contentDescription = s("add_transaction")) }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { TopBar(vm, state, nav) }
            if (assistantFirst) item { AssistantPanel(vm, state, nav, "home") }
            item { QuickEntryBox(vm, state, nav) }
            if (state.prefs.demoLoaded) item { DemoBanner(vm, state) }
            if (snapshot != null) {
                item { NetWorthCard(snapshot, state, nav) }
                item { MonthCard(snapshot, state, nav) }
                item { InsightBanner(vm, state, nav) }
                if (snapshot.budgets.isNotEmpty()) item { BudgetHealthCard(snapshot, state, nav) }
                item { DuesStrip(snapshot, state, nav) }
                if (snapshot.debtsDue.isNotEmpty()) item { DebtsCard(snapshot, state, nav) }
                item { GoalsStrip(snapshot, state, nav) }
                if (!assistantFirst) item { AssistantPanel(vm, state, nav, "home") }
                item { SectionHeader(s("nav_ledger"), s("view_all")) { nav.navigate("ledger") } }
                if (recent.isEmpty()) {
                    item {
                        EmptyState(
                            s("empty_generic_title"), s("add_first_transaction"),
                            s("add_transaction"), { nav.navigate("tx/new") }, icon = "＋"
                        )
                    }
                } else {
                    items(recent, key = { it.id }) { t -> TransactionRow(vm, state, t, nav) }
                }
            } else {
                item { LoadingState() }
            }
        }
    }

    if (showQuickAdd) {
        ModalBottomSheet(onDismissRequest = { showQuickAdd = false }, containerColor = MaterialTheme.colorScheme.surface) {
            QuickAddSheet(state, nav) { showQuickAdd = false }
        }
    }
}

@Composable
fun TopBar(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var showSwitcher by remember { mutableStateOf(false) }
    var showModeSheet by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(s("app_name"), style = MaterialTheme.typography.titleLarge, color = LocalThemeSpec.current.secondary.toComposeColor())
        Spacer(Modifier.weight(1f))
        // B2: user/profile switcher one tap from every screen
        Row(
            Modifier
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showSwitcher = true }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(999.dp)).background((state.activeUser?.avatarColor ?: 0L).toComposeColor()))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(state.activeUser?.name ?: "-", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                Text("${state.activeUser?.name ?: ""} · ${state.activeProfile?.name ?: ""}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ExpandMore, contentDescription = s("switch_profile"), modifier = Modifier.size(18.dp))
        }
        PrivacyEye(state.prefs.hideAmounts) { vm.setHideAmounts(!state.prefs.hideAmounts) }
        // M27 — the home overflow carries a one-tap mode toggle, so switching never needs a trip to Settings
        IconButton(
            onClick = { showModeSheet = true },
            modifier = Modifier.size(48.dp)
        ) { Icon(Icons.Filled.Tune, contentDescription = s("mode_title")) }
    }
    if (showModeSheet) {
        ModalBottomSheet(onDismissRequest = { showModeSheet = false }, containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp)) {
                Text(s("mode_title"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                LegalText(s("mode_note"))
                Spacer(Modifier.height(12.dp))
                com.abulkhair.wealthlab.ui.components.ModeSwitcher(
                    current = state.prefs.interfaceModeFor(state.prefs.activeProfileId),
                    onSelect = { vm.setInterfaceMode(it); showModeSheet = false }
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (showSwitcher) {
        ModalBottomSheet(onDismissRequest = { showSwitcher = false }, containerColor = MaterialTheme.colorScheme.surface) {
            SpaceSwitcher(vm, state, nav) { showSwitcher = false }
        }
    }
}

@Composable
fun DemoBanner(vm: AppViewModel, state: AppViewModel.UiState) {
    var confirm by remember { mutableStateOf(false) }
    WlCard(container = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Science, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(s("demo_banner"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { confirm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(s("remove_demo"), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (confirm) {
        ConfirmDialog(
            title = s("remove_demo"), body = s("confirm_delete_body"), destructive = true,
            onConfirm = { vm.removeDemo(); confirm = false }, onDismiss = { confirm = false }
        )
    }
}

@Composable
fun NetWorthCard(snapshot: ProfileSnapshot, state: AppViewModel.UiState, nav: NavHostController) {
    val spec = LocalThemeSpec.current
    WlCard(onClick = { nav.navigate("wealth") }) {
        Text(s("net_worth"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(amountText(snapshot.netWorthMinor, state.prefs.baseCurrency), style = MoneyTextStyle,
            color = if (snapshot.netWorthMinor >= 0) spec.textPrimary.toComposeColor() else MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(2.dp))
        LegalText(s("net_worth_formula"))
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            MiniStat(s("accounts"), amountText(snapshot.accountTotalMinor, state.prefs.baseCurrency), Modifier.weight(1f)) { nav.navigate("accounts") }
            MiniStat(s("assets"), amountText(snapshot.assetTotalMinor, state.prefs.baseCurrency), Modifier.weight(1f)) { nav.navigate("assets") }
            MiniStat(s("liabilities") , amountText(snapshot.liabilityTotalMinor, state.prefs.baseCurrency), Modifier.weight(1f)) { nav.navigate("debts") }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MoneyTinyTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MonthCard(snapshot: ProfileSnapshot, state: AppViewModel.UiState, nav: NavHostController) {
    val month = snapshot.month
    val spec = LocalThemeSpec.current
    WlCard(onClick = { nav.navigate("reports") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(WlTime.monthLabel(WlTime.monthOf(System.currentTimeMillis()), state.arabic, state.prefs.easternDigits),
                style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            if (month.borrowedMoneyMinor > 0) {
                Pill("${s("borrowed_money")}: ${amountText(month.borrowedMoneyMinor, state.prefs.baseCurrency)}", color = spec.secondary.toComposeColor())
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(s("month_in"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(amountText(month.earnedIncomeMinor, state.prefs.baseCurrency), style = MoneySmallTextStyle)
            }
            Column(Modifier.weight(1f)) {
                Text(s("month_out"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(amountText(month.livingExpenseMinor, state.prefs.baseCurrency), style = MoneySmallTextStyle)
            }
            Column(Modifier.weight(1f)) {
                Text(s("month_net"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(amountText(month.netCashflowMinor, state.prefs.baseCurrency, signed = true), style = MoneySmallTextStyle,
                    color = if (month.netCashflowMinor >= 0) spec.secondary.toComposeColor() else MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(8.dp))
        LegalText(s("report_separation_note"))
    }
}

@Composable
fun InsightBanner(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val insight = state.insights.firstOrNull() ?: return
    val spec = LocalThemeSpec.current
    val bg = when (insight.severity) {
        com.abulkhair.wealthlab.domain.assistant.Insight.Severity.WARN -> MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
        com.abulkhair.wealthlab.domain.assistant.Insight.Severity.GOOD -> spec.secondary.toComposeColor().copy(alpha = 0.14f)
        else -> spec.card.toComposeColor()
    }
    WlCard(container = bg, onClick = { insight.actionRoute?.let { nav.navigate(it) } }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lightbulb, contentDescription = null,
                tint = if (insight.severity == com.abulkhair.wealthlab.domain.assistant.Insight.Severity.WARN) MaterialTheme.colorScheme.error else spec.secondary.toComposeColor(),
                modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (state.arabic) insight.ar else insight.en, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun BudgetHealthCard(snapshot: ProfileSnapshot, state: AppViewModel.UiState, nav: NavHostController) {
    WlCard(onClick = { nav.navigate("budgets") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s("budget_health"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(s("view_all"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(10.dp))
        snapshot.budgets.take(3).forEach { b ->
            val cat = state.categories.firstOrNull { it.id == b.budget.categoryId }
            Column(Modifier.padding(vertical = 4.dp)) {
                Row {
                    Text(if (state.arabic) cat?.nameAr ?: cat?.name ?: "-" else cat?.name ?: "-",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text("${b.percent}%", style = MaterialTheme.typography.labelSmall,
                        color = if (b.over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                ProgressTrack(b.percent, warning = b.percent >= 80)
            }
        }
    }
}

@Composable
fun DuesStrip(snapshot: ProfileSnapshot, state: AppViewModel.UiState, nav: NavHostController) {
    val spec = LocalThemeSpec.current
    val now = System.currentTimeMillis()
    val dues = snapshot.upcomingReminders.filter { it.triggerMillis <= now + 7L * 86_400_000L }
    WlCard(onClick = { nav.navigate("reminders") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s("due_next_7"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = spec.textSecondary.toComposeColor())
        }
        if (dues.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            LegalText(if (state.arabic) "مفيش استحقاقات قريبة." else "Nothing due in the next 7 days.")
        } else {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dues.take(3).forEach { r ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .background(spec.border.toComposeColor().copy(alpha = 0.35f))
                            .clickable { r.linkedType?.let { t -> nav.navigate("details/${t.name.lowercase()}/${r.linkedId}") } }
                            .padding(8.dp)
                    ) {
                        Text(r.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(dateText(r.triggerMillis), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun DebtsCard(snapshot: ProfileSnapshot, state: AppViewModel.UiState, nav: NavHostController) {
    val total = snapshot.liabilityTotalMinor
    WlCard(onClick = { nav.navigate("debts") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s("debts_card"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(amountText(total, state.prefs.baseCurrency), style = MoneySmallTextStyle)
        }
        Spacer(Modifier.height(4.dp))
        val next = snapshot.debtsDue.firstOrNull()
        if (next != null) {
            Text("${next.counterparty} · ${amountText(next.remainingMinor, next.currencyCode)}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            next.dueDateMillis?.let { Text(s("debt_due") + ": " + dateText(it), style = MaterialTheme.typography.labelSmall) }
        }
    }
}

@Composable
fun GoalsStrip(snapshot: ProfileSnapshot, state: AppViewModel.UiState, nav: NavHostController) {
    WlCard(onClick = { nav.navigate("goals") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s("goals_strip"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(s("view_all"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        if (snapshot.goals.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            LegalText(s("goals_none"))
        } else {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                snapshot.goals.take(3).forEach { g ->
                    Column(Modifier.weight(1f).clickable { nav.navigate("details/goal/${g.goal.id}") }) {
                        DonutChart(
                            slices = listOf(ChartSlice("goal", g.goal.savedMinor.coerceAtLeast(1), 0), ChartSlice("rest", (g.goal.targetMinor - g.goal.savedMinor).coerceAtLeast(1), 3)),
                            modifier = Modifier.size(64.dp), centerLabel = null,
                            centerValue = "${g.percent}%"
                        )
                        Text(g.goal.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
fun QuickEntryBox(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var text by remember { mutableStateOf("") }
    WlCard(container = MaterialTheme.colorScheme.surfaceVariant) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(s("quick_entry_hint"), style = MaterialTheme.typography.bodySmall, maxLines = 2) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                maxLines = 2
            )
        }
        Spacer(Modifier.height(8.dp))
        Row {
            PrimaryButton(s("quick_entry_parse"), onClick = { if (text.isNotBlank()) nav.navigate("quick") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { nav.navigate("ask") }, modifier = Modifier.heightIn(min = 52.dp)) { Text(s("ask_your_data")) }
        }
    }
}

@Composable
fun AssistantPanel(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, screen: String) {
    val spec = LocalThemeSpec.current
    WlCard(onClick = { nav.navigate("assistant") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(spec.primary.toComposeColor().copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = spec.secondary.toComposeColor(), modifier = Modifier.size(18.dp)) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(s("assistant"), style = MaterialTheme.typography.titleSmall)
                Text(s("assistant_offline"), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = spec.textSecondary.toComposeColor())
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("assistant_suggestion_1", "assistant_suggestion_2").forEach { key ->
                Box(Modifier.weight(1f)) { Pill(s(key), onClick = { nav.navigate("assistant") }) }
            }
        }
        Spacer(Modifier.height(6.dp))
        LegalText(s("assistant_never_advice"))
    }
}

@Composable
fun TransactionRow(vm: AppViewModel, state: AppViewModel.UiState, t: Transaction, nav: NavHostController) {
    val spec = LocalThemeSpec.current
    val cat = state.categories.firstOrNull { it.id == t.categoryId }
    val main = cat?.let { c -> state.categories.firstOrNull { it.id == c.parentId } ?: c }
    val account = state.accounts.firstOrNull { it.id == t.accountId }
    val isOut = t.type.isOutflow
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { nav.navigate("details/transaction/${t.id}") }  // R13: rows always open details
            .background(spec.card.toComposeColor())
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                .background(if (isOut) spec.border.toComposeColor() else spec.primary.toComposeColor().copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                when (t.type) {
                    TxType.INCOME -> "↓"
                    TxType.TRANSFER -> "⇄"
                    TxType.ASSET_PURCHASE, TxType.ASSET_SALE -> "◆"
                    TxType.LOAN_GIVEN, TxType.LOAN_REPAYMENT_RECEIVED -> "↔"
                    else -> "↑"
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (isOut) spec.textSecondary.toComposeColor() else spec.secondary.toComposeColor()
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (state.arabic) main?.nameAr ?: main?.name else main?.name) ?: s(typeKey(t.type)),
                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(
                    t.note.takeIf { it.isNotBlank() },
                    account?.name,
                    dateText(t.dateMillis)
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            (if (isOut) "\u2212" else "+") + amountText(t.amountMinor, t.currencyCode),
            style = MoneySmallTextStyle,
            color = if (isOut) MaterialTheme.colorScheme.onSurface else spec.secondary.toComposeColor(),
            maxLines = 1
        )
    }
}

fun typeKey(type: TxType): String = when (type) {
    TxType.EXPENSE -> "type_expense"
    TxType.INCOME -> "type_income"
    TxType.TRANSFER -> "type_transfer"
    TxType.ASSET_PURCHASE -> "type_asset_purchase"
    TxType.ASSET_SALE -> "type_asset_sale"
    TxType.DEBT_PRINCIPAL_PAYMENT -> "type_debt_principal"
    TxType.FINANCING_COST -> "type_financing_cost"
    TxType.LOAN_GIVEN -> "type_loan_given"
    TxType.LOAN_REPAYMENT_RECEIVED -> "type_loan_received"
}

@Composable
fun QuickAddSheet(state: AppViewModel.UiState, nav: NavHostController, onDismiss: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text(s("quick_add"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        listOf(
            "quick_add_expense" to "tx/new?type=EXPENSE",
            "quick_add_income" to "tx/new?type=INCOME",
            "quick_add_transfer" to "tx/new?type=TRANSFER",
            "quick_add_gold" to "gold"
        ).forEach { (key, route) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp))
                    .clickable { onDismiss(); nav.navigate(route.split("?")[0]) }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s(key), style = MaterialTheme.typography.titleSmall)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            SecondaryButton(s("quick_entry"), onClick = { onDismiss(); nav.navigate("quick") }, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            SecondaryButton(s("repeat_last"), onClick = { onDismiss(); nav.navigate("quick") }, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun SpaceSwitcher(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController, onDismiss: () -> Unit) {
    var pinTarget by remember { mutableStateOf<User?>(null) }
    // target user -> their profiles, loaded once when the sheet opens (B2)
    var profilesByUser by remember { mutableStateOf<Map<Long, List<Long>>>(emptyMap()) }
    LaunchedEffect(state.users) {
        profilesByUser = state.users.associate { u -> u.id to vm.profilesOf(u.id).map { it.id } }
    }
    Column(Modifier.fillMaxWidth().padding(20.dp)) {
        Text(s("switch_user"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        LegalText(s("user_picker_hint"))
        Spacer(Modifier.height(12.dp))
        state.users.forEach { u ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(14.dp))
                    .clickable {
                        // B2: the switcher moves user AND profile in one tap; the profile list for the
                        // target user is read from the store, never from the currently loaded profile.
                        val target = profilesByUser[u.id]?.firstOrNull()
                        if (u.hasPin) pinTarget = u
                        else if (target != null) {
                            vm.switchSpace(u.id, target)
                            onDismiss()
                        }
                    }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(28.dp).clip(RoundedCornerShape(999.dp)).background(u.avatarColor.toComposeColor()))
                Spacer(Modifier.width(12.dp))
                Text(u.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (u.hasPin) Icon(Icons.Filled.Lock, contentDescription = s("enter_pin"), modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton(s("spaces"), onClick = { onDismiss(); nav.navigate("spaces") })
        Spacer(Modifier.height(20.dp))
    }
    // profile selection for the active user
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        if (state.profiles.isNotEmpty()) {
            Text(s("choose_profile"), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            state.profiles.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                        .clickable { vm.switchSpace(p.userId, p.id); onDismiss() }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(p.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (p.id == state.prefs.activeProfileId) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }
        SecondaryButton(s("add_profile"), onClick = { onDismiss(); nav.navigate("spaces") })
        Spacer(Modifier.height(24.dp))
    }
}

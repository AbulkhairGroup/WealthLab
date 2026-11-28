package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.ReportEngine
import com.abulkhair.wealthlab.domain.model.ReportBucket
import com.abulkhair.wealthlab.domain.model.BudgetPeriod
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M6 Wealth + M7 Reports. Both read the same [ReportEngine] numbers, so the dashboard, the widget
 * and these screens can never disagree. Borrowed money, asset sale proceeds and principal
 * repayments are reported on their own lines and never mixed into income (C2, R7).
 */
@Composable
fun WealthScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val snapshot = state.snapshot ?: run { LoadingState(); return }
    val goldTotals = remember(state.assets) {
        com.abulkhair.wealthlab.domain.engine.Gold.totals(state.assets, goldPricesOf(vm))
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader(s("nav_wealth")) { } }
        item {
            WlCard {
                Text(s("net_worth"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(amountText(snapshot.netWorthMinor, state.prefs.baseCurrency), style = MoneyTextStyle)
                Spacer(Modifier.height(4.dp))
                LegalText(s("net_worth_formula"))
            }
        }
        item {
            WlCard(onClick = { nav.navigate("accounts") }) {
                Text(s("accounts"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                state.accounts.forEach { a ->
                    StatRow(a.name, amountText(snapshot.accountBalances[a.id] ?: a.openingBalanceMinor, a.currencyCode))
                }
                Spacer(Modifier.height(4.dp))
                TotalRow(s("total"), amountText(snapshot.accountTotalMinor, state.prefs.baseCurrency))
            }
        }
        item {
            WlCard(onClick = { nav.navigate("assets") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s("assets"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                StatRow(s("gold"), amountText(goldTotals.valueMinor, state.prefs.baseCurrency), onClick = { nav.navigate("gold") })
                StatRow(s("other_assets"), amountText((snapshot.assetTotalMinor - goldTotals.valueMinor).coerceAtLeast(0), state.prefs.baseCurrency),
                    onClick = { nav.navigate("assets") })
                StatRow(s("investments_line"), amountText(state.investments.filter { !it.closed }.sumOf { it.currentValueMinor }, state.prefs.baseCurrency),
                    onClick = { nav.navigate("investments") })
                TotalRow(s("total"), amountText(snapshot.assetTotalMinor, state.prefs.baseCurrency))
            }
        }
        item {
            WlCard(onClick = { nav.navigate("debts") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s("liabilities"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                val owe = state.debts.filter { it.direction == com.abulkhair.wealthlab.domain.model.DebtDirection.OWE && !it.closed }
                val owed = state.debts.filter { it.direction == com.abulkhair.wealthlab.domain.model.DebtDirection.OWED && !it.closed }
                StatRow(s("i_owe"), amountText(owe.sumOf { it.remainingMinor }, state.prefs.baseCurrency))
                StatRow(s("owed_to_me"), amountText(owed.sumOf { it.remainingMinor }, state.prefs.baseCurrency))
                LegalText(s("receivables_not_counted"))
            }
        }
        item {
            WlCard(onClick = { nav.navigate("goals") }) {
                Text(s("goals"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                if (snapshot.goals.isEmpty()) LegalText(s("goals_none"))
                snapshot.goals.forEach { g ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { nav.navigate("details/goal/${g.goal.id}") },
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.goal.name, style = MaterialTheme.typography.bodyMedium)
                            ProgressTrack(g.percent)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("${g.percent}%", style = MoneyTinyTextStyle)
                    }
                }
            }
        }
        item {
            WlCard(onClick = { nav.navigate("gameya") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s("gameya"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(composeDigits(state.gameyas.count { it.active }.toString()), style = MoneySmallTextStyle)
                }
                Spacer(Modifier.height(4.dp))
                LegalText(s("gameya_note"))
            }
        }
    }
}

fun goldPricesOf(vm: AppViewModel): Map<Int, Long> = vm.goldPricesNow()

@Composable
fun TotalRow(label: String, value: String) {
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(value, style = MoneySmallTextStyle, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun ReportsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val context = LocalContext.current
    var months by remember { mutableStateOf(6) }
    var rangeKey by remember { mutableStateOf("month") }
    val zone = WlTime.zone()
    val range = remember(rangeKey) {
        when (rangeKey) {
            "week" -> {
                val today = WlTime.toLocalDate(System.currentTimeMillis(), zone)
                WlTime.dayRange(today.minusDays(6), zone).first..WlTime.dayRange(today, zone).last
            }
            "quarter" -> {
                val m = WlTime.monthOf(System.currentTimeMillis(), zone)
                WlTime.monthRange(m.minusMonths(2), zone).first..WlTime.monthRange(m, zone).last
            }
            "year" -> {
                val m = WlTime.monthOf(System.currentTimeMillis(), zone)
                WlTime.monthRange(m.withMonth(1), zone).first..WlTime.monthRange(m, zone).last
            }
            else -> WlTime.monthRange(WlTime.monthOf(System.currentTimeMillis(), zone), zone)
        }
    }
    val summary = remember(range, state.transactions) { vm.periodSummary(range) }
    val trend = remember(months, state.transactions) { vm.monthlyTrend(months) }
    val byCategory = remember(range, state.transactions) { vm.spendByMainCategory(range) }
    val totals = remember(range, state.transactions) { vm.bucketTotals(range) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(s("nav_reports")) {
                Row {
                    IconButton(onClick = {
                        shareText(context, vm.reportSummary(range))
                    }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.Share, contentDescription = s("share_report")) }
                    IconButton(onClick = { nav.navigate("importexport") }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Download, contentDescription = s("export"))
                    }
                }
            }
        }
        item {
            ChoiceRow(s("period"), listOf(
                "week" to s("period_week"),
                "month" to s("period_month"),
                "quarter" to s("period_quarter"),
                "year" to s("period_year")
            ), rangeKey) { rangeKey = it }
        }
        item {
            WlCard {
                Text(s("period_summary"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                StatRow(s("report_earned"), amountText(summary.earnedIncomeMinor, state.prefs.baseCurrency), emphasis = true)
                StatRow(s("report_living"), amountText(summary.livingExpenseMinor, state.prefs.baseCurrency), emphasis = true)
                StatRow(s("report_net"), amountText(summary.netCashflowMinor, state.prefs.baseCurrency, signed = true), emphasis = true,
                    valueColor = if (summary.netCashflowMinor >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                Divider(Modifier.padding(vertical = 8.dp))
                StreamNote(s("report_borrowed"), summary.borrowedMoneyMinor, state)
                StreamNote(s("report_asset_proceeds"), summary.assetSaleProceedsMinor, state)
                StreamNote(s("report_principal"), summary.principalRepaymentMinor, state)
                StreamNote(s("report_financing"), summary.financingCostMinor, state)
                StreamNote(s("report_investment"), summary.investmentOutMinor, state)
                StreamNote(s("report_loan_out"), summary.loanGivenOutMinor, state)
                StreamNote(s("report_loan_in"), summary.loanRepaymentInMinor, state)
                Spacer(Modifier.height(6.dp))
                LegalText(s("report_separation_note"))
            }
        }
        item {
            WlCard {
                Text(s("savings_rate"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${summary.savingsRatePct}%", style = MoneyTextStyle, modifier = Modifier.weight(1f))
                    ProgressTrack(summary.savingsRatePct.coerceIn(0, 100), modifier = Modifier.weight(2f))
                }
                Spacer(Modifier.height(4.dp))
                LegalText(s("savings_rate_note"))
            }
        }
        item {
            WlCard {
                Text(s("cashflow_trend"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                GroupedBarsChart(
                    labels = trend.map { WlTime.monthLabelShort(WlTime.monthOf(it.range.first), state.arabic) },
                    seriesA = trend.map { it.earnedIncomeMinor },
                    seriesB = trend.map { it.livingExpenseMinor },
                    labelA = s("income"), labelB = s("expense")
                )
                Spacer(Modifier.height(10.dp))
                TrendLineChart(
                    values = trend.map { it.netCashflowMinor },
                    labels = trend.map { WlTime.monthLabelShort(WlTime.monthOf(it.range.first), state.arabic) }
                )
            }
        }
        item {
            WlCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s("spend_by_category"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(s("tap_to_drill"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(10.dp))
                if (byCategory.isEmpty()) {
                    LegalText(s("no_spend_period"))
                } else {
                    val slices = byCategory.take(6).mapIndexed { i, c -> ChartSlice(c.name, c.totalMinor, i) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DonutChart(slices, Modifier.size(130.dp),
                            centerValue = amountText(byCategory.sumOf { it.totalMinor }, state.prefs.baseCurrency))
                        Spacer(Modifier.width(12.dp))
                        DonutLegend(slices, { amountText(it, state.prefs.baseCurrency) }) { slice ->
                            byCategory.firstOrNull { it.name == slice.label }?.categoryId?.let { nav.navigate("details/category/$it") }
                        }
                    }
                }
            }
        }
        item {
            WlCard {
                Text(s("streams"), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                ReportBucket.entries.filter { totals[it] != null }.forEach { bucket ->
                    StatRow(bucketKey(bucket), amountText(totals[bucket] ?: 0L, state.prefs.baseCurrency))
                }
            }
        }
        item {
            SecondaryButton(s("details_report"), onClick = { nav.navigate("importexport") })
        }
    }
}

@Composable
private fun StreamNote(label: String, value: Long, state: AppViewModel.UiState) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(amountText(value, state.prefs.baseCurrency), style = MoneyTinyTextStyle)
    }
}

fun bucketKey(bucket: ReportBucket): String = when (bucket) {
    ReportBucket.EARNED_INCOME -> "report_earned"
    ReportBucket.BORROWED_MONEY -> "report_borrowed"
    ReportBucket.ASSET_SALE_PROCEEDS -> "report_asset_proceeds"
    ReportBucket.LIVING_EXPENSE -> "report_living"
    ReportBucket.PRINCIPAL_REPAYMENT -> "report_principal"
    ReportBucket.FINANCING_COST -> "report_financing"
    ReportBucket.INVESTMENT_OUT -> "report_investment"
    ReportBucket.LOAN_GIVEN_OUT -> "report_loan_out"
    ReportBucket.LOAN_REPAYMENT_IN -> "report_loan_in"
    // R7: transfers are neutral and unclassified money is flagged, never merged into a headline
    ReportBucket.TRANSFER_NEUTRAL -> "report_transfer"
    ReportBucket.UNCLASSIFIED -> "report_unclassified"
}

fun shareText(context: android.content.Context, text: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    context.startActivity(android.content.Intent.createChooser(intent, null))
}

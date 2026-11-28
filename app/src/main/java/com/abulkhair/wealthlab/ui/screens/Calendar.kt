package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import com.abulkhair.wealthlab.domain.engine.CalendarReportEngine
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*
import java.time.LocalDate

/**
 * M25 — Calendar Reports.
 *
 * The calendar IS a report surface: every cell carries that day's earned income, living expense and
 * net worth as-of that day (borrowed money is never folded into either, per R7), and the panel below
 * reports the selected range. All numbers come from [CalendarReportEngine], which reads the same
 * [com.abulkhair.wealthlab.domain.engine.ReportEngine] bucketing the dashboard uses — the two screens
 * cannot disagree.
 *
 * Range selector: Day, Week, Month, Period (the user's own salary-to-salary span), Quarter, Year,
 * YTD, All Time, Custom. A filter from M24 (when active) is applied to the calendar's numbers too.
 */
@Composable
fun CalendarReportScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val profileId = state.prefs.activeProfileId
    var kind by remember { mutableStateOf(CalendarReportEngine.RangeKind.MONTH) }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var customStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }

    val engine = remember(profileId, state.prefs.baseCurrency) { vm.calendarEngine() }
    val span = remember(state.prefs.periodStartEpochDay, state.prefs.periodEndEpochDay) { vm.periodSpan() }
    val range = remember(kind, anchor, customStart, customEnd, span) {
        engine.range(
            kind = kind,
            anchor = anchor,
            periodStart = span?.first,
            customStart = customStart,
            customEnd = customEnd
        )
    }
    // manual gold prices come from settings (never the network) so the cell math is reproducible
    val gold = remember(profileId) { vm.goldPricesNow() }
    val report = remember(range, state.transactions, state.assets, state.debts) {
        engine.report(profileId, range, prices = gold)
    }

    SubScreen("calendar", nav) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ---- range selector (9 kinds, horizontally scrollable so every option stays reachable)
            Row(Modifier.horizontalScrollRow()) {
                CalendarReportEngine.RangeKind.entries.forEach { k ->
                    Pill(
                        text = s("range_${k.key}"),
                        selected = k == kind,
                        onClick = { kind = k; selectedDay = null }
                    )
                    Spacer(Modifier.width(6.dp))
                }
            }

            // ---- period navigation: previous/next anchor, plus the custom/period editors
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { anchor = shift(anchor, kind, -1) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("‹") }
                Text(
                    rangeLabel(range),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                TextButton(onClick = { anchor = shift(anchor, kind, +1) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("›") }
            }

            if (kind == CalendarReportEngine.RangeKind.PERIOD && span == null) {
                // honesty: the Period range has no span yet, so say how to set one instead of faking it
                WlCard {
                    LegalText(s("period_not_set"))
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(s("period_set_month"), onClick = {
                        val start = LocalDate.now().withDayOfMonth(25)
                        val end = start.plusMonths(1).minusDays(1)
                        vm.setPeriodSpan(start.toEpochDay(), end.toEpochDay())
                    })
                }
            }
            if (kind == CalendarReportEngine.RangeKind.CUSTOM) {
                WlCard {
                    DateField(s("from"), WlTime.startOfDayMillis(customStart), { customStart = WlTime.toLocalDate(it) })
                    Spacer(Modifier.height(8.dp))
                    DateField(s("to"), WlTime.startOfDayMillis(customEnd), { customEnd = WlTime.toLocalDate(it) })
                }
            }

            // ---- the range panel: the R7-separated totals + net worth delta
            WlCard {
                SectionHeader(s("range_total"))
                ReportLine(s("report_earned"), amountText(report.earnedIncomeMinor, state.prefs.baseCurrency))
                ReportLine(s("report_living"), amountText(report.livingExpenseMinor, state.prefs.baseCurrency))
                ReportLine(s("report_borrowed"), amountText(report.borrowedMoneyInMinor, state.prefs.baseCurrency))
                ReportLine(s("report_lent"), amountText(report.borrowedMoneyOutMinor, state.prefs.baseCurrency))
                ReportLine(s("net_cashflow"), amountText(report.netCashflowMinor, state.prefs.baseCurrency, signed = true))
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                ReportLine(s("net_worth_start"), amountText(report.openingNetWorthMinor, state.prefs.baseCurrency))
                ReportLine(s("net_worth_end"), amountText(report.closingNetWorthMinor, state.prefs.baseCurrency))
                ReportLine(s("net_worth_delta"), amountText(report.netWorthDeltaMinor, state.prefs.baseCurrency, signed = true))
                Spacer(Modifier.height(6.dp))
                // the basis is always labelled: manual price history vs the current gold/asset price
                LegalText(s("valuation_${report.valuationBasis.key}"))
            }

            if (report.topCategories.isNotEmpty()) {
                WlCard {
                    SectionHeader(s("top_categories"))
                    report.topCategories.take(5).forEach { c ->
                        ReportLine(c.name, amountText(c.totalMinor, state.prefs.baseCurrency),
                            onClick = c.transactionIds.firstOrNull()?.let { id -> { nav.navigate("transaction/$id") } })
                    }
                }
            }

            // ---- the day grid: every cell shows earned / living / net worth for that day
            WlCard {
                SectionHeader(s("per_day"))
                Row(Modifier.fillMaxWidth()) {
                    listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun").forEach { d ->
                        Text(
                            s("weekday_$d"), style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                gridDays(range).chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                val cell = report.perDay.firstOrNull { it.date == date }
                                DayBox(
                                    date = date,
                                    earned = cell?.earnedIncomeMinor ?: 0L,
                                    living = cell?.livingExpenseMinor ?: 0L,
                                    borrowed = cell?.borrowedInMinor ?: 0L,
                                    netWorth = cell?.netWorthMinor,
                                    currency = state.prefs.baseCurrency,
                                    selected = selectedDay == date,
                                    onClick = { selectedDay = if (selectedDay == date) null else date }
                                )
                            }
                        }
                    }
                }
            }

            // ---- daily detail for the tapped day (transactions + net-worth delta)
            val day = selectedDay
            if (day != null) {
                val detail = remember(day, state.transactions) { engine.dayDetail(profileId, day, prices = gold) }
                WlCard {
                    SectionHeader(WlTime.formatDate(WlTime.startOfDayMillis(day), state.arabic, state.prefs.easternDigits))
                    ReportLine(s("net_worth_delta"), amountText(detail.netWorthDeltaMinor, state.prefs.baseCurrency, signed = true))
                    Spacer(Modifier.height(6.dp))
                    if (detail.transactions.isEmpty()) {
                        LegalText(s("no_transactions_day"))
                    } else {
                        // R13: every row opens the record it belongs to
                        detail.transactions.forEach { t ->
                            ReportLine(
                                label = t.note.ifBlank { s("transaction") },
                                value = amountText(t.amountMinor, t.currencyCode, signed = t.type.isInflow),
                                onClick = { nav.navigate("transaction/${t.id}") }
                            )
                        }
                    }
                }
            }

            if (state.prefs.hijriEnabled) LegalText(WlTime.hijriLabel(System.currentTimeMillis(), state.arabic, state.prefs.easternDigits) ?: "")
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text(value, style = MoneySmallTextStyle, maxLines = 1)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DayBox(
    date: LocalDate,
    earned: Long,
    living: Long,
    borrowed: Long,
    netWorth: Long?,
    currency: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val hasData = earned != 0L || living != 0L || borrowed != 0L
    Column(
        Modifier.weight(1f).aspectRatio(0.78f).padding(1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
                    !hasData -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                }
            )
            .clickable(onClick = onClick)
            .padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(composeDigits(date.dayOfMonth.toString()), style = MaterialTheme.typography.labelMedium)
        // three micro-lines: earned (top), living (bottom) and net worth as-of that day
        if (earned != 0L) Text("+" + compact(earned), style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = MaterialTheme.colorScheme.primary)
        if (living != 0L) Text("−" + compact(living), style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = MaterialTheme.colorScheme.error)
        if (borrowed != 0L) Text("↔" + compact(borrowed), style = MaterialTheme.typography.labelSmall, maxLines = 1,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (netWorth != null && hasData) Text(compact(netWorth), style = MaterialTheme.typography.labelSmall,
            maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Short number for a 40dp-tall cell: 12.5k / 1.2m, digits follow the user's numeral style. */
private fun compact(minor: Long): String {
    val abs = kotlin.math.abs(minor)
    val text = when {
        abs >= 1_000_000_00L -> String.format(java.util.Locale.US, "%.1fm", minor / 1_000_000.0)
        abs >= 1_000_00L -> String.format(java.util.Locale.US, "%.1fk", minor / 1_000.0)
        else -> (minor / 100).toString()
    }
    return com.abulkhair.wealthlab.ui.theme.composeDigits(text)
}

/** Every day the grid must draw: the range's days, padded to whole weeks starting Monday. */
private fun gridDays(range: CalendarReportEngine.DateRange): List<LocalDate?> {
    val days = generateSequence(range.start) { d -> d.plusDays(1) }.takeWhile { it <= range.endInclusive }.toList()
    val leading = (days.first().dayOfWeek.value + 6) % 7      // Monday = 0
    val padded = List(leading) { null } + days
    val trailing = (7 - padded.size % 7) % 7
    return padded + List(trailing) { null }
}

private fun rangeLabel(range: CalendarReportEngine.DateRange): String =
    WlTime.formatDate(WlTime.startOfDayMillis(range.start), false) + " – " +
        WlTime.formatDate(WlTime.startOfDayMillis(range.endInclusive), false)

/** Anchor stepping per range kind: a day moves a day, a quarter three months, YTD/All Time stay put. */
private fun shift(anchor: LocalDate, kind: CalendarReportEngine.RangeKind, direction: Long): LocalDate = when (kind) {
    CalendarReportEngine.RangeKind.DAY -> anchor.plusDays(direction)
    CalendarReportEngine.RangeKind.WEEK -> anchor.plusWeeks(direction)
    CalendarReportEngine.RangeKind.MONTH -> anchor.plusMonths(direction)
    CalendarReportEngine.RangeKind.PERIOD -> anchor.plusMonths(direction)
    CalendarReportEngine.RangeKind.QUARTER -> anchor.plusMonths(3 * direction)
    CalendarReportEngine.RangeKind.YEAR -> anchor.plusYears(direction)
    CalendarReportEngine.RangeKind.CUSTOM -> anchor.plusDays(direction)
    // YTD and All Time are defined relative to "now", so there is nothing to step
    CalendarReportEngine.RangeKind.YTD, CalendarReportEngine.RangeKind.ALL_TIME -> anchor
}

/** One-line horizontal scroller for the range chips. */
@Composable
private fun Modifier.horizontalScrollRow(): Modifier = this.horizontalScroll(rememberScrollState())

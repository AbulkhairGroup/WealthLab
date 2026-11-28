package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.domain.assistant.Answer
import com.abulkhair.wealthlab.domain.assistant.QuickDraft
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * The offline assistant (M19–M22). It is a deterministic question → answer engine over the local
 * database: no model, no network, no guesses. Every answer shows its working, offers drill-downs to
 * the transactions behind the number, and never leaves the device. Suggestions come from the
 * question catalogue (Q1–Q12) rather than being invented per session.
 */
@Composable
fun AssistantChatScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var input by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(listOf<Answer>()) }
    var question by remember { mutableStateOf("") }
    val suggestions = listOf(
        "assistant_q_networth", "assistant_q_spent_month", "assistant_q_debts", "assistant_q_gold",
        "assistant_q_budget", "assistant_q_goals"
    )

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            BackRow(s("nav_home")) { nav.popBackStack() }
            Text(s("assistant"), style = MaterialTheme.typography.headlineSmall)
            LegalText(s("assistant_offline"))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                WlCard {
                    Text(s("try_asking"), style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { key ->
                            Pill(s(key), onClick = { question = s(key); history = history + vm.ask(s(key)) })
                        }
                    }
                }
            }
            items(history.size) { i ->
                val answer = history[history.size - 1 - i]
                AnswerCard(answer, state, nav) { id -> nav.navigate("details/transaction/$id") }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(s("ask_placeholder"), style = MaterialTheme.typography.bodySmall) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    if (input.isNotBlank()) { history = history + vm.ask(input); input = "" }
                })
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = { if (input.isNotBlank()) { history = history + vm.ask(input); input = "" } },
                modifier = Modifier.size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = s("send"),
                    tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

@Composable
fun AnswerCard(answer: Answer, state: AppViewModel.UiState, nav: NavHostController, onDrill: (Long) -> Unit) {
    WlCard {
        Text(answer.headline(state.arabic), style = MaterialTheme.typography.titleSmall)
        if (answer.breakdown.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            answer.breakdown.forEach { row ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp)
                        .clickable { row.drillIds.firstOrNull()?.let(onDrill) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (state.arabic) row.labelAr else row.labelEn, style = MaterialTheme.typography.bodySmall)
                        val note = if (state.arabic) row.noteAr else row.noteEn
                        if (note != null) Text(note, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        row.valueText ?: row.valueMinor?.let { amountText(it, answer.currency) } ?: "",
                        style = if (row.emphasis) MoneySmallTextStyle else MoneyTinyTextStyle
                    )
                }
            }
        }
        if (answer.chart.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            val slices = answer.chart.take(6).mapIndexed { i, entry -> ChartSlice(entry.first, entry.second, i) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(slices, Modifier.size(110.dp))
                Spacer(Modifier.width(10.dp))
                DonutLegend(slices, { amountText(it, answer.currency) })
            }
        }
        if (answer.isProjection) {
            Spacer(Modifier.height(6.dp))
            Text(s("projection_badge"), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary)
        }
        if (answer.missingData) {
            Spacer(Modifier.height(6.dp))
            Text(s("missing_data"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
        if (answer.actionHint != null) {
            Spacer(Modifier.height(6.dp))
            LegalText(answer.actionHint)
        }
        Spacer(Modifier.height(8.dp))
        Text(s("assistant_never_advice"), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Q1–Q12 "ask your data" screen: a fixed grid of questions with the answer inline. */
@Composable
fun AskDataScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val questions = listOf(
        "assistant_q_networth", "assistant_q_assets", "assistant_q_debts", "assistant_q_income_month",
        "assistant_q_spent_month", "assistant_q_top_categories", "assistant_q_budget", "assistant_q_goals",
        "assistant_q_gold", "assistant_q_gameya", "assistant_q_balances", "assistant_q_afford"
    )
    var open by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf<Answer?>(null) }
    SubScreen("ask_your_data", nav) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { LegalText(s("ask_your_data_sub")) }
            item {
                if (answer != null) AnswerCard(answer!!, state, nav) { id -> nav.navigate("details/transaction/$id") }
            }
            items(12) { i ->
                val key = questions[i]
                WlCard(onClick = { answer = vm.ask(s(key)); open = key }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s(key), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(if (open == key) "−" else "+", style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/**
 * Quick entry (M21): one line of Egyptian Arabic or English becomes a draft. Nothing is saved until
 * the user confirms, missing data is shown explicitly, and the app learns the alias afterwards.
 */
@Composable
fun QuickEntryScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var text by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf<QuickDraft?>(null) }
    var accountId by remember { mutableStateOf(state.accounts.firstOrNull()?.id ?: 0L) }
    var categoryId by remember { mutableStateOf(0L) }
    var subId by remember { mutableStateOf(0L) }
    val examples = listOf(
        "quick_example_1", "quick_example_2", "quick_example_3", "quick_example_4"
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BackRow(s("nav_home")) { nav.popBackStack() }
        Text(s("quick_entry"), style = MaterialTheme.typography.headlineSmall)
        LegalText(s("quick_entry_sub"))
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            label = { Text(s("quick_entry_hint")) },
            modifier = Modifier.fillMaxWidth(), minLines = 2,
            shape = RoundedCornerShape(16.dp)
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            examples.forEach { key -> Pill(s(key), onClick = { text = s(key) }) }
        }
        PrimaryButton(s("parse"), enabled = text.isNotBlank(), onClick = {
            draft = vm.parseQuickEntry(text)
            accountId = draft?.accountId ?: accountId
            categoryId = draft?.categoryId ?: 0L
            subId = draft?.subCategoryId ?: 0L
        })
        draft?.let { d ->
            WlCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s(if (d.type == com.abulkhair.wealthlab.domain.model.TxType.INCOME) "type_income" else "type_expense"),
                        style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(amountText(d.amountMinor, d.currencyCode), style = MoneySmallTextStyle)
                }
                Spacer(Modifier.height(8.dp))
                StatRow(s("category"), listOf(d.categoryLabelEn, d.subCategoryLabelEn).filter { it.isNotBlank() }.joinToString(" › "))
                StatRow(s("confidence"), d.confidence.toString() + "%")
                if (d.missing.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(s("missing") + ": " + d.missing.joinToString(", "), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(10.dp))
                PickerField(s("account"), state.accounts.map { it.id to it.name }, accountId, { accountId = it })
                Spacer(Modifier.height(10.dp))
                PickerField(s("category"), listOf(0L to s("none")) + state.mainCategories(
                    if (d.type == com.abulkhair.wealthlab.domain.model.TxType.INCOME) com.abulkhair.wealthlab.domain.model.CategoryKind.INCOME
                    else com.abulkhair.wealthlab.domain.model.CategoryKind.EXPENSE
                ).map { it.id to (if (state.arabic) it.nameAr ?: it.name else it.name) }, categoryId, { categoryId = it })
                Spacer(Modifier.height(12.dp))
                PrimaryButton(s("save"), enabled = d.amountMinor > 0 && accountId != 0L, onClick = {
                    vm.recordDraft(d.copy(accountId = accountId, categoryId = categoryId.takeIf { it != 0L } ?: d.categoryId)) { result ->
                        if (result != null) {
                            vm.learnQuickEntry(d, categoryId.takeIf { it != 0L }, subId.takeIf { it != 0L })
                            nav.popBackStack()
                        }
                    }
                })
                Spacer(Modifier.height(6.dp))
                SupportLine(s("quick_learn_note"))
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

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
import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M29 — the calculator's own screen: the same evaluator the inline fields use, plus the per-profile
 * history and the named saved calculations («حساباتي المحفوظة») with re-apply.
 *
 * The evaluator is BigDecimal-only: no floating point error ever reaches a stored amount, and both
 * Eastern and Western digits with , / . separators are accepted inside a single expression.
 */
@Composable
fun CalculatorScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var expression by remember { mutableStateOf("") }
    var saveName by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(vm.savedCalculations()) }
    val scale = 2

    val outcome = remember(expression) { ExpressionEvaluator.evaluate(expression) }

    SubScreen("calculator", nav) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LegalText(s("calculator_hint"))

            // the expression field: digits + operators, Eastern digits converted on the fly
            FilledField(
                value = expression,
                onChange = { raw ->
                    expression = com.abulkhair.wealthlab.core.money.ArabicNumerals.toWestern(raw)
                        .filter { it.isDigit() || it in "+-*/%×÷()." }
                        .replace('×', '*').replace('÷', '/')
                },
                label = s("calculator"),
                keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal
            )

            // live preview / inline error, never a crash
            WlCard {
                when (outcome) {
                    is ExpressionEvaluator.Outcome.Ok -> {
                        val minor = outcome.result.minorUnits(scale)
                        Text(
                            amountText(minor, state.prefs.baseCurrency),
                            style = MaterialTheme.typography.headlineMedium
                        )
                        LegalText(s("calc_rounding_note"))
                        Spacer(Modifier.height(8.dp))
                        FilledField(saveName, { saveName = it }, s("name_optional"))
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryButton(s("save_calculation"), onClick = {
                                vm.saveCalculation(outcome.result.expression, minor, saveName.ifBlank { null })
                                saveName = ""
                                saved = vm.savedCalculations()
                            }, modifier = Modifier.weight(1f))
                            SecondaryButton(s("clear"), onClick = { expression = "" }, modifier = Modifier.weight(1f))
                        }
                    }
                    is ExpressionEvaluator.Outcome.Failed ->
                        Text(s(outcome.error.key), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium)
                }
            }

            SectionHeader(composeDigits(saved.size.toString()) + " " + s("saved_calculations"))
            if (saved.isEmpty()) {
                WlCard { EmptyState(s("no_saved_calculations"), s("no_saved_calculations_sub"), icon = "=") }
            }
            saved.forEach { c ->
                WlCard {
                    Text(c.name ?: c.expression, style = MaterialTheme.typography.titleSmall)
                    LegalText(c.expression + " = " + amountText(c.resultMinor, c.currencyCode ?: state.prefs.baseCurrency))
                    LegalText(WlTime.formatDateTime(c.createdAt, state.arabic, state.prefs.easternDigits))
                    Spacer(Modifier.height(6.dp))
                    Row {
                        // re-apply: the expression returns to the field, never silently re-stamped
                        TextButton(onClick = { expression = c.expression }) { Text(s("reopen")) }
                        TextButton(onClick = {
                            // "edit into a new expression": seed the field with the old math
                            expression = "(" + c.expression + ")"
                        }) { Text(s("edit_as_new")) }
                        TextButton(onClick = { vm.deleteSavedCalculation(c.id); saved = saved.filterNot { it.id == c.id } }) {
                            Text(s("delete"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

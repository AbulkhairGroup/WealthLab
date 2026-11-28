package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.ui.theme.*
import java.math.BigDecimal

/** Small form/​layout helpers shared by every screen: all inputs are ≥48dp, bilingual, RTL-safe. */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(titleKey: String, nav: NavHostController, floatingAction: (@Composable () -> Unit)? = null,
              content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s(titleKey), maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = s("back"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = { floatingAction?.invoke() },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad -> content(pad) }
}

@Composable
fun FilledField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    suffix: String? = null,
    supporting: String? = null,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        suffix = if (suffix != null) ({ Text(suffix, style = MaterialTheme.typography.labelMedium) }) else null,
        supportingText = if (supporting != null) ({ Text(supporting, style = MaterialTheme.typography.labelSmall) }) else null
    )
}

/**
 * M29 — the amount input IS the inline calculator.
 *
 * Every numeric field in the app uses this, so the behaviour is identical in a transaction, a budget,
 * a goal deposit, a gold price or a debt repayment:
 *  - the user may type a plain number, or an expression with + − × ÷ % and parentheses,
 *  - the live result previews under the field as they type,
 *  - an expression is committed as its RESULT (the field never stores "50+30"; the calc history and
 *    the record's details keep the expression, which is what "the applied expression is visible" means),
 *  - errors are inline sentences, never crashes, and the field keeps what the user typed.
 *
 * Decimal safety: [com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator] is BigDecimal-only and
 * rounds once, into the field's minor units.
 */
@Composable
fun AmountField(
    value: String,
    onChange: (String) -> Unit,
    currency: String,
    label: String = s("amount"),
    /** gold grams are 3dp; money is 2dp (see Money.scaleOf) */
    scale: Int = 2,
    /** called when an expression is confirmed, so the caller can keep the calculation history */
    onCalculation: ((expression: String, resultMinor: Long) -> Unit)? = null
) {
    var errorKey by remember { mutableStateOf<String?>(null) }
    val isExpression = value.any { it in "+-*/%×÷()" }

    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            // keep everything the calculator understands: digits, operators, parens, separators.
            // Eastern digits are converted so the preview and the value always agree.
            val western = com.abulkhair.wealthlab.core.money.ArabicNumerals.toWestern(raw)
            val cleaned = western.filter { c ->
                c.isDigit() || c in "+-*/%×÷()." || c == ' ' || c == '٫' || c == '،'
            }
            errorKey = null
            onChange(cleaned)
        },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        suffix = { Text(currency, style = MaterialTheme.typography.labelMedium) },
        trailingIcon = {
            // one tap converts "50+30" into "80" — the calculator's "=" without leaving the field
            if (isExpression) {
                IconButton(
                    modifier = Modifier.size(48.dp),
                    onClick = {
                        when (val outcome = com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.evaluate(value)) {
                            is com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.Outcome.Ok -> {
                                val minor = outcome.result.minorUnits(scale)
                                onCalculation?.invoke(outcome.result.expression, minor)
                                onChange(java.math.BigDecimal.valueOf(minor).movePointLeft(scale)
                                    .stripTrailingZeros().toPlainString())
                                errorKey = null
                            }
                            is com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.Outcome.Failed ->
                                errorKey = outcome.error.key
                        }
                    }
                ) { Text("=", style = MaterialTheme.typography.titleMedium) }
            }
        },
        supportingText = {
            when {
                errorKey != null -> Text(s(errorKey!!), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall)
                isExpression -> {
                    when (val outcome = com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.evaluate(value)) {
                        is com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.Outcome.Ok -> {
                            val minor = outcome.result.minorUnits(scale)
                            Text("= " + Money.format(minor, currency, LocalEasternDigits.current, LocalIsArabic.current),
                                style = MaterialTheme.typography.labelSmall)
                        }
                        is com.abulkhair.wealthlab.domain.calc.ExpressionEvaluator.Outcome.Failed ->
                            Text(s(outcome.error.key), color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.labelSmall)
                    }
                }
                else -> {
                    val minor = Money.fromDecimal(value.toBigDecimalOrNull() ?: BigDecimal.ZERO, currency)
                    if (minor > 0) Text(Money.format(minor, currency, LocalEasternDigits.current, LocalIsArabic.current),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    )
}

fun String.toMinor(currency: String): Long =
    Money.fromDecimal(this.toBigDecimalOrNull() ?: BigDecimal.ZERO, currency)

fun Long.toInput(): String =
    if (this == 0L) "" else BigDecimal.valueOf(this).movePointLeft(2).stripTrailingZeros().toPlainString()

/** A dropdown with a 48dp row per option (used for accounts, categories, currencies, repeat rules). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> PickerField(
    label: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = s("choose")
) {
    var open by remember { mutableStateOf(false) }
    val current = options.firstOrNull { it.first == selected }?.second
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = current ?: "",
            onValueChange = {},
            readOnly = true,
            enabled = false,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            modifier = Modifier.fillMaxWidth().clickable { open = true },
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        // transparent overlay captures the tap even when the field is disabled
        Box(Modifier.matchParentSize().clickable { open = true })
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScrollable()) {
                    options.forEach { (value, text) ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onSelect(value); open = false }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            if (value == selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) { Text(s("cancel")) }
            }
        )
    }
}

@Composable
fun Modifier.verticalScrollable(): Modifier = this.then(
    Modifier.verticalScroll(rememberScrollState())
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, millis: Long, onChange: (Long) -> Unit) {
    var show by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = WlTime.formatDate(millis, LocalIsArabic.current, LocalEasternDigits.current),
            onValueChange = {}, readOnly = true, enabled = false, label = { Text(label) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        )
        Box(Modifier.matchParentSize().clickable { show = true })
    }
    if (show) {
        val state = rememberDatePickerState(initialSelectedDateMillis = millis)
        DatePickerDialog(
            onDismissRequest = { show = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(it) }
                    show = false
                }) { Text(s("done")) }
            },
            dismissButton = { TextButton(onClick = { show = false }) { Text(s("cancel")) } }
        ) { DatePicker(state = state) }
    }
}

@Composable
fun ChoiceRow(label: String, options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, text) ->
                Box(Modifier.weight(1f)) {
                    com.abulkhair.wealthlab.ui.components.Pill(text, onClick = { onSelect(value) }, selected = value == selected)
                }
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.heightIn(min = 48.dp))
    }
}

@Composable
fun BackRow(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

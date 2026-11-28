package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.abulkhair.wealthlab.core.text.Strings
import com.abulkhair.wealthlab.security.PinHasher
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*
import java.math.BigDecimal

/**
 * M1 onboarding: at most four screens, skippable, resumable (A1, A9), with the disclaimer shown once
 * with a fixed accept button (A6), a live language/digit preview (A2) and a one-tap demo (A3).
 */
@Composable
fun OnboardingScreen(vm: AppViewModel, state: AppViewModel.UiState) {
    val startStep = state.prefs.onboardingStep.coerceIn(0, 3)
    var step by remember { mutableStateOf(startStep) }
    var arabic by remember { mutableStateOf(if (state.prefs.languageMode == "system") java.util.Locale.getDefault().language == "ar" else state.prefs.languageMode == "ar") }
    var eastern by remember { mutableStateOf(state.prefs.digitStyle == "eastern") }
    var currency by remember { mutableStateOf(state.prefs.baseCurrency) }
    var userName by remember { mutableStateOf("") }
    var profileName by remember { mutableStateOf("") }
    var accountName by remember { mutableStateOf("") }
    var accepted by remember { mutableStateOf(state.prefs.disclaimerAccepted) }
    var withDemo by remember { mutableStateOf(false) }
    // M27 — chosen during onboarding with a live preview; defaults to Full Mode
    var mode by remember { mutableStateOf(com.abulkhair.wealthlab.domain.modes.InterfaceMode.FULL) }
    val spec = LocalThemeSpec.current

    // the live preview must follow the toggles immediately (A2)
    LaunchedEffect(arabic, eastern) {
        vm.setLanguage(if (arabic) "ar" else "en")
        vm.setDigits(if (eastern) "eastern" else "western")
    }
    LaunchedEffect(step) { vm.resumeOnboardingStep(step) }

    WealthLabTheme(spec = state.theme, arabic = arabic, easternDigits = eastern) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().padding(20.dp)) {
                // progress dots (A1: never more than 4)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    (0..3).forEach { i ->
                        Box(
                            Modifier
                                .padding(horizontal = 4.dp)
                                .size(width = if (i == step) 24.dp else 8.dp, height = 8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (i == step) spec.primary.toComposeColor() else spec.border.toComposeColor())
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    when (step) {
                        0 -> StepLanguage(arabic, eastern, { arabic = it }, { eastern = it })
                        1 -> StepSpace(userName, profileName, accountName, currency,
                            { userName = it }, { profileName = it }, { accountName = it }, { currency = it })
                        2 -> StepMode(mode) { mode = it }
                        // M1's fourth screen: disclaimer acceptance AND the Start Fresh / Explore Demo
                        // choice, in that order — acceptance gates the finish button
                        else -> StepFinish(accepted, withDemo, { accepted = it }, { withDemo = it })
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (step > 0) {
                        TextButton(onClick = { step-- }, modifier = Modifier.heightIn(min = 48.dp)) { Text(s("back")) }
                    }
                    Spacer(Modifier.weight(1f))
                    if (step < 3) {
                        TextButton(onClick = { step++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(s("skip"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (step < 3) step++ else vm.completeOnboarding(
                                userName, profileName, accountName, currency, arabic, eastern, withDemo, mode
                            )
                        },
                        enabled = step < 3 || accepted,
                        modifier = Modifier.heightIn(min = 52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(if (step < 3) s("continue") else s("ob_finish"))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepLanguage(arabic: Boolean, eastern: Boolean, onArabic: (Boolean) -> Unit, onEastern: (Boolean) -> Unit) {
    val spec = LocalThemeSpec.current
    Text(s("ob_title"), style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(6.dp))
    Text(s("ob_sub"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(24.dp))
    WlCard {
        Text(s("ob_lang_title"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            LangChoice("English", !arabic, Modifier.weight(1f)) { onArabic(false) }
            Spacer(Modifier.width(8.dp))
            LangChoice("العربية", arabic, Modifier.weight(1f)) { onArabic(true) }
        }
        Spacer(Modifier.height(16.dp))
        Text(s("ob_digits"), style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            LangChoice(s("digits_western"), !eastern, Modifier.weight(1f)) { onEastern(false) }
            Spacer(Modifier.width(8.dp))
            LangChoice(s("digits_eastern"), eastern, Modifier.weight(1f)) { onEastern(true) }
        }
        Spacer(Modifier.height(16.dp))
        // live preview with the real money formatter
        Text(
            com.abulkhair.wealthlab.core.money.Money.format(125_000L, "EGP", eastern, arabic),
            style = MoneyTextStyle, color = spec.secondary.toComposeColor()
        )
        Spacer(Modifier.height(4.dp))
        Text(s("ob_lang_preview"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LangChoice(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val spec = LocalThemeSpec.current
    Box(
        modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) spec.primary.toComposeColor() else spec.card.toComposeColor())
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall,
            color = if (selected) ThemeEngine.readableText(spec.primary, spec).toComposeColor() else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun StepSpace(
    userName: String, profileName: String, accountName: String, currency: String,
    onUser: (String) -> Unit, onProfile: (String) -> Unit, onAccount: (String) -> Unit, onCurrency: (String) -> Unit
) {
    Text(s("ob_space_title"), style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(6.dp))
    Text(s("ob_space_body"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(20.dp))
    WlCard {
        OutlinedTextField(
            value = userName, onValueChange = onUser, label = { Text(s("ob_name")) },
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = profileName, onValueChange = onProfile, label = { Text(s("ob_profile_name")) },
            placeholder = { Text(if (LocalIsArabic.current) "شخصي" else "Personal") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = accountName, onValueChange = onAccount, label = { Text(s("ob_account_name")) },
            placeholder = { Text(if (LocalIsArabic.current) "نقدي" else "Cash") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(s("ob_base_currency"), style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.height(8.dp))
        Row {
            listOf("EGP", "USD", "EUR", "SAR").forEach { code ->
                Box(Modifier.padding(end = 8.dp)) {
                    Pill(code, onClick = { onCurrency(code) }, selected = currency == code)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        LegalText(s("space_isolated"))
    }
    Spacer(Modifier.height(12.dp))
    WlCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(10.dp))
            Text(s("privacy_line"), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun StepDemo(withDemo: Boolean, onChange: (Boolean) -> Unit) {
    val spec = LocalThemeSpec.current
    Text(s("ob_title"), style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(6.dp))
    Text(s("demo_explain"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(20.dp))
    WlCard(onClick = { onChange(true) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (withDemo) spec.primary.toComposeColor() else spec.border.toComposeColor()),
                contentAlignment = Alignment.Center
            ) { if (withDemo) Icon(Icons.Filled.Check, contentDescription = null, tint = spec.background.toComposeColor(), modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(s("explore_demo"), style = MaterialTheme.typography.titleSmall)
                Text(s("demo_explain"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    WlCard(onClick = { onChange(false) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(20.dp).clip(RoundedCornerShape(6.dp))
                    .background(if (!withDemo) spec.primary.toComposeColor() else spec.border.toComposeColor()),
                contentAlignment = Alignment.Center
            ) { if (!withDemo) Icon(Icons.Filled.Check, contentDescription = null, tint = spec.background.toComposeColor(), modifier = Modifier.size(14.dp)) }
            Spacer(Modifier.width(12.dp))
            Text(s("start_fresh"), style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** M1 screen 4 + M27's mode already chosen: disclaimer, then fresh-vs-demo. */
@Composable
private fun StepFinish(
    accepted: Boolean,
    withDemo: Boolean,
    onAccepted: (Boolean) -> Unit,
    onDemo: (Boolean) -> Unit
) {
    StepDisclaimer(accepted, onAccepted)
    Spacer(Modifier.height(12.dp))
    StepDemo(withDemo, onDemo)
}

@Composable
private fun StepDisclaimer(accepted: Boolean, onAccepted: (Boolean) -> Unit) {
    Text(s("ob_disclaimer_title"), style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(16.dp))
    WlCard {
        Text(s("disclaimer_title"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        // shown VERBATIM in both languages (Section 13)
        Text(Strings.en("disclaimer_en"), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
        Spacer(Modifier.height(14.dp))
        Text(Strings.ar("disclaimer_en"), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        LegalText(s("disclaimer_note"))
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = { onAccepted(!accepted) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
        )) {
        Text(if (accepted) s("accept") + " ✓" else s("accept"), style = MaterialTheme.typography.titleSmall)
    }
}

/** Lock screen shown on every cold start/resume when the app lock is on (M20). */
@Composable
fun LockScreen(vm: AppViewModel, state: AppViewModel.UiState) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val spec = LocalThemeSpec.current
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(s("app_name"), style = MaterialTheme.typography.headlineMedium, color = spec.secondary.toComposeColor())
        Spacer(Modifier.height(8.dp))
        Text(s("enter_pin"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8) { pin = it; error = false } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            label = { Text(s("enter_pin")) },
            isError = error,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        )
        if (error) {
            Spacer(Modifier.height(8.dp))
            Text(s("wrong_pin"), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { if (!vm.unlockApp(pin)) error = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(16.dp)
        ) { Text(s("done")) }
        Spacer(Modifier.height(16.dp))
        LegalText(Strings.raw("saved_locally", state.arabic))
    }
}

/**
 * M27 step: pick an interface mode with a live preview.
 *
 * The preview is honest about the contract: the same records, only the presentation changes, and
 * anything the mode hides keeps running in the background.
 */
@Composable
private fun StepMode(
    selected: com.abulkhair.wealthlab.domain.modes.InterfaceMode,
    onSelect: (com.abulkhair.wealthlab.domain.modes.InterfaceMode) -> Unit
) {
    Text(s("mode_title"), style = MaterialTheme.typography.headlineMedium)
    Spacer(Modifier.height(6.dp))
    Text(s("mode_note"), style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
    // live preview: the modules this mode puts on the home grid
    val preview = com.abulkhair.wealthlab.domain.modes.InterfaceModes.homeModules(selected)
    WlCard {
        Text(s("mode_preview"), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            preview.take(8).joinToString(" · ") { it.key.replace('_', ' ') },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val hidden = com.abulkhair.wealthlab.domain.modes.InterfaceModes.hiddenButRunning(selected)
        if (hidden.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(s("mode_hidden_running") + ": " + hidden.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(12.dp))
    com.abulkhair.wealthlab.ui.components.ModeSwitcher(current = selected, onSelect = onSelect)
}

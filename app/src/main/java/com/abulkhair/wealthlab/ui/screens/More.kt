package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.core.text.Strings
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/**
 * M23 More hub. Everything that is not a daily action lives here, grouped so a first-time user can
 * find it: everyday planning, wealth, automation, data, personalisation, and the honest legal bits.
 */
@Composable
fun MoreScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val groups = listOf(
        "group_planning" to listOf(
            Triple("budgets", "budgets", "budgets_sub"),
            Triple("goals", "goals", "goals_sub"),
            Triple("projects", "projects", "projects_sub"),
            Triple("categories", "categories", "categories_sub"),
            Triple("accounts", "accounts", "accounts_sub")
        ),
        "group_wealth" to listOf(
            Triple("debts", "debts", "debts_sub"),
            Triple("assets", "assets", "assets_sub"),
            Triple("gold", "gold", "gold_sub"),
            Triple("investments", "investments", "investments_sub"),
            Triple("gameya", "gameya", "gameya_sub")
        ),
        "group_automation" to listOf(
            Triple("recurring", "recurring", "recurring_sub"),
            Triple("reminders", "reminders", "reminders_sub"),
            Triple("calendar", "calendar", "calendar_sub"),
            Triple("tracker", "tracker", "tracker_sub")
        ),
        "group_data" to listOf(
            Triple("importexport", "import_export", "import_export_sub"),
            Triple("backup", "backup", "backup_sub"),
            Triple("exports", "exports", "exports_sub"),
            Triple("drive", "drive_sync", "drive_not_in_build_sub"),
            Triple("calculator", "calculator", "calc_rounding_note"),
            Triple("notes", "notes", "no_notes_sub"),
            Triple("filters", "filters", "filters_sub")
        ),
        "group_personal" to listOf(
            Triple("spaces", "spaces", "spaces_sub"),
            Triple("theme", "themes", "themes_sub"),
            Triple("settings", "settings", "settings_sub"),
            Triple("about", "about", "about_sub")
        )
    )
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionHeader(s("nav_more")) { } }
        item {
            WlCard(onClick = { nav.navigate("spaces") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(state.activeUser?.name ?: "-", style = MaterialTheme.typography.titleSmall)
                        Text("${state.activeUser?.name ?: ""} · ${state.activeProfile?.name ?: ""}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Pill(s("switch_profile"))
                }
            }
        }
        item { AssistantPanel(vm, state, nav, "more") }
        groups.forEach { (groupKey, entries) ->
            item(key = groupKey) { SectionHeader(s(groupKey)) { } }
            items(entries.size) { i ->
                val (route, titleKey, subKey) = entries[i]
                WlCard(onClick = { nav.navigate(route) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s(titleKey), style = MaterialTheme.typography.titleSmall)
                            Text(s(subKey), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Text(Strings.raw("brand", state.arabic), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("v" + com.abulkhair.wealthlab.BuildConfig.VERSION_NAME, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LegalText(s("offline_badge"))
        }
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var pinTarget by remember { mutableStateOf(false) }
    var pinValue by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().verticalScrollAll().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackRow(s("nav_more")) { nav.popBackStack() }
        Text(s("settings"), style = MaterialTheme.typography.headlineSmall)

        // M20 — Settings is the control centre: every section opens the SAME manage screen the module
        // uses, so there is one implementation of each CRUD flow and one place where a delete shows
        // its linked impact.
        WlCard {
            Text(s("mode_title"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            LegalText(s("mode_note"))
            Spacer(Modifier.height(8.dp))
            com.abulkhair.wealthlab.ui.components.ModeSwitcher(
                current = state.prefs.interfaceModeFor(state.prefs.activeProfileId),
                onSelect = { vm.setInterfaceMode(it) }
            )
        }

        SettingsSection("settings_people", listOf(
            Triple("spaces", "people_and_spaces", "people_and_spaces_sub"),
            Triple("accounts", "accounts", "accounts_sub")
        ), nav)

        SettingsSection("settings_classification", listOf(
            Triple("categories", "categories", "categories_sub"),
            Triple("tags", "tags_and_labels", "tags_one_system"),
            Triple("notes", "notes", "no_notes_sub")
        ), nav)

        SettingsSection("settings_money_objects", listOf(
            Triple("assets", "assets", "assets_sub"),
            Triple("debts", "debts_loans", "debts_sub"),
            Triple("projects", "projects", "projects_sub"),
            Triple("budgets", "budgets", "budgets_sub"),
            Triple("goals", "goals", "goals_sub"),
            Triple("recurring", "recurring", "recurring_sub"),
            Triple("reminders", "reminders", "reminders_sub")
        ), nav)

        WlCard {
            Text(s("settings_appearance"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            ChoiceRow(s("language"), listOf(
                "system" to s("lang_system"),
                "en" to "English",
                "ar" to "العربية"
            ), state.prefs.languageMode) { vm.setLanguage(it) }
            ChoiceRow(s("digits"), listOf(
                "western" to s("digits_western"),
                "eastern" to s("digits_eastern")
            ), state.prefs.digitStyle) { vm.setDigits(it) }
            ChoiceRow(s("base_currency"), listOf("EGP" to "EGP", "USD" to "USD", "EUR" to "EUR", "SAR" to "SAR"),
                state.prefs.baseCurrency) { vm.setBaseCurrency(it) }
            Spacer(Modifier.height(4.dp))
            LegalText(s("base_currency_sub"))
        }
        SettingsSection("settings_look", listOf(
            Triple("theme", "themes", "themes_sub"),
            Triple("categories", "icon_library", "icon_library_sub")
        ), nav)

        SettingsSection("settings_money_setup", listOf(
            Triple("currencies", "currencies", "rates_note")
        ), nav)

        WlCard {
            ToggleRow(s("hide_amounts"), s("hide_amounts_sub"), state.prefs.hideAmounts) { vm.setHideAmounts(it) }
            ToggleRow(s("hijri_dates"), s("hijri_sub"), state.prefs.hijriEnabled) { vm.setHijri(it) }
        }

        SettingsSection("settings_data", listOf(
            Triple("backup", "backup", "backup_sub"),
            Triple("exports", "exports", "exports_sub"),
            Triple("importexport", "import_export", "import_export_sub"),
            Triple("drive", "drive_sync", "drive_not_in_build_sub")
        ), nav)

        WlCard {
            Text(s("security"), style = MaterialTheme.typography.titleSmall)
            ToggleRow(s("app_lock"), s("app_lock_sub"), state.prefs.appLockEnabled) { on ->
                // both directions go through the PIN dialog: setting one confirms it, turning the
                // lock off proves you know it
                pinTarget = true
            }
            if (state.prefs.appLockEnabled) {
                LegalText(s("app_lock_on"))
            }
            Spacer(Modifier.height(6.dp))
            Text(s("privacy"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            LegalText(s("privacy_line"))
            LegalText(s("no_internet_permission"))
        }

        SecondaryButton(s("about"), onClick = { nav.navigate("about") })
        Spacer(Modifier.height(32.dp))
    }
    if (pinTarget) {
        var pin by remember { mutableStateOf("") }
        var error by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pinTarget = false },
            title = { Text(if (state.prefs.appLockEnabled) s("enter_pin") else s("set_pin")) },
            text = {
                Column {
                    FilledField(pin, { pin = it }, s("pin"),
                        keyboard = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
                    if (error) {
                        Spacer(Modifier.height(6.dp))
                        Text(s("pin_rules"), color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall)
                    }
                    SupportLine(s("pin_rules"))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when {
                        state.prefs.appLockEnabled -> {
                            if (vm.disableAppLock(pin)) pinTarget = false else error = true
                        }
                        com.abulkhair.wealthlab.security.PinHasher.isValidPin(pin) -> {
                            vm.enableAppLock(pin); pinTarget = false
                        }
                        else -> error = true
                    }
                }) { Text(s("done")) }
            },
            dismissButton = { TextButton(onClick = { pinTarget = false }) { Text(s("cancel")) } }
        )
    }
}

/** Plain scrolling for column screens (kept separate from the lazy lists). */
@Composable
fun Modifier.verticalScrollAll(): Modifier =
    this.then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))

@Composable
fun AboutScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    Column(
        Modifier.fillMaxSize().verticalScrollAll().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        Text(s("app_name"), style = MaterialTheme.typography.headlineMedium)
        Text(s("app_tagline"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        WlCard {
            Text(Strings.raw("brand", state.arabic), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text("v" + com.abulkhair.wealthlab.BuildConfig.VERSION_NAME, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(12.dp))
        WlCard {
            // Section 13: the disclaimer lives here permanently, verbatim in both languages
            Text(s("disclaimer_title"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Text(Strings.en("disclaimer_en"), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Text(Strings.ar("disclaimer_en"), style = MaterialTheme.typography.bodySmall,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        WlCard {
            Text(s("privacy"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            LegalText(s("privacy_line"))
            LegalText(s("no_internet_permission"))
        }
        Spacer(Modifier.height(12.dp))
        WlCard(onClick = { nav.navigate("theme") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s("themes"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(com.abulkhair.wealthlab.ui.theme.ThemeCatalogue.count.toString() + " " + s("themes_count"))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * M20 — one section = one header + the manage screens it owns. The subtitle is the honest one-sentence
 * explanation, never a marketing line, and every row is a 48dp target.
 */
@Composable
private fun SettingsSection(sectionKey: String, rows: List<Triple<String, String, String>>, nav: NavHostController) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            s(sectionKey),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
        )
        WlCard(padding = 0.dp) {
            rows.forEachIndexed { index, (route, titleKey, subKey) ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth().clickable { nav.navigate(route) }
                        .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(s(titleKey), style = MaterialTheme.typography.titleSmall)
                        Text(s(subKey), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

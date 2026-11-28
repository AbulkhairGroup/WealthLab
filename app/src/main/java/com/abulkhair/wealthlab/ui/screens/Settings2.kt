package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.domain.model.*
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*

/** Spaces (M5): unlimited users, unlimited profiles per user, one tap to switch, zero data leaks. */
@Composable
fun SpacesScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var newUser by remember { mutableStateOf(false) }
    var newProfile by remember { mutableStateOf(false) }
    SubScreen("spaces", nav) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LegalText(s("spaces_sub"))
            LegalText(s("space_isolated"))
            state.users.forEach { u ->
                WlCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(u.avatarColor.toComposeColor()))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(u.name + if (u.isDemo) " · " + s("demo_badge") else "",
                                style = MaterialTheme.typography.titleSmall)
                            Text(composeDigits(vm.profileCountOf(u.id).toString()) + " " + s("profiles"),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (u.hasPin) Icon(Icons.Filled.Check, contentDescription = s("pin_set"),
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    }
                    val profiles = vm.profilesOfCached(u.id)
                    if (profiles.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        profiles.forEach { p ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .clickable { vm.switchSpace(u.id, p.id) }
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(p.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                if (u.id == state.prefs.activeUserId && p.id == state.prefs.activeProfileId) {
                                    Text(s("active"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(s("add_profile"), onClick = { newProfile = true })
                }
            }
            PrimaryButton(s("add_user"), onClick = { newUser = true })
            Spacer(Modifier.height(24.dp))
        }
    }
    if (newUser) {
        var name by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        var usePin by remember { mutableStateOf(false) }
        ModalSheet({ newUser = false }, s("add_user")) {
            FilledField(name, { name = it }, s("name"))
            ToggleRow(s("pin_optional"), s("pin_rules"), usePin) { usePin = it }
            if (usePin) FilledField(pin, { pin = it }, s("pin"), keyboard = androidx.compose.ui.text.input.KeyboardType.NumberPassword)
            Spacer(Modifier.height(6.dp))
            LegalText(s("isolation_note"))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank() && (!usePin || com.abulkhair.wealthlab.security.PinHasher.isValidPin(pin)),
                onClick = {
                    vm.createUser(name, Brand.SKY, if (usePin) pin else null)
                    newUser = false
                })
        }
    }
    if (newProfile) {
        var name by remember { mutableStateOf("") }
        ModalSheet({ newProfile = false }, s("add_profile")) {
            FilledField(name, { name = it }, s("profile_name"))
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank(), onClick = {
                vm.createProfile(state.prefs.activeUserId, name)
                newProfile = false
            })
        }
    }
}

/** M20 theme gallery: every catalogue theme renders live in its own colours. */
@Composable
fun ThemePickerScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var query by remember { mutableStateOf("") }
    val list = remember(query) {
        ThemeCatalogue.all.filter {
            query.isBlank() || it.nameEn.contains(query, true) || it.nameAr.contains(query, true) || it.id.contains(query, true)
        }
    }
    SubScreen("themes", nav) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text(s("search_themes")) }, modifier = Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp), singleLine = true
            )
            LegalText(s("themes_count").let { com.abulkhair.wealthlab.ui.theme.s("themes_counted", "count" to ThemeCatalogue.count.toString()) })
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(list, key = { it.id }) { spec ->
                    val selected = spec.id == (state.activeProfile?.themeId ?: state.prefs.themeId)
                    Column(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (state.activeProfile != null) vm.setProfileTheme(state.activeProfile!!.id, spec.id)
                                else vm.setTheme(spec.id)
                            }
                            .background(spec.background.toComposeColor())
                            .padding(12.dp)
                    ) {
                        Row {
                            listOf(spec.primary, spec.secondary, spec.accent, spec.textPrimary).forEach { c ->
                                Box(Modifier.padding(end = 4.dp).size(14.dp).clip(RoundedCornerShape(7.dp))
                                    .background(c.toComposeColor()))
                            }
                            Spacer(Modifier.weight(1f))
                            if (selected) Text("✓", color = spec.secondary.toComposeColor())
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(if (state.arabic) spec.nameAr else spec.nameEn,
                            style = MaterialTheme.typography.titleSmall, color = spec.textPrimary.toComposeColor())
                        Text(spec.id, style = MaterialTheme.typography.labelSmall,
                            color = spec.textSecondary.toComposeColor(), maxLines = 1)
                    }
                }
            }
            Row(Modifier.padding(16.dp)) {
                SecondaryButton(s("use_for_user"), onClick = {
                    vm.setTheme(state.activeProfile?.themeId ?: state.prefs.themeId)
                    state.activeProfile?.let { vm.setProfileTheme(it.id, null) }
                })
            }
        }
    }
}

/** M18 backup/restore. Encrypted, user-chosen folder, no cloud, no INTERNET permission. */
@Composable
fun BackupScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var passphrase by remember { mutableStateOf("") }
    var folderLabel by remember { mutableStateOf(state.prefs.autoBackupFolderUri ?: "") }
    var message by remember { mutableStateOf<String?>(null) }
    var restoreName by remember { mutableStateOf("") }
    var autoBackup by remember { mutableStateOf(state.prefs.autoBackupEnabled) }

    val openBackup = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/') ?: "backup.wlbak"
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null && vm.stashPickedBackup(name, bytes)) {
                restoreName = name
                message = com.abulkhair.wealthlab.ui.theme.t("backup_loaded", state.arabic)
            } else {
                message = com.abulkhair.wealthlab.ui.theme.t("restore_failed", state.arabic)
            }
        }
    }
    val folderPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            folderLabel = uri.toString()
            vm.setAutoBackupFolder(uri.toString())
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackRow(s("nav_more")) { nav.popBackStack() }
        Text(s("backup"), style = MaterialTheme.typography.headlineSmall)
        LegalText(s("backup_sub"))

        WlCard {
            Text(s("encrypted_backup"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            LegalText(s("backup_crypto_note"))
            Spacer(Modifier.height(10.dp))
            FilledField(passphrase, { passphrase = it }, s("passphrase"),
                keyboard = androidx.compose.ui.text.input.KeyboardType.Password)
            Spacer(Modifier.height(6.dp))
            SupportLine(s("passphrase_note"))
            Spacer(Modifier.height(10.dp))
            SecondaryButton(s("choose_folder"), onClick = { folderPicker.launch(null) })
            if (folderLabel.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                SupportLine(folderLabel.take(60))
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(s("backup_now"), enabled = passphrase.length >= 8, onClick = {
                message = com.abulkhair.wealthlab.ui.theme.s("working")
                vm.backupNow(folderLabel.takeIf { it.isNotBlank() }, passphrase) { result -> message = result }
            })
            Spacer(Modifier.height(4.dp))
            SupportLine(s("backup_min_pass"))
        }

        WlCard {
            ToggleRow(s("auto_backup"), s("auto_backup_sub"), autoBackup) { on ->
                autoBackup = on
                vm.setAutoBackup(on, folderLabel.takeIf { it.isNotBlank() })
            }
            StatRow(s("last_backup"), state.prefs.lastBackupAt?.let { dateText(it) } ?: s("never"))
            StatRow(s("keep_count"), composeDigits(state.prefs.autoBackupKeepCount.toString()))
        }

        WlCard {
            Text(s("restore"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            LegalText(s("restore_note"))
            Spacer(Modifier.height(10.dp))
            FilledField(restoreName, { restoreName = it }, s("backup_file_name"))
            Spacer(Modifier.height(10.dp))
            SecondaryButton(s("choose_backup_file"), onClick = { openBackup.launch(arrayOf("*/*")) })
            Spacer(Modifier.height(10.dp))
            PrimaryButton(s("restore_from_file"), enabled = restoreName.isNotBlank() && passphrase.length >= 8, onClick = {
                vm.restoreFromFile(restoreName, passphrase) { ok ->
                    message = com.abulkhair.wealthlab.ui.theme.t(if (ok) "restored_ok" else "restore_failed", state.arabic)
                }
            })
            Spacer(Modifier.height(6.dp))
            SupportLine(s("restore_needs_passphrase"))
        }

        message?.let {
            WlCard(container = MaterialTheme.colorScheme.surfaceVariant) {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** CSV export + import + the printable family report (M17). All local files, all user-chosen. */
@Composable
fun ImportExportScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var message by remember { mutableStateOf<String?>(null) }
    var csv by remember { mutableStateOf("") }
    var importText by remember { mutableStateOf("") }
    val createDoc = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && csv.isNotBlank()) {
            runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) } }
            message = com.abulkhair.wealthlab.ui.theme.t("exported_ok", state.arabic)
        }
    }
    val openDoc = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text != null) {
                importText = text
                message = com.abulkhair.wealthlab.ui.theme.t("import_ready", state.arabic)
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackRow(s("nav_reports")) { nav.popBackStack() }
        Text(s("import_export"), style = MaterialTheme.typography.headlineSmall)
        LegalText(s("import_export_sub"))
        WlCard {
            Text(s("export_csv"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            LegalText(s("export_csv_sub"))
            Spacer(Modifier.height(10.dp))
            PrimaryButton(s("export_csv"), onClick = {
                csv = vm.csvExport()
                createDoc.launch("wealthlab-" + System.currentTimeMillis() + ".csv")
            })
            Spacer(Modifier.height(8.dp))
            SecondaryButton(s("share_summary"), onClick = {
                shareText(context, vm.reportSummary(
                    com.abulkhair.wealthlab.core.time.WlTime.monthRange(
                        com.abulkhair.wealthlab.core.time.WlTime.monthOf(System.currentTimeMillis()),
                        com.abulkhair.wealthlab.core.time.WlTime.zone()
                    )
                ))
            })
        }
        WlCard {
            Text(s("import_csv"), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            LegalText(s("import_csv_sub"))
            Spacer(Modifier.height(10.dp))
            SecondaryButton(s("choose_file"), onClick = { openDoc.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) })
            if (importText.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                StatRow(s("rows_found"), composeDigits(importText.lines().size.toString()))
                Spacer(Modifier.height(8.dp))
                PrimaryButton(s("import_now"), onClick = {
                    val result = vm.importCsv(importText)
                    message = com.abulkhair.wealthlab.ui.theme.t(
                        "imported_count", state.arabic, "count" to result.toString()
                    )
                })
            }
        }
        message?.let { WlCard { Text(it, style = MaterialTheme.typography.bodySmall) } }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
fun CalendarScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var ym by remember { mutableStateOf(com.abulkhair.wealthlab.core.time.WlTime.monthOf(System.currentTimeMillis())) }
    val grid = com.abulkhair.wealthlab.core.time.WlTime.monthGrid(ym)
    val byDay = remember(ym, state.transactions) {
        state.transactions.groupBy { com.abulkhair.wealthlab.core.time.WlTime.toLocalDate(it.dateMillis) }
    }
    SubScreen("calendar", nav) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { ym = ym.minusMonths(1) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("‹") }
                Text(
                    com.abulkhair.wealthlab.core.time.WlTime.monthLabel(ym, state.arabic, state.prefs.easternDigits),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                TextButton(onClick = { ym = ym.plusMonths(1) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("›") }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun").forEach { d ->
                    Text(com.abulkhair.wealthlab.ui.theme.s("weekday_$d"), style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(6.dp))
            // 7-column grid built from rows so it stays readable at any font scale
            grid.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        val entries = byDay[date] ?: emptyList()
                        val net = entries.sumOf { if (it.type.isOutflow) -it.amountMinor else it.amountMinor }
                        Column(
                            Modifier.weight(1f).aspectRatio(0.85f).padding(2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (entries.isEmpty()) MaterialTheme.colorScheme.surfaceVariant
                                    else if (net >= 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                                )
                                .clickable { }
                                .padding(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(composeDigits(date.dayOfMonth.toString()), style = MaterialTheme.typography.labelMedium)
                            if (entries.isNotEmpty()) {
                                Text(amountText(net, state.prefs.baseCurrency, signed = true),
                                    style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            LegalText(s("calendar_note"))
            if (state.prefs.hijriEnabled) {
                Spacer(Modifier.height(6.dp))
                LegalText(com.abulkhair.wealthlab.core.time.WlTime.hijriLabel(System.currentTimeMillis(), state.arabic, state.prefs.easternDigits) ?: "")
            }
        }
    }
}

@Composable
fun CategoriesScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf<Category?>(null) }
    SubScreen("categories", nav, floatingAction = {
        AddFab { editing = Category(profileId = state.prefs.activeProfileId, name = "", kind = CategoryKind.EXPENSE) }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LegalText(s("categories_sub"))
            CategoryKind.entries.forEach { kind ->
                val mains = state.categories.filter { it.parentId == null && (it.kind == kind || it.kind == CategoryKind.BOTH) }
                if (mains.isNotEmpty()) {
                    SectionHeader(s("kind_" + kind.name.lowercase())) { }
                    mains.forEach { m ->
                        WlCard(onClick = { editing = m }, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(RoundedCornerShape(6.dp)).background(m.color.toComposeColor()))
                                Spacer(Modifier.width(10.dp))
                                Text(if (state.arabic) m.nameAr ?: m.name else m.name,
                                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(composeDigits(state.categories.count { it.parentId == m.id }.toString()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    editing?.let { cat ->
        var name by remember(cat.id) { mutableStateOf(cat.name) }
        var nameAr by remember(cat.id) { mutableStateOf(cat.nameAr ?: "") }
        var kind by remember(cat.id) { mutableStateOf(cat.kind.name) }
        ModalSheet({ editing = null }, s(if (cat.id == NO_ID) "new_category" else "edit_category")) {
            FilledField(name, { name = it }, s("name_en"))
            FilledField(nameAr, { nameAr = it }, s("name_ar"))
            ChoiceRow(s("kind"), CategoryKind.entries.map { it.name to s("kind_" + it.name.lowercase()) }, kind) { kind = it }
            if (cat.id != NO_ID) {
                PickerField(s("parent"), listOf(0L to s("none")) + state.categories.filter { it.parentId == null && it.id != cat.id }
                    .map { it.id to it.name }, cat.parentId ?: 0L, { p ->
                    vm.saveCategory(cat.copy(parentId = p.takeIf { it != 0L }))
                    editing = null
                })
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank(), onClick = {
                vm.saveCategory(cat.copy(name = name, nameAr = nameAr.ifBlank { null }, kind = CategoryKind.valueOf(kind)))
                editing = null
            })
        }
    }
}

@Composable
fun AccountsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var editing by remember { mutableStateOf<Account?>(null) }
    SubScreen("accounts", nav, floatingAction = {
        AddFab { editing = Account(profileId = state.prefs.activeProfileId, name = "", currencyCode = state.prefs.baseCurrency) }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LegalText(s("accounts_sub"))
            state.accounts.forEach { a ->
                val balance = state.snapshot?.accountBalances?.get(a.id) ?: a.openingBalanceMinor
                WlCard(onClick = { nav.navigate("details/account/${a.id}") }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.name, style = MaterialTheme.typography.titleSmall)
                            Text(a.type.name + " · " + a.currencyCode, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(amountText(balance, a.currencyCode), style = MoneySmallTextStyle)
                    }
                }
            }
        }
    }
    editing?.let { acc ->
        var name by remember(acc.id) { mutableStateOf(acc.name) }
        var type by remember(acc.id) { mutableStateOf(acc.type.name) }
        var opening by remember(acc.id) { mutableStateOf(acc.openingBalanceMinor.toInput()) }
        var currency by remember(acc.id) { mutableStateOf(acc.currencyCode) }
        ModalSheet({ editing = null }, s(if (acc.id == NO_ID) "new_account" else "edit_account")) {
            FilledField(name, { name = it }, s("name"))
            ChoiceRow(s("account_type"), AccountType.entries.map { it.name to s("acct_" + it.name.lowercase()) }, type) { type = it }
            AmountField(opening, { opening = it }, currency, s("opening_balance"))
            Spacer(Modifier.height(10.dp))
            ChoiceRow(s("currency"), listOf("EGP" to "EGP", "USD" to "USD", "EUR" to "EUR", "SAR" to "SAR"), currency) { currency = it }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(s("save"), enabled = name.isNotBlank(), onClick = {
                vm.saveAccount(acc.copy(name = name, type = AccountType.valueOf(type),
                    openingBalanceMinor = opening.toMinor(currency), currencyCode = currency))
                editing = null
            })
            Spacer(Modifier.height(10.dp))
            SecondaryButton(s("exchange_rates"), onClick = { editing = null })
        }
    }
}

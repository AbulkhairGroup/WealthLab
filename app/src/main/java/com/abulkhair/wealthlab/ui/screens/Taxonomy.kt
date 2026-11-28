package com.abulkhair.wealthlab.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.abulkhair.wealthlab.domain.model.AliasRule
import com.abulkhair.wealthlab.domain.model.ExchangeRate
import com.abulkhair.wealthlab.domain.model.NO_ID
import com.abulkhair.wealthlab.domain.model.Tag
import com.abulkhair.wealthlab.ui.AppViewModel
import com.abulkhair.wealthlab.ui.components.*
import com.abulkhair.wealthlab.ui.theme.*
import java.math.BigDecimal

/**
 * M20 — Tags, hashtags and labels are ONE system.
 *
 * A tag is the label; the hashtag is just how it is typed (#سفر == سفر == travel); an AliasRule is the
 * learned phrase that maps to a category. The screen searches all three at once, because to the user
 * they are the same vocabulary, and shows where each alias points so a wrong learning is fixable.
 */
@Composable
fun TagsScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var tags by remember { mutableStateOf(vm.tags()) }
    var aliases by remember { mutableStateOf(vm.aliases()) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Tag?>(null) }

    val q = query.trim().trimStart('#')
    val shownTags = if (q.isBlank()) tags else tags.filter { it.name.contains(q, ignoreCase = true) }
    val shownAliases = if (q.isBlank()) aliases else aliases.filter { it.phrase.contains(q, ignoreCase = true) }

    SubScreen("tags_and_labels", nav, floatingAction = {
        ExtendedFloatingActionButton(
            onClick = { editing = Tag(profileId = state.prefs.activeProfileId, name = "") },
            text = { Text(s("new_tag")) }
        )
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilledField(query, { query = it }, s("search"))
                Spacer(Modifier.height(6.dp))
                SupportLine("tags_one_system")
            }
            item { SectionHeader(s("tags")) { } }
            if (shownTags.isEmpty()) {
                item { LegalText(s("no_tags")) }
            } else {
                items(shownTags, key = { it.id }) { t ->
                    WlCard(padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("#" + t.name, style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f), maxLines = 1)
                            TextButton(onClick = { editing = t }) { Text(s("edit")) }
                            TextButton(onClick = { vm.deleteTag(t.id); tags = vm.tags() }) {
                                Text(s("delete"), color = MaterialTheme.colorScheme.error)
                            }
                        }
                        LegalText(s("delete_tag_impact"))
                    }
                }
            }
            item { SectionHeader(s("learned_labels")) { } }
            if (shownAliases.isEmpty()) {
                item { LegalText(s("no_labels")) }
            } else {
                items(shownAliases, key = { it.id }) { a ->
                    WlCard(padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("«" + a.phrase + "»", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    s("label_points_to") + " " + categoryName(state, a) +
                                        " · " + composeDigits(a.hits.toString()) + " " + s("label_uses"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { vm.deleteAlias(a.id); aliases = vm.aliases() }) {
                                Text(s("forget"), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    val draft = editing
    if (draft != null) {
        var name by remember(draft.id) { mutableStateOf(draft.name) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (draft.id == NO_ID) s("new_tag") else s("edit_tag")) },
            text = {
                Column {
                    FilledField(name, { name = it }, s("tag_name"))
                    Spacer(Modifier.height(6.dp))
                    SupportLine("hashtag_hint")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = name.trim().trimStart('#')
                    if (clean.isNotEmpty()) {
                        vm.saveTag(draft.copy(name = clean))
                        tags = vm.tags()
                    }
                    editing = null
                }) { Text(s("save")) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(s("cancel")) } }
        )
    }
}

private fun categoryName(state: AppViewModel.UiState, a: AliasRule): String =
    state.categories.firstOrNull { it.id == a.categoryId }?.name ?: ("#" + a.categoryId)

/**
 * M20 — Currencies and manual exchange rates.
 *
 * The rate is a NUMBER the user types; it is stored with its updatedAt so an as-of conversion can
 * replay the rate that was true on that date instead of today's. Disabling a rate never deletes the
 * history: the row stays and is flagged inactive, which is why the switch is not a delete button.
 */
@Composable
fun CurrenciesScreen(vm: AppViewModel, state: AppViewModel.UiState, nav: NavHostController) {
    var rates by remember { mutableStateOf(state.rates) }
    var editing by remember { mutableStateOf<ExchangeRate?>(null) }

    SubScreen("currencies", nav, floatingAction = {
        ExtendedFloatingActionButton(
            onClick = {
                editing = ExchangeRate(
                    profileId = state.prefs.activeProfileId,
                    fromCode = "USD",
                    toCode = state.prefs.baseCurrency,
                    rate = BigDecimal.ONE
                )
            },
            text = { Text(s("new_rate")) }
        )
    }) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                WlCard {
                    Text(s("base_currency"), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    LegalText(s("rates_note"))
                }
            }
            if (rates.isEmpty()) {
                item {
                    LegalText(s("no_rates"))
                    Spacer(Modifier.height(8.dp))
                    SupportLine("rates_privacy")
                }
            } else {
                items(rates, key = { it.id }) { r ->
                    WlCard(onClick = { editing = r }, padding = 12.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "1 " + r.fromCode + " = " + r.rate.stripTrailingZeros().toPlainString() + " " + r.toCode,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            if (r.updatedAt > 0L) {
                                Text(
                                    com.abulkhair.wealthlab.core.time.WlTime.formatDate(
                                        r.updatedAt, state.arabic, state.prefs.easternDigits
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val draft = editing
    if (draft != null) {
        var from by remember(draft.id) { mutableStateOf(draft.fromCode) }
        var to by remember(draft.id) { mutableStateOf(draft.toCode) }
        var rateText by remember(draft.id) { mutableStateOf(draft.rate.toPlainString()) }
        var error by remember(draft.id) { mutableStateOf<String?>(null) }
        val codes = listOf("EGP", "USD", "EUR", "SAR", "AED", "KWD", "GBP", "QAR")

        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (draft.id == NO_ID) s("new_rate") else s("edit_rate")) },
            text = {
                Column {
                    PickerField(s("from_currency"), codes.map { it to it }, from, { from = it })
                    Spacer(Modifier.height(8.dp))
                    PickerField(s("to_currency"), codes.map { it to it }, to, { to = it })
                    Spacer(Modifier.height(8.dp))
                    FilledField(rateText, { rateText = it }, s("rate"), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal)
                    if (error != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(s(error!!), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    SupportLine("rate_manual_hint")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed: BigDecimal? = runCatching {
                        BigDecimal(com.abulkhair.wealthlab.core.money.ArabicNumerals.toWestern(rateText.trim().replace("٫", ".")))
                    }.getOrNull()
                    when {
                        from == to -> error = "rate_same_currency"
                        parsed == null || parsed <= BigDecimal.ZERO -> error = "rate_invalid"
                        else -> {
                            vm.saveRate(draft.copy(fromCode = from, toCode = to, rate = parsed, updatedAt = System.currentTimeMillis()))
                            rates = vm.rates()
                            editing = null
                        }
                    }
                }) { Text(s("save")) }
            },
            dismissButton = {
                Row {
                    if (draft.id != NO_ID) {
                        TextButton(onClick = { vm.deleteRate(draft.id); rates = vm.rates(); editing = null }) {
                            Text(s("delete"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { editing = null }) { Text(s("cancel")) }
                }
            }
        )
    }
}

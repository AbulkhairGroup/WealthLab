package com.abulkhair.wealthlab.domain.filter

import com.abulkhair.wealthlab.core.json.Json
import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.domain.engine.AccountingStore
import com.abulkhair.wealthlab.domain.model.*

/**
 * UNIVERSAL FILTER (M24).
 *
 * Every record list can be filtered by EVERY field of its entity:
 *  - multi-select inside one field = OR
 *  - different fields combined = AND
 *  - tap an element value inside a filter surface to add it, tap again to remove
 *  - no apply button; results and totals update immediately
 *  - presets are saveable per profile and survive restart/backup
 *
 * Interaction boundary with R13 (enforced here by keeping rows and elements separate):
 * tapping a record ROW opens its details; tapping an ELEMENT VALUE only happens inside filter
 * surfaces (the sheet, the chips bar, the pickers). [FilterState] never contains record ids.
 */

enum class EntityListType { TRANSACTIONS, DEBTS, ASSETS, GOALS, PROJECTS, BUDGETS, RECURRING, REMINDERS, GAMEYAS, ACCOUNTS, CATEGORIES }

/** One filterable field with its selected values (OR inside the field). */
data class FieldFilter(
    val field: String,
    val values: Set<String> = emptySet(),
    val minLong: Long? = null,
    val maxLong: Long? = null,
    val text: String? = null,
    val bool: Boolean? = null
) {
    val isEmpty: Boolean get() = values.isEmpty() && minLong == null && maxLong == null && text.isNullOrBlank() && bool == null
}

data class FilterState(
    val entity: EntityListType,
    val fields: List<FieldFilter> = emptyList()
) {
    val activeCount: Int get() = fields.count { !it.isEmpty }

    fun toggleValue(field: String, value: String): FilterState {
        val existing = fields.firstOrNull { it.field == field }
        val values = existing?.values ?: emptySet()
        val next = if (values.contains(value)) values - value else values + value
        val updated = (existing ?: FieldFilter(field)).copy(values = next)
        val others = fields.filter { it.field != field }
        val list = if (updated.isEmpty) others else others + updated
        return copy(fields = list)
    }

    fun setRange(field: String, min: Long?, max: Long?): FilterState {
        val existing = fields.firstOrNull { it.field == field } ?: FieldFilter(field)
        val updated = existing.copy(minLong = min, maxLong = max)
        val others = fields.filter { it.field != field }
        return copy(fields = if (updated.isEmpty) others else others + updated)
    }

    fun setText(field: String, text: String?): FilterState {
        val existing = fields.firstOrNull { it.field == field } ?: FieldFilter(field)
        val updated = existing.copy(text = text)
        val others = fields.filter { it.field != field }
        return copy(fields = if (updated.isEmpty) others else others + updated)
    }

    fun setBool(field: String, value: Boolean?): FilterState {
        val existing = fields.firstOrNull { it.field == field } ?: FieldFilter(field)
        val updated = existing.copy(bool = value)
        val others = fields.filter { it.field != field }
        return copy(fields = if (updated.isEmpty) others else others + updated)
    }

    fun clearField(field: String): FilterState = copy(fields = fields.filter { it.field != field })
    fun clearAll(): FilterState = copy(fields = emptyList())
    fun valuesOf(field: String): Set<String> = fields.firstOrNull { it.field == field }?.values ?: emptySet()
    fun isSelected(field: String, value: String): Boolean = valuesOf(field).contains(value)

    fun toJson(): String = Json.obj(
        "entity" to Json.str(entity.name),
        "fields" to Json.arr(fields.map { f ->
            Json.obj(
                "field" to Json.str(f.field),
                "values" to Json.arr(f.values.map { Json.str(it) }),
                "min" to Json.nullableLong(f.minLong),
                "max" to Json.nullableLong(f.maxLong),
                "text" to Json.nullableStr(f.text),
                "bool" to f.bool?.let { Json.bool(it) }
            )
        })
    ).toJsonString()

    companion object {
        fun fromJson(text: String): FilterState? {
            val root = Json.parse(text) ?: return null
            val entity = runCatching { EntityListType.valueOf(root.str("entity")) }.getOrNull() ?: return null
            val fields = root.arr("fields").map { f ->
                FieldFilter(
                    field = f.str("field"),
                    values = f.arr("values").mapNotNull { (it as? Json.Str)?.value }.toSet(),
                    minLong = f.longOrNull("min"),
                    maxLong = f.longOrNull("max"),
                    text = f.strOrNull("text"),
                    bool = f["bool"]?.let { (it as? Json.Bool)?.value }
                )
            }
            return FilterState(entity, fields)
        }
        fun empty(entity: EntityListType) = FilterState(entity)
    }
}

/** Filtered result plus the live totals bar computed over exactly the filtered set. */
data class FilteredTransactions(
    val items: List<Transaction>,
    val count: Int,
    val totalMinor: Long,
    val byType: Map<TxType, Long>,
    val byCurrency: Map<String, Long>
)

class FilterEngine(private val store: AccountingStore, private val baseCurrency: String = "EGP") {

    // ------------------------------------------------------------ field catalogue (every field)

    fun transactionFields(profileId: Long): List<String> = listOf(
        "type", "category", "subcategory", "tag", "account", "profile", "project", "goal", "debt", "asset",
        "gameya", "amount", "currency", "date", "note", "hasReceipt", "recurring", "budget"
    )

    fun fieldsFor(entity: EntityListType): List<String> = when (entity) {
        EntityListType.TRANSACTIONS -> listOf("type", "category", "subcategory", "tag", "account", "project", "goal", "debt", "asset", "amount", "currency", "date", "note", "hasReceipt", "recurring")
        EntityListType.DEBTS -> listOf("direction", "closed", "amount", "currency", "counterparty", "due")
        EntityListType.ASSETS -> listOf("kind", "closed", "karat", "amount", "manufacturer", "name")
        EntityListType.GOALS -> listOf("archived", "sinkingFund", "amount", "deadline")
        EntityListType.PROJECTS -> listOf("archived", "name")
        EntityListType.BUDGETS -> listOf("periodKind", "amount", "category")
        EntityListType.RECURRING -> listOf("frequency", "active", "amount")
        EntityListType.REMINDERS -> listOf("done", "linkedType", "date")
        EntityListType.GAMEYAS -> listOf("active", "members", "contribution")
        EntityListType.ACCOUNTS -> listOf("type", "currency", "archived")
        EntityListType.CATEGORIES -> listOf("kind", "parent", "archived")
    }

    /** Element values for tap-to-add chips inside the filter surface. */
    fun elementsFor(profileId: Long, entity: EntityListType, field: String): List<FilterElement> = when (field) {
        "type" -> TxType.entries.map { FilterElement(it.name, it.name, it.name) }
        "category" -> store.categories(profileId).filter { it.parentId == null }.map { FilterElement(it.id.toString(), it.name, it.nameAr ?: it.name) }
        "subcategory" -> store.categories(profileId).filter { it.parentId != null }.map { FilterElement(it.id.toString(), it.name, it.nameAr ?: it.name) }
        "tag" -> store.tags(profileId).map { FilterElement(it.id.toString(), it.name, it.name) }
        "account" -> store.accounts(profileId).map { FilterElement(it.id.toString(), it.name, it.name) }
        "project" -> store.projects(profileId).map { FilterElement(it.id.toString(), it.name, it.name) }
        "goal" -> store.goals(profileId).map { FilterElement(it.id.toString(), it.name, it.name) }
        "debt" -> store.debts(profileId).map { FilterElement(it.id.toString(), it.counterparty, it.counterparty) }
        "asset" -> store.assets(profileId).map { FilterElement(it.id.toString(), it.name, it.name) }
        "gameya" -> store.gameyas(profileId).map { FilterElement(it.id.toString(), it.name, it.name) }
        "currency" -> store.accounts(profileId).map { it.currencyCode }.distinct().map { FilterElement(it, it, it) }
        "direction" -> listOf(FilterElement("OWE", "I owe", "عليّا"), FilterElement("OWED", "Owed to me", "ليّا عند"))
        "closed" -> listOf(FilterElement("true", "Closed", "مقفول"), FilterElement("false", "Open", "مفتوح"))
        "kind" -> AssetKind.entries.map { FilterElement(it.name, it.name, it.name) }
        "karat" -> listOf(18, 21, 24).map { FilterElement(it.toString(), "$it K", "عيار $it") }
        "periodKind" -> BudgetPeriod.entries.map { FilterElement(it.name, it.name, it.name) }
        "frequency" -> Frequency.entries.map { FilterElement(it.name, it.name, it.name) }
        "active" -> listOf(FilterElement("true", "Active", "مفعّل"), FilterElement("false", "Paused", "موقوف"))
        "archived" -> listOf(FilterElement("true", "Archived", "مؤرشف"), FilterElement("false", "Active", "نشط"))
        "hasReceipt" -> listOf(FilterElement("true", "Has receipt", "فيه إيصال"), FilterElement("false", "No receipt", "بدون إيصال"))
        "sinkingFund" -> listOf(FilterElement("true", "Sinking fund", "صندوق مصروف"), FilterElement("false", "Regular goal", "هدف عادي"))
        "linkedType" -> LinkedType.entries.map { FilterElement(it.name, it.name, it.name) }
        "members", "contribution", "amount", "date", "due", "deadline", "note", "name", "manufacturer", "parent", "recurring" -> emptyList()
        else -> emptyList()
    }

    data class FilterElement(val value: String, val labelEn: String, val labelAr: String)

    // ------------------------------------------------------------ transaction filtering

    fun filterTransactions(profileId: Long, state: FilterState, receipts: Set<Long> = emptySet()): FilteredTransactions {
        val all = store.transactions(profileId)
        val cats = store.categories(profileId).associateBy { it.id }
        fun mainOf(id: Long?): Long? {
            var c: Category = id?.let { cats[it] } ?: return null
            while (c.parentId != null) c = cats[c.parentId] ?: return c.id
            return c.id
        }
        fun matches(t: Transaction): Boolean {
            for (f in state.fields) {
                if (f.isEmpty) continue
                val ok: Boolean = when (f.field) {
                    "type" -> f.values.contains(t.type.name)
                    "category" -> f.values.contains(mainOf(t.categoryId)?.toString())
                    "subcategory" -> f.values.contains(t.categoryId?.toString())
                    "tag" -> f.values.isEmpty() || t.tagIds.map { it.toString() }.any { f.values.contains(it) }
                    "account" -> f.values.contains(t.accountId.toString()) || (t.transferAccountId?.toString()?.let { f.values.contains(it) } ?: false)
                    "project" -> t.projectId?.toString()?.let { f.values.contains(it) } ?: false
                    "goal" -> t.goalId?.toString()?.let { f.values.contains(it) } ?: false
                    "debt" -> (t.debtId ?: t.loanId)?.toString()?.let { f.values.contains(it) } ?: false
                    "asset" -> t.assetId?.toString()?.let { f.values.contains(it) } ?: false
                    "gameya" -> t.gameyaId?.toString()?.let { f.values.contains(it) } ?: false
                    "amount" -> {
                        val base = t.baseMinor(baseCurrency)
                        (f.minLong == null || base >= f.minLong) && (f.maxLong == null || base <= f.maxLong)
                    }
                    "currency" -> f.values.contains(t.currencyCode)
                    "date" -> (f.minLong == null || t.dateMillis >= f.minLong) && (f.maxLong == null || t.dateMillis <= f.maxLong)
                    "note" -> f.text.isNullOrBlank() || t.note.contains(f.text, ignoreCase = true)
                    "hasReceipt" -> f.bool == null || (f.bool == receipts.contains(t.id))
                    "recurring" -> f.values.isEmpty() || (t.recurringRuleId != null && f.values.contains(t.recurringRuleId.toString()))
                    "budget" -> t.budgetId?.toString()?.let { f.values.contains(it) } ?: false
                    else -> true
                }
                if (!ok) return false
            }
            return true
        }
        val filtered = all.filter(::matches)
        return FilteredTransactions(
            items = filtered,
            count = filtered.size,
            totalMinor = filtered.sumOf { it.baseMinor(baseCurrency) },
            byType = filtered.groupBy { it.type }.mapValues { e -> e.value.sumOf { it.baseMinor(baseCurrency) } },
            byCurrency = filtered.groupBy { it.currencyCode }.mapValues { e -> e.value.sumOf { it.amountMinor } }
        )
    }

    // ------------------------------------------------------------ other entities (same semantics)

    fun filterDebts(profileId: Long, state: FilterState): List<Debt> = applyCommon(store.debts(profileId), state) { d, field, f ->
        when (field) {
            "direction" -> f.values.contains(d.direction.name)
            "closed" -> f.bool == null || f.bool == d.closed
            "amount" -> inRange(d.remainingMinor, f)
            "currency" -> f.values.contains(d.currencyCode)
            "counterparty" -> f.text.isNullOrBlank() || d.counterparty.contains(f.text, ignoreCase = true)
            "due" -> (f.minLong == null || (d.dueDateMillis ?: 0L) >= f.minLong) && (f.maxLong == null || (d.dueDateMillis ?: 0L) <= f.maxLong)
            else -> true
        }
    }

    fun filterAssets(profileId: Long, state: FilterState): List<Asset> = applyCommon(store.assets(profileId), state) { a, field, f ->
        when (field) {
            "kind" -> f.values.contains(a.kind.name)
            "closed" -> f.bool == null || f.bool == a.closed
            "karat" -> a.karat?.toString()?.let { f.values.contains(it) } ?: false
            "amount" -> inRange(a.costBasisMinor(), f)
            "manufacturer" -> f.text.isNullOrBlank() || (a.manufacturer ?: "").contains(f.text, ignoreCase = true)
            "name" -> f.text.isNullOrBlank() || a.name.contains(f.text, ignoreCase = true)
            else -> true
        }
    }

    fun filterGoals(profileId: Long, state: FilterState): List<Goal> = applyCommon(store.goals(profileId), state) { g, field, f ->
        when (field) {
            "archived" -> f.bool == null || f.bool == g.archived
            "sinkingFund" -> f.bool == null || f.bool == g.isSinkingFund
            "amount" -> inRange(g.savedMinor, f)
            "deadline" -> (f.minLong == null || (g.deadlineMillis ?: 0L) >= f.minLong) && (f.maxLong == null || (g.deadlineMillis ?: 0L) <= f.maxLong)
            "name" -> f.text.isNullOrBlank() || g.name.contains(f.text, ignoreCase = true)
            else -> true
        }
    }

    fun filterProjects(profileId: Long, state: FilterState): List<Project> = applyCommon(store.projects(profileId), state) { p, field, f ->
        when (field) {
            "archived" -> f.bool == null || f.bool == p.archived
            "name" -> f.text.isNullOrBlank() || p.name.contains(f.text, ignoreCase = true)
            else -> true
        }
    }

    fun filterBudgets(profileId: Long, state: FilterState): List<Budget> = applyCommon(store.budgets(profileId), state) { b, field, f ->
        when (field) {
            "periodKind" -> f.values.contains(b.periodKind.name)
            "amount" -> inRange(b.amountMinor, f)
            "category" -> f.values.contains(b.categoryId.toString())
            else -> true
        }
    }

    fun filterRecurring(profileId: Long, state: FilterState): List<RecurringRule> = applyCommon(store.recurringRules(profileId), state) { r, field, f ->
        when (field) {
            "frequency" -> f.values.contains(r.frequency.name)
            "active" -> f.bool == null || f.bool == r.active
            else -> true
        }
    }

    fun filterReminders(profileId: Long, state: FilterState): List<Reminder> = applyCommon(store.reminders(profileId), state) { r, field, f ->
        when (field) {
            "done" -> f.bool == null || f.bool == r.done
            "linkedType" -> r.linkedType?.let { f.values.contains(it.name) } ?: false
            "date" -> (f.minLong == null || r.triggerMillis >= f.minLong) && (f.maxLong == null || r.triggerMillis <= f.maxLong)
            else -> true
        }
    }

    fun filterGameyas(profileId: Long, state: FilterState): List<Gameya> = applyCommon(store.gameyas(profileId), state) { g, field, f ->
        when (field) {
            "active" -> f.bool == null || f.bool == g.active
            "members" -> f.minLong == null || g.memberCount >= f.minLong
            "contribution" -> inRange(g.contributionMinor, f)
            else -> true
        }
    }

    fun filterAccounts(profileId: Long, state: FilterState): List<Account> = applyCommon(store.accounts(profileId), state) { a, field, f ->
        when (field) {
            "type" -> f.values.contains(a.type.name)
            "currency" -> f.values.contains(a.currencyCode)
            "archived" -> f.bool == null || f.bool == a.archived
            else -> true
        }
    }

    fun filterCategories(profileId: Long, state: FilterState): List<Category> = applyCommon(store.categories(profileId), state) { c, field, f ->
        when (field) {
            "kind" -> f.values.contains(c.kind.name)
            "parent" -> f.values.contains(c.parentId?.toString() ?: "root")
            "archived" -> f.bool == null || f.bool == c.archived
            else -> true
        }
    }

    private fun <T> applyCommon(items: List<T>, state: FilterState, predicate: (T, String, FieldFilter) -> Boolean): List<T> =
        items.filter { item -> state.fields.all { f -> f.isEmpty || predicate(item, f.field, f) } }

    private fun inRange(value: Long, f: FieldFilter): Boolean =
        (f.minLong == null || value >= f.minLong!!) && (f.maxLong == null || value <= f.maxLong!!)

    // ------------------------------------------------------------ presets

    fun savePreset(profileId: Long, entity: EntityListType, name: String, state: FilterState, now: Long = System.currentTimeMillis()): SavedFilter =
        SavedFilter(id = 0, profileId = profileId, entityType = entity.name, name = name, json = state.toJson(), createdAt = now)

    fun loadPreset(preset: SavedFilter): FilterState? = FilterState.fromJson(preset.json)

    /** Human-readable chips for the active-filters bar (bilingual). */
    fun chips(profileId: Long, state: FilterState): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        state.fields.filter { !it.isEmpty }.forEach { f ->
            if (f.values.isNotEmpty()) {
                f.values.forEach { v ->
                    val el = elementsFor(profileId, state.entity, f.field).firstOrNull { it.value == v }
                    out += (el?.labelEn?.let { "${f.field}: $it" } ?: "${f.field}: $v") to (el?.labelAr ?: v)
                }
            }
            if (f.minLong != null || f.maxLong != null) {
                val min = f.minLong?.let { Money.format(it, baseCurrency) } ?: "…"
                val max = f.maxLong?.let { Money.format(it, baseCurrency) } ?: "…"
                out += "${f.field}: $min – $max" to "${f.field}: $min – $max"
            }
            if (!f.text.isNullOrBlank()) out += "${f.field}: ${f.text}" to "${f.field}: ${f.text}"
            f.bool?.let { b -> out += "${f.field}: ${if (b) "yes" else "no"}" to "${f.field}: ${if (b) "نعم" else "لا"}" }
        }
        return out
    }
}

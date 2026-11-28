package com.abulkhair.wealthlab.data.csv

import com.abulkhair.wealthlab.core.money.Money
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.AccountingStore
import com.abulkhair.wealthlab.domain.model.*

/**
 * CSV export/import (M17, D8). UTF-8 **with BOM** so Arabic opens correctly in Excel.
 *
 * Export columns are stable and documented in README:
 *   date,type,amount,currency,account,toAccount,category,subcategory,tags,note,rateToBase,receipt
 * Import is two-phase: [preview] parses rows without touching the database, [commit] writes them
 * through the AccountingEngine (so every rule still applies). Column mapping is data, not code.
 */
object CsvCodec {

    private const val BOM = "\uFEFF"

    val EXPORT_HEADER = listOf(
        "date", "type", "amount", "currency", "account", "toAccount", "category", "subcategory",
        "tags", "note", "rateToBase", "receipt"
    )

    fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + value.replace("\"", "\"\"") + "\"" else value

    fun row(values: List<String>): String = values.joinToString(",") { escape(it) }

    /** Full export of a profile as UTF-8-BOM CSV text. */
    fun export(store: AccountingStore, profileId: Id, arabic: Boolean = false): String {
        val accounts = store.accounts(profileId).associateBy { it.id }
        val cats = store.categories(profileId).associateBy { it.id }
        val tags = store.tags(profileId).associateBy { it.id }
        val attachments = (store as? InMemoryExtras)?.attachments?.groupBy { it.transactionId } ?: emptyMap()
        val sb = StringBuilder(BOM)
        sb.append(row(EXPORT_HEADER)).append("\r\n")
        store.transactions(profileId).sortedBy { it.dateMillis }.forEach { t ->
            val cat = t.categoryId?.let { cats[it] }
            val main = cat?.let { c -> if (c.parentId != null) cats[c.parentId] else c }
            sb.append(row(listOf(
                WlTime.formatDate(t.dateMillis, false),
                t.type.name,
                Money.toDecimal(t.amountMinor, t.currencyCode).toPlainString(),
                t.currencyCode,
                accounts[t.accountId]?.name ?: "",
                t.transferAccountId?.let { accounts[it]?.name } ?: "",
                main?.name ?: "",
                cat?.takeIf { it.parentId != null }?.name ?: "",
                t.tagIds.joinToString("|") { tags[it]?.name ?: "" },
                t.note,
                t.rateToBase.toPlainString(),
                attachments[t.id]?.firstOrNull()?.filePath ?: ""
            ))).append("\r\n")
        }
        return sb.toString()
    }

    /** RFC-4180-ish parser: quoted fields, embedded commas/newlines, BOM, CRLF. */
    fun parse(text: String): List<List<String>> {
        val src = text.removePrefix(BOM)
        val rows = mutableListOf<List<String>>()
        val field = StringBuilder()
        val current = mutableListOf<String>()
        var inQuotes = false
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                inQuotes && c == '"' && i + 1 < src.length && src[i + 1] == '"' -> { field.append('"'); i++ }
                c == '"' -> inQuotes = !inQuotes
                !inQuotes && c == ',' -> { current += field.toString(); field.clear() }
                !inQuotes && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < src.length && src[i + 1] == '\n') i++
                    current += field.toString(); field.clear()
                    if (current.any { it.isNotBlank() }) rows += current.toList()
                    current.clear()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || current.isNotEmpty()) {
            current += field.toString()
            if (current.any { it.isNotBlank() }) rows += current.toList()
        }
        return rows
    }

    /** Parsed row before commit; keeps the raw line so the preview can show exactly what will be written. */
    data class ParsedRow(
        val line: Int,
        val dateMillis: Long,
        val type: TxType,
        val amountMinor: Long,
        val currency: String,
        val accountName: String,
        val toAccountName: String?,
        val categoryName: String?,
        val subCategoryName: String?,
        val tags: List<String>,
        val note: String,
        val rate: java.math.BigDecimal?,
        val error: String? = null
    )

    /** Column index map produced by the mapping screen (M17). Defaults match [EXPORT_HEADER]. */
    data class ColumnMap(
        val date: Int = 0, val type: Int = 1, val amount: Int = 2, val currency: Int = 3,
        val account: Int = 4, val toAccount: Int = 5, val category: Int = 6, val subCategory: Int = 7,
        val tags: Int = 8, val note: Int = 9, val rate: Int = 10
    ) {
        companion object { fun default() = ColumnMap() }
    }

    fun preview(text: String, map: ColumnMap = ColumnMap.default(), baseCurrency: String = "EGP"): List<ParsedRow> {
        val rows = parse(text)
        if (rows.isEmpty()) return emptyList()
        val data = rows.drop(1) // header
        return data.mapIndexed { index, cells ->
            fun cell(i: Int): String = cells.getOrNull(i)?.trim() ?: ""
            val dateText = cell(map.date)
            val dateMillis = parseDate(dateText)
            val type = runCatching { TxType.valueOf(cell(map.type).uppercase().replace(" ", "_")) }.getOrNull()
                ?: when {
                    cell(map.type).contains("مصروف", true) -> TxType.EXPENSE
                    cell(map.type).contains("قبض", true) -> TxType.INCOME
                    else -> TxType.EXPENSE
                }
            val currency = cell(map.currency).uppercase().ifBlank { baseCurrency }
            val amount = Money.parseAmount(cell(map.amount))
            val error = when {
                dateMillis == null -> "bad_date"
                amount == null -> "bad_amount"
                cell(map.account).isBlank() -> "missing_account"
                else -> null
            }
            ParsedRow(
                line = index + 2,
                dateMillis = dateMillis ?: 0L,
                type = type,
                amountMinor = amount?.let { Money.fromDecimal(it, currency) } ?: 0L,
                currency = currency,
                accountName = cell(map.account),
                toAccountName = cell(map.toAccount).ifBlank { null },
                categoryName = cell(map.category).ifBlank { null },
                subCategoryName = cell(map.subCategory).ifBlank { null },
                tags = cell(map.tags).split('|').map { it.trim() }.filter { it.isNotBlank() },
                note = cell(map.note),
                rate = Money.parseAmount(cell(map.rate)),
                error = error
            )
        }
    }

    private fun parseDate(text: String): Long? {
        val western = com.abulkhair.wealthlab.core.money.ArabicNumerals.toWestern(text).trim()
        if (western.isBlank()) return null
        val patterns = listOf("d MMM yyyy", "yyyy-MM-dd", "d/M/yyyy", "dd/MM/yyyy", "M/d/yyyy")
        val zone = WlTime.zone()
        patterns.forEach { p ->
            runCatching {
                val fmt = java.time.format.DateTimeFormatter.ofPattern(p, java.util.Locale.forLanguageTag("ar-EG"))
                val date = java.time.LocalDate.parse(western, fmt)
                return WlTime.startOfDayMillis(date, zone)
            }
            runCatching {
                val fmt = java.time.format.DateTimeFormatter.ofPattern(p, java.util.Locale.ENGLISH)
                val date = java.time.LocalDate.parse(western, fmt)
                return WlTime.startOfDayMillis(date, zone)
            }
        }
        western.toLongOrNull()?.let { return it } // raw epoch millis
        return null
    }

    /** Interface so export can include receipts when the store provides them. */
    interface InMemoryExtras { val attachments: List<Attachment> }
}

/** Plain text report summary shared by reports and the assistant (D8). */
object ReportText {
    fun summary(store: AccountingStore, profileId: Id, range: LongRange, baseCurrency: String, arabic: Boolean): String {
        val reports = com.abulkhair.wealthlab.domain.engine.ReportEngine(store, baseCurrency)
        val s = reports.periodSummary(profileId, range)
        fun m(v: Long) = Money.format(v, baseCurrency, isArabic = arabic)
        return if (arabic) buildString {
            appendLine("ملخص مصنع الثروة")
            appendLine("الفترة: ${WlTime.formatDate(range.first, true)} — ${WlTime.formatDate(range.last, true)}")
            appendLine("قبض مكتسب: ${m(s.earnedIncomeMinor)}")
            appendLine("فلوس مقترضة (منفصلة): ${m(s.borrowedMoneyMinor)}")
            appendLine("حصيلة بيع أصول: ${m(s.assetSaleProceedsMinor)}")
            appendLine("مصروف معيشة: ${m(s.livingExpenseMinor)}")
            appendLine("سداد أصول ديون: ${m(s.principalRepaymentMinor)}")
            appendLine("تكاليف تمويل: ${m(s.financingCostMinor)}")
            appendLine("استثمارات: ${m(s.investmentOutMinor)}")
            append("الصافي: ${m(s.netCashflowMinor)}")
        } else buildString {
            appendLine("WealthLab summary")
            appendLine("Period: ${WlTime.formatDate(range.first, false)} — ${WlTime.formatDate(range.last, false)}")
            appendLine("Earned income: ${m(s.earnedIncomeMinor)}")
            appendLine("Borrowed money (separate): ${m(s.borrowedMoneyMinor)}")
            appendLine("Asset sale proceeds: ${m(s.assetSaleProceedsMinor)}")
            appendLine("Living expenses: ${m(s.livingExpenseMinor)}")
            appendLine("Principal repayments: ${m(s.principalRepaymentMinor)}")
            appendLine("Financing costs: ${m(s.financingCostMinor)}")
            appendLine("Investments: ${m(s.investmentOutMinor)}")
            append("Net cashflow: ${m(s.netCashflowMinor)}")
        }
    }
}

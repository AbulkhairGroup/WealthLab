package com.abulkhair.wealthlab.domain.assistant

import com.abulkhair.wealthlab.domain.model.*
import java.math.BigDecimal

/** A time window resolved from natural language. Carries both languages so answers stay bilingual. */
data class PeriodWindow(
    val range: LongRange,
    val en: String,
    val ar: String,
    val key: String
)

enum class Intent {
    TOTAL_ASSETS, LIABILITIES, NET_WORTH, INCOME, EXPENSES, DEBTS, PAYOFF, GOALS,
    SPEND_CATEGORY, SPEND_PROJECT, SPEND_GOAL, TOP_CATEGORIES, GOLD, BALANCES,
    /** M26 — «إيه اللي اتغير الأسبوع ده؟» answered from the Tracker. */
    WHAT_CHANGED,
    HELP, UNKNOWN
}

/** What the question is about (category, project, goal, debt, account…). */
data class EntityRef(val type: LinkedType, val id: Id, val name: String, val nameAr: String? = null) {
    fun display(arabic: Boolean): String = if (arabic) nameAr?.takeIf { it.isNotBlank() } ?: name else name
}

data class ParsedQuestion(
    val raw: String,
    val intent: Intent,
    val entity: EntityRef? = null,
    val period: PeriodWindow? = null,
    val amount: BigDecimal? = null,
    val arabic: Boolean = false,
    val confidence: Int = 0
)

/** One line of an answer's breakdown table. */
data class AnswerRow(
    val labelEn: String,
    val labelAr: String,
    val valueMinor: Long? = null,
    val valueText: String? = null,
    val emphasis: Boolean = false,
    val drillIds: List<Id> = emptyList(),
    val link: EntityRef? = null,
    /** secondary line, e.g. "31% of total expenses" */
    val noteEn: String? = null,
    val noteAr: String? = null
)

data class Answer(
    val en: String,
    val ar: String,
    val breakdown: List<AnswerRow> = emptyList(),
    val chart: List<Pair<String, Long>> = emptyList(),
    val period: PeriodWindow? = null,
    val currency: String = "EGP",
    val drillIds: List<Id> = emptyList(),
    val isProjection: Boolean = false,
    val templates: List<String> = emptyList(),
    val missingData: Boolean = false,
    val intent: Intent = Intent.UNKNOWN,
    val actionHint: String? = null
) {
    fun headline(arabic: Boolean) = if (arabic) ar else en
    fun shareText(arabic: Boolean): String = buildString {
        appendLine(headline(arabic))
        breakdown.forEach { r ->
            appendLine("• " + (if (arabic) r.labelAr else r.labelEn) + ": " +
                (r.valueText ?: ""))
        }
        period?.let { appendLine((if (arabic) "الفترة: " else "Period: ") + (if (arabic) it.ar else it.en)) }
        appendLine(if (arabic) "من مصنع الثروة — حساب على بياناتك إنت" else "From WealthLab — computed from your own recorded data")
    }
}

/** A parsed Quick Entry sentence turned into an editable draft (M21). Nothing is saved yet. */
data class QuickDraft(
    val raw: String,
    val arabic: Boolean,
    val type: TxType,
    val amountMinor: Long,
    val currencyCode: String,
    val accountId: Id?,
    val categoryId: Id?,
    val categoryLabelEn: String = "",
    val categoryLabelAr: String = "",
    val subCategoryId: Id? = null,
    val subCategoryLabelEn: String = "",
    val subCategoryLabelAr: String = "",
    val tagNames: List<String> = emptyList(),
    val note: String = "",
    val dateMillis: Long,
    val goalId: Id? = null,
    val projectId: Id? = null,
    val debtId: Id? = null,
    val confidence: Int = 0,
    val missing: List<String> = emptyList()
) {
    val readyToSave: Boolean get() = amountMinor > 0 && accountId != null
}

/** A contextual nudge shown on module screens (C7, M19). */
data class Insight(
    val id: String,
    val en: String,
    val ar: String,
    val severity: Severity = Severity.INFO,
    val actionRoute: String? = null,
    val dismissible: Boolean = true
) {
    enum class Severity { INFO, GOOD, WARN }
}

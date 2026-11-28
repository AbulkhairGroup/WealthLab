package com.abulkhair.wealthlab.domain.recurring

import com.abulkhair.wealthlab.core.json.Json
import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.engine.AccountingEngine
import com.abulkhair.wealthlab.domain.engine.AccountingStore
import com.abulkhair.wealthlab.domain.engine.EngineException
import com.abulkhair.wealthlab.domain.engine.TxDraft
import com.abulkhair.wealthlab.domain.model.*

/**
 * Recurring rules (M11, Step 9). A rule stores a transaction TEMPLATE as JSON and a next-run time.
 * Due rules generate exactly ONE transaction per missed period (never duplicates), keep the
 * recurringRuleId on what they generate (Section 8b), and stop at the end date or when paused.
 *
 * Pure JVM: unit-tested here, driven by WorkManager in the app.
 */
object RecurringEngine {

    /**
     * Next run strictly after [from], respecting DAILY/WEEKLY/MONTHLY/YEARLY and the interval.
     * Monthly keeps the day-of-month with clamping (31 Jan → 28/29 Feb), which is what people expect
     * from rent and installments.
     */
    fun nextRun(from: Long, frequency: Frequency, interval: Int): Long {
        val zone = WlTime.zone()
        val date = WlTime.toLocalDate(from, zone)
        val step = interval.coerceAtLeast(1)
        val next = when (frequency) {
            Frequency.DAILY -> date.plusDays(step.toLong())
            Frequency.WEEKLY -> date.plusWeeks(step.toLong())
            Frequency.MONTHLY -> date.plusMonths(step.toLong())
            Frequency.YEARLY -> date.plusYears(step.toLong())
        }
        // Keep the time-of-day of the rule (rent at 09:00 stays at 09:00).
        val time = WlTime.toLocalDateTime(from, zone).toLocalTime()
        return next.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    /** All run times that have fallen due up to [now] (bounded so a broken rule can't loop forever). */
    fun dueRuns(rule: RecurringRule, now: Long, maxCatchUp: Int = 120): List<Long> {
        if (!rule.active) return emptyList()
        val endDate = rule.endDateMillis
        if (endDate != null && rule.nextRunMillis > endDate) return emptyList()
        val out = mutableListOf<Long>()
        var next = rule.nextRunMillis
        var guard = 0
        while (next <= now && guard < maxCatchUp) {
            if (endDate != null && next > endDate) break
            out += next
            next = nextRun(next, rule.frequency, rule.interval)
            guard++
        }
        return out
    }

    /** Template <-> JSON. Everything the engine needs to replay the transaction. */
    data class Template(
        val type: TxType,
        val amountMinor: Long,
        val accountId: Id,
        val currencyCode: String? = null,
        val categoryId: Id? = null,
        val note: String = "",
        val transferAccountId: Id? = null,
        val goalId: Id? = null,
        val projectId: Id? = null,
        val debtId: Id? = null,
        val tagIds: List<Id> = emptyList()
    ) {
        fun toJson(): String = Json.obj(
            "type" to Json.str(type.name),
            "amountMinor" to Json.num(amountMinor),
            "accountId" to Json.num(accountId),
            "currencyCode" to Json.nullableStr(currencyCode),
            "categoryId" to Json.nullableLong(categoryId),
            "note" to Json.str(note),
            "transferAccountId" to Json.nullableLong(transferAccountId),
            "goalId" to Json.nullableLong(goalId),
            "projectId" to Json.nullableLong(projectId),
            "debtId" to Json.nullableLong(debtId),
            "tagIds" to Json.arr(tagIds.map { Json.num(it) })
        ).toJsonString()

        fun toDraft(profileId: Id, dateMillis: Long, ruleId: Id?): TxDraft = TxDraft(
            profileId = profileId, accountId = accountId, type = type, amountMinor = amountMinor,
            currencyCode = currencyCode, categoryId = categoryId, note = note, dateMillis = dateMillis,
            transferAccountId = transferAccountId, goalId = goalId, projectId = projectId, debtId = debtId,
            tagIds = tagIds, recurringRuleId = ruleId,
            goalAllocation = goalId != null && type == TxType.EXPENSE
        )

        companion object {
            fun fromJson(text: String): Template? {
                val j = Json.parse(text) ?: return null
                val type = runCatching { TxType.valueOf(j.str("type", "EXPENSE")) }.getOrNull() ?: return null
                val amount = j.long("amountMinor")
                val account = j.long("accountId")
                if (amount <= 0 || account == 0L) return null
                return Template(type, amount, account, j.strOrNull("currencyCode"), j.longOrNull("categoryId"),
                    j.str("note"), j.longOrNull("transferAccountId"), j.longOrNull("goalId"),
                    j.longOrNull("projectId"), j.longOrNull("debtId"),
                    j.arr("tagIds").mapNotNull { (it as? Json.Num)?.raw?.toLongOrNull() })
            }
        }
    }

    data class RunReport(val ruleId: Id, val generated: Int, val newNextRun: Long?, val failures: List<String>)

    /** Generates every due transaction for one rule and advances it. Atomic per rule. */
    fun runRule(store: AccountingStore, engine: AccountingEngine, rule: RecurringRule, now: Long): RunReport {
        val runs = dueRuns(rule, now)
        if (runs.isEmpty()) return RunReport(rule.id, 0, rule.nextRunMillis.takeIf { rule.active }, emptyList())
        val template = Template.fromJson(rule.templateJson)
            ?: return RunReport(rule.id, 0, rule.nextRunMillis, listOf("bad_template"))
        var generated = 0
        val failures = mutableListOf<String>()
        runs.forEach { date ->
            try {
                engine.record(template.toDraft(rule.profileId, date, rule.id))
                generated++
            } catch (e: EngineException) {
                failures += e.messageKey
            }
        }
        var next = rule.nextRunMillis
        runs.forEach { _ -> next = nextRun(next, rule.frequency, rule.interval) }
        val end = rule.endDateMillis
        val endReached = end != null && next > end
        store.updateRecurringRule(
            rule.copy(nextRunMillis = next, lastRunMillis = runs.last(), runCount = rule.runCount + generated,
                active = rule.active && !endReached)
        )
        return RunReport(rule.id, generated, next, failures)
    }

    /** Runs every due rule for a profile (called by the WorkManager worker). */
    fun runDueForProfile(store: AccountingStore, engine: AccountingEngine, profileId: Id, now: Long): List<RunReport> =
        store.atomic {
            store.recurringRules(profileId)
                .filter { it.active && it.nextRunMillis <= now }
                .map { runRule(store, engine, it, now) }
        }
}

package com.abulkhair.wealthlab.domain.export

import com.abulkhair.wealthlab.core.time.WlTime
import com.abulkhair.wealthlab.domain.tracker.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * M30 — scheduled LOCAL exports, engine half.
 *
 * The engine decides *what* runs and *what the file is called*; WorkManager (in `work/`) only wakes
 * the process up. Keeping the schedule arithmetic here means every rule below is unit-tested instead
 * of being buried in a Worker:
 *
 *  - Frequencies: 1h, 3h, 6h, 8h, 12h, daily, weekly, monthly. Android's periodic WorkManager floor
 *    is 15 minutes, so all of these are representable; nothing pretends to be exact.
 *  - Honesty: [reliabilityNoteKey] and [dozeDisclaimerKey] give the UI the sentences it must show —
 *    Doze delays periodic work, and the app says so instead of promising 03:00 sharp.
 *  - Naming: `wealthlab-<profile>-<period>-<YYYYMMDD-HHmm>.<ext>` exactly as the prompt specifies.
 *  - Retention: keep-last-N with automatic rotation, reported as a run outcome so it lands in the
 *    Tracker alongside successes and failures.
 *  - Two kinds that are never conflated: an encrypted BACKUP is restorable; PDF/CSV/MD exports are
 *    readable only ("للقراءة مش للاسترجاع").
 */
enum class ExportKind(val key: String, val extension: String, val restorable: Boolean) {
    BACKUP("backup", "enc", true),
    PDF("pdf", "pdf", false),
    CSV("csv", "csv", false),
    MARKDOWN("md", "md", false);

    /** Readable exports must never be presented as a restore path. */
    val readableOnly: Boolean get() = !restorable

    companion object {
        fun ofKey(k: String?): ExportKind = entries.firstOrNull { it.key == k } ?: BACKUP
    }
}

enum class ExportFrequency(val key: String, val everyMinutes: Long?) {
    HOUR_1("1h", 60),
    HOUR_3("3h", 180),
    HOUR_6("6h", 360),
    HOUR_8("8h", 480),
    HOUR_12("12h", 720),
    DAILY("daily", 1_440),
    WEEKLY("weekly", 10_080),
    MONTHLY("monthly", null);   // calendar month, not 30 days — see nextRunAfter

    companion object {
        fun ofKey(k: String?): ExportFrequency = entries.firstOrNull { it.key == k } ?: DAILY
    }
}

/** What a readable export covers. BACKUP ignores this (a backup is always everything). */
enum class ExportPeriod(val key: String) {
    DAY("day"), WEEK("week"), MONTH("month"), QUARTER("quarter"), YTD("ytd"), YEAR("year"), ALL_TIME("all_time");

    companion object {
        fun ofKey(k: String?): ExportPeriod = entries.firstOrNull { it.key == k } ?: MONTH
    }
}

data class ExportSchedule(
    val id: Long = 0L,
    val profileId: Long,
    val kind: ExportKind,
    val frequency: ExportFrequency,
    val period: ExportPeriod = ExportPeriod.MONTH,
    /** SAF tree uri the user picked; blank means "not configured yet" */
    val folderUri: String = "",
    val keepCount: Int = 10,
    val encrypt: Boolean = false,
    val active: Boolean = true,
    val nextRunMillis: Long = 0L,
    val lastRunMillis: Long? = null,
    val exactAlarms: Boolean = false,
    /** shown once per schedule when the export is written in plaintext */
    val plaintextWarningAcknowledged: Boolean = false,
    val name: String = ""
) {
    val isRestorable: Boolean get() = kind.restorable
    /** Readable exports must never be presented as a restore path. */
    val readableOnly: Boolean get() = !kind.restorable
}

/** One run's outcome — what the Worker records and what the Tracker shows. */
data class ExportRun(
    val scheduleId: Long,
    val fileName: String,
    val kind: ExportKind,
    val success: Boolean,
    val bytes: Long = 0L,
    val rotatedAway: List<String> = emptyList(),
    val failureKey: String = "",
    val finishedAtMillis: Long = 0L,
    val retry: Boolean = false
) {
    val rotatedCount: Int get() = rotatedAway.size
}

/** The pluggable side: tests use an in-memory writer, the app uses SAF/DocumentFile. */
interface ExportWriter {
    /** Writes [bytes] under [folderUri] with [fileName]; returns the size written. */
    fun write(folderUri: String, fileName: String, bytes: ByteArray): Long
    /** Existing file names in the folder, oldest-first is NOT guaranteed — rotation sorts by name. */
    fun list(folderUri: String): List<String>
    fun delete(folderUri: String, fileName: String)
}

/**
 * Schedule arithmetic + naming + retention. No I/O of its own beyond the injected [ExportWriter],
 * so every rule here is testable on a plain JVM.
 */
class ExportScheduler(
    private val writer: ExportWriter,
    private val auditStore: AuditStore? = null,
    private val now: () -> Long = { System.currentTimeMillis() }
) {

    companion object {
        /** WorkManager periodic work cannot run more often than this. */
        const val MIN_PERIODIC_MINUTES = 15L
        const val DEFAULT_KEEP = 10

        private val stamp: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.US)

        fun fileStamp(millis: Long): String = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), WlTime.zone()).format(stamp)
    }

    /** `wealthlab-<profile>-<period>-<YYYYMMDD-HHmm>.<ext>` */
    fun fileName(profileName: String, schedule: ExportSchedule, millis: Long = now()): String {
        val safeProfile = sanitize(profileName).ifBlank { "profile" }
        val period = if (schedule.kind.restorable) "all" else schedule.period.key
        return "wealthlab-$safeProfile-$period-${fileStamp(millis)}.${schedule.kind.extension}"
    }

    /** File-system safe: no separators, no quotes, no control characters, length-capped. */
    fun sanitize(name: String): String = name
        .trim()
        .map { ch -> if (ch.isLetterOrDigit() || ch == '-' || ch == '_') ch else '-' }
        .joinToString("")
        .replace(Regex("-+"), "-")
        .trim('-')
        .take(32)

    /**
     * Next run after [from]. Durations for hourly/daily/weekly; for MONTHLY the *calendar* month is
     * advanced so "monthly on the 31st" lands on the 28th/30th of a short month instead of drifting.
     */
    fun nextRunAfter(schedule: ExportSchedule, from: Long = now()): Long {
        val zone = WlTime.zone()
        return when (schedule.frequency) {
            ExportFrequency.MONTHLY -> {
                val ldt = LocalDateTime.ofInstant(Instant.ofEpochMilli(from), zone)
                val next = YearMonth.from(ldt).plusMonths(1)
                val day = minOf(ldt.dayOfMonth, next.lengthOfMonth())
                next.atDay(day).atTime(ldt.hour, ldt.minute).atZone(zone).toInstant().toEpochMilli()
            }
            else -> from + (schedule.frequency.everyMinutes ?: 1_440L) * 60_000L
        }
    }

    /** Clamps a requested frequency up to what Android can actually deliver, and says nothing false. */
    fun clampFrequency(minutes: Long): Long = maxOf(minutes, MIN_PERIODIC_MINUTES)

    /** i18n key for the plain Doze sentence the schedule editor must show. */
    fun dozeDisclaimerKey(): String = "export_doze_disclaimer"

    /** i18n key explaining restorable vs readable, shown on the file kind picker. */
    fun kindExplanationKey(kind: ExportKind): String =
        if (kind.restorable) "export_kind_backup" else "export_kind_readable"

    /**
     * Retention by NAME, because names embed the timestamp: sorting lexicographically sorts
     * chronologically for a fixed profile/period prefix. Files of another schedule that share the
     * same folder are never touched — the prefix is part of the filter.
     */
    fun filesFor(schedule: ExportSchedule, profileName: String, existing: List<String>): List<String> {
        val safeProfile = sanitize(profileName).ifBlank { "profile" }
        val period = if (schedule.kind.restorable) "all" else schedule.period.key
        val prefix = "wealthlab-$safeProfile-$period-"
        return existing.filter { it.startsWith(prefix) && it.endsWith(".${schedule.kind.extension}") }.sorted()
    }

    /** Which files fall outside keep-last-N — computed before writing so a failure rotates nothing. */
    fun rotationCandidates(
        schedule: ExportSchedule,
        profileName: String,
        existing: List<String>,
        incoming: String
    ): List<String> {
        val all = (filesFor(schedule, profileName, existing) + incoming).distinct().sorted()
        val keep = schedule.keepCount.coerceAtLeast(1)
        return if (all.size <= keep) emptyList() else all.dropLast(keep)
    }

    /**
     * Runs a schedule: writes the file, rotates old ones, records an [ExportRun] and (when a trail is
     * supplied) appends a Tracker event. Failures never throw — they come back as a run with a reason
     * and `retry = true`, because WorkManager should retry and the user should see why.
     */
    fun run(
        schedule: ExportSchedule,
        profileName: String,
        content: () -> ByteArray,
        atMillis: Long = now()
    ): ExportRun {
        val name = fileName(profileName, schedule, atMillis)
        if (schedule.folderUri.isBlank()) {
            return fail(schedule, name, "export_err_no_folder", atMillis).also { record(schedule, it) }
        }
        val bytes = try {
            content()
        } catch (e: Exception) {
            return fail(schedule, name, "export_err_content", atMillis).also { record(schedule, it) }
        }
        return try {
            val size = writer.write(schedule.folderUri, name, bytes)
            var rotated = emptyList<String>()
            val run = ExportRun(
                scheduleId = schedule.id,
                fileName = name,
                kind = schedule.kind,
                success = true,
                bytes = size,
                finishedAtMillis = atMillis
            )
            rotated = rotationCandidates(schedule, profileName, writer.list(schedule.folderUri), name)
            rotated.forEach { old -> runCatching { writer.delete(schedule.folderUri, old) } }
            run.copy(rotatedAway = rotated).also { record(schedule, it) }
        } catch (e: Exception) {
            fail(schedule, name, "export_err_write", atMillis).also { record(schedule, it) }
        }
    }

    /** Estimated size before saving, so the schedule editor can show it (prompt requirement). */
    fun estimateBytes(profileName: String, kind: ExportKind, transactionCount: Int, assetCount: Int): Long =
        when (kind) {
            ExportKind.BACKUP -> 2_048L + transactionCount * 420L + assetCount * 260L
            ExportKind.CSV -> 256L + transactionCount * 120L
            ExportKind.MARKDOWN -> 512L + transactionCount * 180L
            ExportKind.PDF -> 24_576L + transactionCount * 90L
        }

    private fun fail(schedule: ExportSchedule, name: String, key: String, at: Long) = ExportRun(
        scheduleId = schedule.id,
        fileName = name,
        kind = schedule.kind,
        success = false,
        failureKey = key,
        finishedAtMillis = at,
        retry = true
    )

    private fun record(schedule: ExportSchedule, run: ExportRun) {
        auditStore?.append(
            AuditRecorder.event(
                profileId = schedule.profileId,
                module = AuditModule.EXPORT_SCHEDULE,
                recordId = schedule.id,
                action = if (run.success) AuditAction.EXPORT else AuditAction.STATUS,
                actorKind = ActorKind.SYSTEM,
                note = if (run.success) run.fileName else run.failureKey,
                changes = buildList {
                    add(FieldChange("file", null, run.fileName))
                    if (run.success) add(FieldChange("bytes", null, run.bytes.toString()))
                    if (run.rotatedAway.isNotEmpty()) add(FieldChange("rotated", null, run.rotatedAway.joinToString(",")))
                },
                createdAt = run.finishedAtMillis
            )
        )
    }
}

/**
 * Content shaping for the readable formats. CSV is UTF-8 **with a BOM** because Excel needs it to
 * read Arabic without mojibake, and the Markdown/CSV headers carry the "not restorable" warning so a
 * file that leaves the app can never be mistaken for a backup.
 */
object ExportContent {

    const val BOM = "\uFEFF"


    fun periodRange(period: ExportPeriod, anchor: LocalDate): Pair<LocalDate, LocalDate> = when (period) {
        ExportPeriod.DAY -> anchor to anchor
        ExportPeriod.WEEK -> {
            val monday = anchor.with(WeekFields.ISO.dayOfWeek(), 1)
            monday to monday.plusDays(6)
        }
        ExportPeriod.MONTH -> {
            val ym = YearMonth.from(anchor)
            ym.atDay(1) to ym.atEndOfMonth()
        }
        ExportPeriod.QUARTER -> {
            val firstMonth = ((anchor.monthValue - 1) / 3) * 3 + 1
            val start = LocalDate.of(anchor.year, firstMonth, 1)
            start to start.plusMonths(3).minusDays(1)
        }
        ExportPeriod.YTD -> LocalDate.of(anchor.year, 1, 1) to anchor
        ExportPeriod.YEAR -> LocalDate.of(anchor.year, 1, 1) to LocalDate.of(anchor.year, 12, 31)
        ExportPeriod.ALL_TIME -> LocalDate.of(1970, 1, 1) to anchor
    }

    /** A row of a readable export. Amounts are pre-formatted strings: exports never re-round money. */
    data class Row(
        val date: String,
        val type: String,
        val category: String,
        val amount: String,
        val currency: String,
        val note: String
    )

    fun csv(rows: List<Row>, warningLine: String): ByteArray {
        val sb = StringBuilder(BOM)
        sb.append(escape(warningLine)).append("\r\n")
        sb.append("date,type,category,amount,currency,note\r\n")
        rows.forEach { r ->
            sb.append(escape(r.date)).append(',')
                .append(escape(r.type)).append(',')
                .append(escape(r.category)).append(',')
                .append(escape(r.amount)).append(',')
                .append(escape(r.currency)).append(',')
                .append(escape(r.note)).append("\r\n")
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun markdown(title: String, warningLine: String, sections: List<Pair<String, List<String>>>, totals: List<Pair<String, String>>): ByteArray {
        val sb = StringBuilder()
        sb.append("# ").append(title).append("\n\n")
        sb.append("> ").append(warningLine).append("\n\n")
        if (totals.isNotEmpty()) {
            sb.append("| | |\n|---|---|\n")
            totals.forEach { (k, v) -> sb.append("| ").append(k).append(" | ").append(v).append(" |\n") }
            sb.append('\n')
        }
        sections.forEach { (heading, lines) ->
            sb.append("## ").append(heading).append("\n\n")
            lines.forEach { sb.append("- ").append(it).append('\n') }
            sb.append('\n')
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /**
     * RFC 4180 quoting: double the quotes and wrap when the value contains a comma, a quote or a
     * newline. The Arabic comma (U+060C) is included on purpose: Excel on an Arabic locale can treat
     * "،" as its list separator, so an unquoted field would split into two columns there.
     */
    fun escape(v: String): String {
        val needsQuotes = v.any { it == ',' || it == '\u060C' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + v.replace("\"", "\"\"") + "\"" else v
    }
}

package com.abulkhair.wealthlab.core.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * All timestamps are epoch millis in UTC; display uses the device zone (java.time, desugared).
 * Dates are computed on LocalDate so a "month" is always a calendar month in the user's zone.
 */
object WlTime {

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun nowMillis(): Long = System.currentTimeMillis()

    fun toLocalDate(millis: Long, zone: ZoneId = zone()): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun toLocalDateTime(millis: Long, zone: ZoneId = zone()): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    /** Start of that local day in epoch millis. */
    fun startOfDayMillis(date: LocalDate, zone: ZoneId = zone()): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun endOfDayMillis(date: LocalDate, zone: ZoneId = zone()): Long =
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

    fun dayRange(date: LocalDate, zone: ZoneId = zone()): LongRange =
        startOfDayMillis(date, zone)..endOfDayMillis(date, zone)

    fun monthRange(ym: YearMonth, zone: ZoneId = zone()): LongRange =
        ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()..
            (ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1)

    fun yearRange(year: Int, zone: ZoneId = zone()): LongRange =
        LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()..
            (LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() - 1)

    fun currentMonth(zone: ZoneId = zone()): YearMonth = YearMonth.now(zone)

    fun monthOf(millis: Long, zone: ZoneId = zone()): YearMonth = YearMonth.from(toLocalDate(millis, zone))

    fun daysBetween(from: LocalDate, to: LocalDate): Long = ChronoUnit.DAYS.between(from, to)

    fun addMonths(date: LocalDate, months: Long): LocalDate = date.plusMonths(months)

    /** "12 Mar 2026" (en) / "١٢ مارس ٢٠٢٦" (ar) — digits converted by the caller's formatter. */
    fun formatDate(millis: Long, isArabic: Boolean, eastern: Boolean = false, zone: ZoneId = zone()): String {
        val d = toLocalDate(millis, zone)
        val pattern = if (isArabic) "d MMM yyyy" else "d MMM yyyy"
        val locale = if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        val text = d.format(DateTimeFormatter.ofPattern(pattern, locale))
        return if (eastern) com.abulkhair.wealthlab.core.money.ArabicNumerals.toEastern(text) else text
    }

    fun formatDateTime(millis: Long, isArabic: Boolean, eastern: Boolean = false, zone: ZoneId = zone()): String {
        val dt = toLocalDateTime(millis, zone)
        val locale = if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        val text = dt.format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", locale))
        return if (eastern) com.abulkhair.wealthlab.core.money.ArabicNumerals.toEastern(text) else text
    }

    fun monthLabel(ym: YearMonth, isArabic: Boolean, eastern: Boolean = false): String {
        val locale = if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        val text = ym.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
        return if (eastern) com.abulkhair.wealthlab.core.money.ArabicNumerals.toEastern(text) else text
    }

    fun monthLabelShort(ym: YearMonth, isArabic: Boolean): String {
        val locale = if (isArabic) Locale.forLanguageTag("ar-EG") else Locale.ENGLISH
        return ym.atDay(1).format(DateTimeFormatter.ofPattern("MMM", locale))
    }

    /** Hijri (Umm al-Qura when available) shown next to Gregorian per D4. */
    fun hijriLabel(millis: Long, isArabic: Boolean, eastern: Boolean = false, zone: ZoneId = zone()): String? =
        try {
            val d = toLocalDate(millis, zone)
            val locale = if (isArabic) Locale.forLanguageTag("ar-SA-u-ca-islamic-umalqura") else Locale.forLanguageTag("en-u-ca-islamic-umalqura")
            val text = d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)) + if (isArabic) " هـ" else " AH"
            if (eastern) com.abulkhair.wealthlab.core.money.ArabicNumerals.toEastern(text) else text
        } catch (_: Exception) { null }

    fun weekdayIndex(date: LocalDate, weekStartsMonday: Boolean = true): Int {
        val dow: DayOfWeek = date.dayOfWeek
        return if (weekStartsMonday) dow.value - 1 else dow.value % 7
    }

    /** Days in the month grid starting on [weekStartsMonday]. */
    fun monthGrid(ym: YearMonth): List<LocalDate> {
        val first = ym.atDay(1)
        val lead = weekdayIndex(first, weekStartsMonday = true)
        val start = first.minusDays(lead.toLong())
        val total = ((lead + ym.lengthOfMonth() + 6) / 7) * 7
        return (0 until total).map { start.plusDays(it.toLong()) }
    }

    fun greetingKey(hour: Int): String = when {
        hour < 5 -> "greeting_night"
        hour < 12 -> "greeting_morning"
        hour < 17 -> "greeting_afternoon"
        else -> "greeting_evening"
    }
}

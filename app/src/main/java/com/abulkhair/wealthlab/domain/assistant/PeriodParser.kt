package com.abulkhair.wealthlab.domain.assistant

import com.abulkhair.wealthlab.core.time.WlTime
import java.time.LocalDate
import java.time.YearMonth

/**
 * Resolves period phrases in Arabic and English to concrete real date ranges (Q12, F10).
 * Unknown or absent period = this month, which is what people mean when they ask about "المصروف".
 */
object PeriodParser {

    private val thisMonth = listOf("الشهر ده", "هذا الشهر", "الشهر الحالي", "this month", "current month", "the month")
    private val lastMonth = listOf("الشهر اللي فات", "الشهر الماضي", "الشهر اللى فات", "last month", "previous month")
    private val thisYear = listOf("السنه دي", "هذه السنه", "السنه الحاليه", "this year", "current year")
    private val lastYear = listOf("السنه اللي فاتت", "السنه الماضيه", "last year")
    private val today = listOf("النهارده", "اليوم", "today")
    private val yesterday = listOf("امبارح", "امس", "أمس", "yesterday")
    private val thisWeek = listOf("الاسبوع ده", "هذا الاسبوع", "this week")
    private val last7 = listOf("اخر 7 ايام", "آخر 7 أيام", "اخر سبع ايام", "last 7 days", "past week", "last week")
    private val last30 = listOf("اخر 30 يوم", "آخر 30 يوم", "last 30 days", "past month")
    private val last3m = listOf("اخر 3 شهور", "آخر 3 شهور", "اخر تلات شهور", "last 3 months", "past 3 months")
    private val last6m = listOf("اخر 6 شهور", "آخر 6 شهور", "last 6 months")
    private val allTime = listOf("من الاول", "كل الفترات", "all time", "ever", "everything", "طول الفتره")

    fun resolve(question: String, now: Long = System.currentTimeMillis()): PeriodWindow {
        val zone = WlTime.zone()
        val todayDate = WlTime.toLocalDate(now, zone)
        val text = TextNormalizer.normalize(question)

        fun monthWindow(ym: YearMonth, key: String, en: String, ar: String) =
            PeriodWindow(WlTime.monthRange(ym, zone), en, ar, key)

        fun days(n: Long, key: String, en: String, ar: String): PeriodWindow {
            val start = todayDate.minusDays(n - 1)
            return PeriodWindow(WlTime.startOfDayMillis(start, zone)..WlTime.endOfDayMillis(todayDate, zone), en, ar, key)
        }

        when {
            TextNormalizer.containsAny(text, thisMonth) -> return monthWindow(YearMonth.from(todayDate), "this_month", "This month", "الشهر ده")
            TextNormalizer.containsAny(text, lastMonth) -> {
                val ym = YearMonth.from(todayDate).minusMonths(1)
                return monthWindow(ym, "last_month", "Last month", "الشهر اللي فات")
            }
            TextNormalizer.containsAny(text, thisYear) -> return PeriodWindow(WlTime.yearRange(todayDate.year, zone), "this_year", "This year", "السنة دي")
            TextNormalizer.containsAny(text, lastYear) -> return PeriodWindow(WlTime.yearRange(todayDate.year - 1, zone), "last_year", "Last year", "السنة اللي فاتت")
            TextNormalizer.containsAny(text, today) -> return PeriodWindow(WlTime.dayRange(todayDate, zone), "today", "Today", "النهارده")
            TextNormalizer.containsAny(text, yesterday) -> {
                val d = todayDate.minusDays(1)
                return PeriodWindow(WlTime.dayRange(d, zone), "yesterday", "Yesterday", "أمس")
            }
            TextNormalizer.containsAny(text, thisWeek) -> {
                val start = todayDate.minusDays((todayDate.dayOfWeek.value - 1).toLong())
                return PeriodWindow(WlTime.startOfDayMillis(start, zone)..WlTime.endOfDayMillis(todayDate, zone), "this_week", "This week", "الأسبوع ده")
            }
            TextNormalizer.containsAny(text, last3m) -> return days(91, "last_3_months", "Last 3 months", "آخر 3 شهور")
            TextNormalizer.containsAny(text, last6m) -> return days(182, "last_6_months", "Last 6 months", "آخر 6 شهور")
            TextNormalizer.containsAny(text, last30) -> return days(30, "last_30_days", "Last 30 days", "آخر 30 يوم")
            TextNormalizer.containsAny(text, last7) -> return days(7, "last_7_days", "Last 7 days", "آخر 7 أيام")
            TextNormalizer.containsAny(text, allTime) -> return PeriodWindow(0L..Long.MAX_VALUE, "All time", "كل الفترات", "all_time")
        }
        // Explicit "in March" style month names (Arabic + English)
        val monthNames = listOf(
            1 to listOf("يناير", "january", "jan"), 2 to listOf("فبراير", "february", "feb"),
            3 to listOf("مارس", "march", "mar"), 4 to listOf("ابريل", "april", "apr"),
            5 to listOf("مايو", "may"), 6 to listOf("يونيو", "june", "jun"),
            7 to listOf("يوليو", "july", "jul"), 8 to listOf("اغسطس", "august", "aug"),
            9 to listOf("سبتمبر", "september", "sep"), 10 to listOf("اكتوبر", "october", "oct"),
            11 to listOf("نوفمبر", "november", "nov"), 12 to listOf("ديسمبر", "december", "dec")
        )
        for ((m, names) in monthNames) {
            if (TextNormalizer.containsAny(text, names)) {
                var ym = YearMonth.of(todayDate.year, m)
                if (ym.isAfter(YearMonth.from(todayDate))) ym = ym.minusYears(1)
                val en = ym.atDay(1).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.ENGLISH))
                return PeriodWindow(WlTime.monthRange(ym, zone), en, "الشهر ده", "month_names")
            }
        }
        // default
        return monthWindow(YearMonth.from(todayDate), "this_month", "This month", "الشهر ده")
    }

    fun monthRangeOrCustom(from: Long?, to: Long?): PeriodWindow {
        if (from == null || to == null) return resolve("", System.currentTimeMillis())
        val zone = WlTime.zone()
        val a = WlTime.toLocalDate(from, zone)
        val b = WlTime.toLocalDate(to, zone)
        val en = WlTime.formatDate(from, false) + " – " + WlTime.formatDate(to, false)
        val ar = WlTime.formatDate(from, true) + " – " + WlTime.formatDate(to, true)
        return PeriodWindow(WlTime.startOfDayMillis(a, zone)..WlTime.endOfDayMillis(b, zone), en, ar, "custom")
    }

    fun label(window: PeriodWindow, arabic: Boolean): String = if (arabic) window.ar else window.en

    /** Convenience for UI presets. */
    fun preset(key: String, now: Long = System.currentTimeMillis()): PeriodWindow {
        val zone = WlTime.zone()
        val today = WlTime.toLocalDate(now, zone)
        val thisMonth = YearMonth.from(today)
        return when (key) {
            "this_month" -> PeriodWindow(WlTime.monthRange(thisMonth, zone), "This month", "الشهر ده", key)
            "last_month" -> PeriodWindow(WlTime.monthRange(thisMonth.minusMonths(1), zone), "Last month", "الشهر اللي فات", key)
            "this_year" -> PeriodWindow(WlTime.yearRange(today.year, zone), "This year", "السنة دي", key)
            "last_7_days" -> PeriodWindow(WlTime.startOfDayMillis(today.minusDays(6), zone)..WlTime.endOfDayMillis(today, zone), "Last 7 days", "آخر 7 أيام", key)
            "last_30_days" -> PeriodWindow(WlTime.startOfDayMillis(today.minusDays(29), zone)..WlTime.endOfDayMillis(today, zone), "Last 30 days", "آخر 30 يوم", key)
            else -> PeriodWindow(WlTime.monthRange(thisMonth, zone), "This month", "الشهر ده", "this_month")
        }
    }

    fun lastMonthRange(now: Long = System.currentTimeMillis()): LongRange =
        WlTime.monthRange(YearMonth.from(WlTime.toLocalDate(now)).minusMonths(1))
}

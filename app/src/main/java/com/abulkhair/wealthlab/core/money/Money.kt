package com.abulkhair.wealthlab.core.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale

/**
 * Money is ALWAYS stored as Long minor units (piastrs for EGP) and NEVER as Float/Double.
 * Exchange rates are BigDecimal and are persisted as Strings (see [RateCodec]).
 */
object Money {

    /** Decimal places per currency code. Everything else defaults to 2. */
    private val scales: Map<String, Int> = mapOf(
        "EGP" to 2, "USD" to 2, "EUR" to 2, "GBP" to 2, "SAR" to 2, "AED" to 2,
        "QAR" to 2, "KWD" to 3, "BHD" to 3, "OMR" to 3, "JOD" to 3, "JPY" to 0,
        "IQD" to 0, "DZD" to 2, "TND" to 3, "LYD" to 3, "MAD" to 2, "SDG" to 2,
        "TRY" to 2, "CHF" to 2, "CAD" to 2, "AUD" to 2, "CNY" to 2
    )

    fun scaleOf(code: String): Int = scales[code.uppercase(Locale.ROOT)] ?: 2

    fun isKnown(code: String): Boolean =
        code.length == 3 && try { Currency.getInstance(code.uppercase(Locale.ROOT)); true } catch (_: Exception) { scales.containsKey(code.uppercase(Locale.ROOT)) }

    fun pow10(n: Int): Long {
        var r = 1L
        repeat(n) { r *= 10L }
        return r
    }

    fun toDecimal(minor: Long, code: String): BigDecimal =
        BigDecimal.valueOf(minor).divide(BigDecimal.valueOf(pow10(scaleOf(code))), scaleOf(code), RoundingMode.HALF_UP)

    /** Minor units from a decimal amount typed by a human, rounding HALF_UP. */
    fun fromDecimal(amount: BigDecimal, code: String): Long =
        amount.multiply(BigDecimal.valueOf(pow10(scaleOf(code)))).setScale(0, RoundingMode.HALF_UP).longValueExact()

    /**
     * Converts [minor] in [fromCode] into base-currency minor units using [rateToBase]
     * (1 unit of fromCode = rateToBase units of base). Rounds once, HALF_UP.
     */
    fun convertToBaseMinor(minor: Long, fromCode: String, baseCode: String, rateToBase: BigDecimal): Long {
        if (fromCode.equals(baseCode, ignoreCase = true)) return minor
        val from = BigDecimal.valueOf(minor).divide(BigDecimal.valueOf(pow10(scaleOf(fromCode))), 10, RoundingMode.HALF_UP)
        val base = from.multiply(rateToBase)
        return base.multiply(BigDecimal.valueOf(pow10(scaleOf(baseCode)))).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Parses "1,250.75", "١٢٥٠٫٧٥", "1250,75" etc. Returns null when unparseable. */
    fun parseAmount(raw: String): BigDecimal? {
        var s = ArabicNumerals.toWestern(raw).trim()
        if (s.isEmpty()) return null
        s = s.replace("\u00A0", "").replace(" ", "")
        s = s.replace("٫", ".").replace("`", "")
        // Keep a single decimal separator: the LAST '.' or ','.
        val lastDot = s.lastIndexOf('.'); val lastComma = s.lastIndexOf(',')
        val decPos = maxOf(lastDot, lastComma)
        val sb = StringBuilder()
        s.forEachIndexed { i, c ->
            when {
                c.isDigit() -> sb.append(c)
                c == '-' && sb.isEmpty() -> sb.append('-')
                i == decPos -> sb.append('.')
            }
        }
        val cleaned = sb.toString()
        if (cleaned.isEmpty() || cleaned == "-") return null
        return cleaned.toBigDecimalOrNull()
    }

    /** 1 234 567.89 style grouping, always Western digits unless [eastern] is on. */
    fun group(minor: Long, code: String, eastern: Boolean = false, grouping: Boolean = true): String {
        val scale = scaleOf(code)
        val sym = DecimalFormatSymbols(Locale.US)
        sym.groupingSeparator = ','
        sym.decimalSeparator = '.'
        val pattern = buildString {
            if (grouping) append("#,##0") else append("0")
            if (scale > 0) { append('.'); repeat(scale) { append('0') } }
        }
        val df = DecimalFormat(pattern, sym)
        df.roundingMode = RoundingMode.HALF_UP
        val s = df.format(toDecimal(minor, code))
        return if (eastern) ArabicNumerals.toEastern(s) else s
    }

    /** Symbol shown to humans: "EGP" in English, «ج.م» in Arabic. */
    fun symbol(code: String, lang: LangLike): String {
        if (code.equals("EGP", true)) return if (lang.isArabic) "ج.م" else "EGP"
        return code.uppercase(Locale.ROOT)
    }

    fun format(minor: Long, code: String, eastern: Boolean = false, isArabic: Boolean = false): String {
        val sym = symbol(code, if (isArabic) LangLike.AR else LangLike.EN)
        val num = group(minor, code, eastern)
        return if (isArabic) "$num $sym" else "$sym $num"
    }

    /** Signed format used in lists: "+EGP 12.00" / "−EGP 12.00" (true minus sign). */
    fun signed(minor: Long, code: String, eastern: Boolean = false, isArabic: Boolean = false): String {
        val body = format(kotlin.math.abs(minor), code, eastern, isArabic)
        return when {
            minor > 0 -> "+$body"
            minor < 0 -> "\u2212$body"
            else -> body
        }
    }

    fun percent(part: Long, whole: Long): Int =
        if (whole == 0L) 0 else ((part.toDouble() / whole.toDouble()) * 100.0).toInt()

    fun sum(values: Iterable<Long>): Long = values.sum()
}

/** Tiny interface so [Money.symbol] stays independent of the i18n module. */
enum class LangLike(val isArabic: Boolean) { EN(false), AR(true) }

object ArabicNumerals {
    private const val EASTERN = "٠١٢٣٤٥٦٧٨٩"
    private const val WESTERN = "0123456789"

    fun toWestern(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            val i = EASTERN.indexOf(c)
            // Arabic decimal separator / thousands separator normalised by callers.
            if (i >= 0) sb.append(WESTERN[i]) else if (c == '٫' || c == '٬') sb.append(if (c == '٫') '.' else ',') else sb.append(c)
        }
        return sb.toString()
    }

    fun toEastern(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            val i = WESTERN.indexOf(c)
            sb.append(if (i >= 0) EASTERN[i] else c)
        }
        return sb.toString()
    }

    fun numbersOnly(s: String): String = s.filter { it in '0'..'9' || it in '٠'..'٩' || it == '.' || it == '٫' }
}

/** Serialises BigDecimal rates losslessly into Room TEXT columns. */
object RateCodec {
    fun encode(r: BigDecimal): String = r.stripTrailingZeros().toPlainString()
    fun decode(s: String): BigDecimal? = try { BigDecimal(s) } catch (_: NumberFormatException) { null }
}

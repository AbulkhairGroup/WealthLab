package com.abulkhair.wealthlab.domain.calc

import com.abulkhair.wealthlab.core.money.ArabicNumerals
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/**
 * M29 — the inline calculator, as a pure decimal engine.
 *
 * Rules that the whole app depends on:
 *  - BigDecimal only. A float never touches a money value anywhere in WealthLab.
 *  - Full precedence: parentheses > unary sign > × ÷ > + −, left-associative within a level.
 *  - Digits may be Eastern (٠-٩) or Western (0-9); decimal separators may be "." or "٫"; "،" is a
 *    thousands separator that most Arabic keyboards produce and is therefore ignored rather than
 *    rejecting the whole expression.
 *  - "%" may be a postfix (50% -> 0.5) and a binary "percent of" operator (200 + 10% -> 220), which
 *    is what people actually type when they add tax or a tip.
 *  - Division by zero, unbalanced parentheses, a dangling operator and an empty field all come back
 *    as [CalcError] values with an i18n key — the UI shows a sentence, never a stack trace.
 *
 * The evaluator never rounds intermediate steps; it divides with [MathContext.DECIMAL128] and rounds
 * ONCE at the end into the field's minor units, which is what the user expects when the field shows
 * two decimals.
 */
object ExpressionEvaluator {

    /** Errors carry an i18n key so both languages stay in sync with [com.abulkhair.wealthlab.core.text.Strings]. */
    enum class CalcError(val key: String) {
        EMPTY("calc_err_empty"),
        MALFORMED("calc_err_malformed"),
        UNBALANCED("calc_err_unbalanced"),
        DIVIDE_BY_ZERO("calc_err_div_zero"),
        TRAILING_OPERATOR("calc_err_trailing_op"),
        TOO_LONG("calc_err_too_long")
    }

    /** A successful evaluation: the exact value plus the display/rounding helpers. */
    data class Result(
        val value: BigDecimal,
        /** the expression as the user typed it (for history and for the record's details) */
        val expression: String
    ) {
        /** Rounds into minor units (2 dp for money, 3 dp for grams) exactly once. */
        fun minorUnits(scale: Int = 2, rounding: RoundingMode = RoundingMode.HALF_UP): Long =
            value.setScale(scale, rounding).movePointRight(scale).setScale(0, rounding).longValueExact()

        /** Value rounded for display at [scale] decimals. */
        fun display(scale: Int = 2): String = value.setScale(scale, RoundingMode.HALF_UP).toPlainString()
    }

    sealed interface Outcome {
        data class Ok(val result: Result) : Outcome
        data class Failed(val error: CalcError, val position: Int = -1) : Outcome
    }

    /** Convenience for the preview line under a field: value or null. */
    fun preview(expression: String, scale: Int = 2): String? =
        when (val o = evaluate(expression)) {
            is Outcome.Ok -> o.result.display(scale)
            is Outcome.Failed -> null
        }

    /** Applies an expression to a field, returning minor units or an error key for an inline message. */
    fun applyMinor(expression: String, scale: Int = 2): Pair<Long?, CalcError?> =
        when (val o = evaluate(expression)) {
            is Outcome.Ok -> o.result.minorUnits(scale) to null
            is Outcome.Failed -> null to o.error
        }

    private const val MAX_LENGTH = 160

    fun evaluate(raw: String): Outcome {
        val normalized = normalize(raw)
        if (normalized.isBlank()) return Outcome.Failed(CalcError.EMPTY)
        if (normalized.length > MAX_LENGTH) return Outcome.Failed(CalcError.TOO_LONG)
        val parser = Parser(normalized)
        return try {
            val value = parser.parseExpression()
            if (!parser.balanced) return Outcome.Failed(CalcError.UNBALANCED, parser.balancedAt)
            if (!parser.atEnd()) return Outcome.Failed(CalcError.MALFORMED, parser.pos())
            if (parser.sawDivideByZero) return Outcome.Failed(CalcError.DIVIDE_BY_ZERO, parser.divideByZeroAt)
            Outcome.Ok(Result(value.stripTrailingZeros(), raw.trim()))
        } catch (e: Parser.TrailingOperator) {
            // "5+(" ends inside a group: that is a missing parenthesis, not a dangling operator
            if (!parser.endedInsideGroup() && parser.insideGroup()) Outcome.Failed(CalcError.UNBALANCED, e.pos)
            else Outcome.Failed(CalcError.TRAILING_OPERATOR, e.pos)
        } catch (e: Parser.Unbalanced) {
            Outcome.Failed(CalcError.UNBALANCED, e.pos)
        } catch (e: Parser.Malformed) {
            Outcome.Failed(CalcError.MALFORMED, e.pos)
        }
    }

    /**
     * Digit and separator normalization. Kept separate and public so Quick Entry can reuse it on free
     * text (M21) without duplicating the Eastern-digit table.
     */
    fun normalize(input: String): String {
        var s = ArabicNumerals.toWestern(input)
        s = s.replace('\u00A0', ' ')
        s = s.replace('٫', '.')          // Arabic decimal separator (U+066B)
        s = s.replace('٬', ',')          // Arabic thousands separator (U+066C)
        s = s.replace('\u060C', ',')     // Arabic comma — the key an Arabic keyboard actually has
        s = s.replace('×', '*').replace('÷', '/')
        s = s.replace('−', '-').replace('–', '-').replace('—', '-')
        s = s.replace('٫', '.')
        return s.trim()
    }

    // ------------------------------------------------------------------ recursive descent

    private class Parser(private val src: String) {
        var pos = 0
        var balanced = true
        var balancedAt = -1
        var sawDivideByZero = false
        var divideByZeroAt = -1
        private var openGroups = 0

        class TrailingOperator(val pos: Int) : RuntimeException()
        class Unbalanced(val pos: Int) : RuntimeException()
        class Malformed(val pos: Int) : RuntimeException()

        fun atEnd(): Boolean = skipSpacesAndSeparators() >= src.length

        /** True when the string ended while a group was still open. */
        fun endedInsideGroup(): Boolean = !balanced

        fun insideGroup(): Boolean = openGroups > 0
        fun pos(): Int = pos

        private fun skipSpacesAndSeparators(): Int {
            // "،" / "," between groups are decorative; between operands they would be a thousands
            // separator typed by an Arabic keyboard ("١٢،٥٠٠" is 12500.50 in some layouts, so a comma
            // followed by exactly three digits and no decimal point is treated as grouping).
            while (pos < src.length && src[pos].isWhitespace()) pos++
            return pos
        }

        private fun peek(): Char? {
            skipSpacesAndSeparators()
            return if (pos < src.length) src[pos] else null
        }

        /**
         * A parsed operand plus whether it was written as a percentage. "200 + 10%" is read the way a
         * pocket calculator reads it — ten percent OF the left operand (220) — because that is what
         * people type when they add tax or a tip. On its own, "50%" is simply 0.5.
         */
        private data class Operand(val value: BigDecimal, val isPercent: Boolean)

        fun parseExpression(): BigDecimal {
            var left = parseTerm().value
            while (true) {
                val c = peek() ?: return left
                when (c) {
                    '+' -> {
                        pos++
                        val r = parseTerm()
                        left = left.add(percentOf(left, r))
                    }
                    '-' -> {
                        pos++
                        val r = parseTerm()
                        left = left.subtract(percentOf(left, r))
                    }
                    else -> return left
                }
            }
        }

        private fun percentOf(base: BigDecimal, operand: Operand): BigDecimal =
            if (operand.isPercent) base.multiply(operand.value) else operand.value

        private fun parseTerm(): Operand {
            var left = parseUnary()
            val percentResult = left.isPercent
            left = Operand(left.value, false)
            while (true) {
                // end of expression: hand back the flag so "200+10%" can read as percent-OF
                val c = peek() ?: return Operand(left.value, percentResult)
                when (c) {
                    '*', 'x', 'X' -> { pos++; left = Operand(left.value.multiply(parseUnary().value), false) }
                    '/' -> {
                        pos++
                        val at = pos
                        val right = parseUnary().value
                        if (right.compareTo(BigDecimal.ZERO) == 0) {
                            sawDivideByZero = true
                            if (divideByZeroAt < 0) divideByZeroAt = at
                            left = Operand(BigDecimal.ZERO, false)
                        } else {
                            left = Operand(left.value.divide(right, MathContext.DECIMAL128), false)
                        }
                    }
                    else -> return Operand(left.value, percentResult)
                }
            }
        }

        private fun parseUnary(): Operand {
            val c = peek() ?: throw TrailingOperator(pos)
            return when (c) {
                '-' -> { pos++; Operand(parseUnary().value.negate(), false) }
                '+' -> { pos++; parseUnary() }
                else -> parsePostfix()
            }
        }

        /** A primary number or parenthesized group, optionally followed by a "%" postfix. */
        private fun parsePostfix(): Operand {
            var v = Operand(parsePrimary(), false)
            while (true) {
                val c = peek() ?: return v
                if (c == '%') {
                    pos++
                    v = Operand(v.value.divide(BigDecimal.valueOf(100), MathContext.DECIMAL128), true)
                    continue
                }
                return v
            }
        }

        private fun parsePrimary(): BigDecimal {
            val c = peek() ?: throw TrailingOperator(pos)
            if (c == '(') {
                val open = pos
                pos++
                openGroups++
                val inner = parseExpression()
                val close = peek()
                if (close != ')') {
                    balanced = false
                    if (balancedAt < 0) balancedAt = open
                    throw Unbalanced(open)
                }
                pos++
                openGroups--
                return inner
            }
            if (c == ')') throw Malformed(pos)
            if (!c.isDigit() && c != '.') throw Malformed(pos)
            return parseNumber()
        }

        private fun parseNumber(): BigDecimal {
            val start = pos
            val sb = StringBuilder()
            var dotSeen = false
            while (pos < src.length) {
                val ch = src[pos]
                when {
                    ch.isDigit() -> { sb.append(ch); pos++ }
                    ch == '.' -> {
                        if (dotSeen) throw Malformed(pos)
                        dotSeen = true; sb.append(ch); pos++
                    }
                    ch == ',' -> {
                        // A comma here is a thousands separator typed by an Arabic keyboard
                        // ("١٢،٥٠٠٫٥٠"): drop it as long as digits continue on both sides.
                        if (!dotSeen && pos + 1 < src.length && src[pos + 1].isDigit() && sb.isNotEmpty()) {
                            pos++
                        } else throw Malformed(pos)
                    }
                    else -> break
                }
            }
            if (sb.isEmpty() || sb.toString() == ".") throw Malformed(start)
            return sb.toString().toBigDecimal()
        }
    }
}

/**
 * Quick Entry (M21) meets the calculator (M29): «صرفت (50+30) خضروات» must become 80 EGP.
 *
 * This helper finds the span of the text that is a well-formed arithmetic expression containing at
 * least one operator, evaluates it, and returns the remaining text so the parser can still read the
 * category and the note. It only ever accepts an expression that fully evaluates, so ordinary words
 * with digits ("شقة 3 غرف") are never mangled.
 */
object InlineExpression {

    data class Found(
        val amountMinor: Long,
        val expression: String,
        /** the input with the expression removed, whitespace collapsed */
        val rest: String
    )

    private val operatorChars = setOf('+', '-', '*', '/', '%', '×', '÷', '−', '٫')

    fun extract(text: String, scale: Int = 2): Found? {
        val normalized = ExpressionEvaluator.normalize(text)
        // candidate spans: any run of digits/operators/spaces/parentheses that contains an operator
        var best: Found? = null
        var i = 0
        while (i < normalized.length) {
            if (!isExprChar(normalized[i])) { i++; continue }
            var j = i
            while (j < normalized.length && isExprChar(normalized[j])) j++
            val span = normalized.substring(i, j).trim()
            if (span.any { it in operatorChars } && span.contains(Regex("""\d"""))) {
                // trim leading/trailing operators that belong to the surrounding sentence
                val cleaned = span.trim('+', '*', '/', '%', '×', '÷', '-', '−', ' ')
                if (cleaned.isNotEmpty() && cleaned.any { it in operatorChars }) {
                    val outcome = ExpressionEvaluator.evaluate(cleaned)
                    if (outcome is ExpressionEvaluator.Outcome.Ok) {
                        val rest = (text.substring(0, i) + " " + text.substring(j))
                            .replace(Regex("""\s+"""), " ").trim()
                        val found = Found(outcome.result.minorUnits(scale), cleaned, rest)
                        if (best == null || cleaned.length > best.expression.length) best = found
                    }
                }
            }
            i = j
        }
        return best
    }

    private fun isExprChar(c: Char): Boolean =
        c.isDigit() || c in operatorChars || c == '(' || c == ')' || c == '.' || c == ',' || c == ' ' ||
            c in '\u0660'..'\u0669'
}

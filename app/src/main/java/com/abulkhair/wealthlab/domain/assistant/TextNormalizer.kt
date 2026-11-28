package com.abulkhair.wealthlab.domain.assistant

import com.abulkhair.wealthlab.core.money.ArabicNumerals

/**
 * Arabic + English text normalisation for the keyword parser.
 * Handles tashkeel, tatweel, alef/ya/ta-marbuta variants and Eastern digits so «صرفت ٥٠ جنيه خضروات»
 * and "spent 50 EGP vegetables" both normalise to the same tokens.
 */
object TextNormalizer {

    private val tashkeel = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")

    fun normalize(input: String): String {
        var s = ArabicNumerals.toWestern(input).lowercase()
        s = tashkeel.replace(s, "")
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        s = s.replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
        s = s.replace("\u200f", "").replace("\u200e", "")
        s = s.replace(Regex("[\\u060C\\u061B]"), " ")
        s = s.replace(Regex("[^\\p{L}\\p{N}\\.\\-\\s]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    fun tokens(input: String): List<String> = normalize(input).split(' ').filter { it.isNotBlank() }

    fun isArabic(input: String): Boolean = input.any { it in '\u0600'..'\u06FF' }

    /** Arabic definite article / conjunction prefixes that must not block a keyword match. */
    private val prefixes = listOf("وال", "بال", "كال", "فال", "لل", "ال", "و", "ل", "ب", "ك", "ف")

    private fun stripPrefix(word: String): String {
        for (p in prefixes) {
            if (word.length - p.length >= 3 && word.startsWith(p)) return word.substring(p.length)
        }
        return word
    }

    /**
     * True when [token] appears in [text] as a whole word (or is a prefix of a word ≥ 4 chars).
     * Arabic prefixes (ال، لل، بال، و) are ignored so «للاكل» matches «اكل» and «الخضروات» matches «خضروات».
     */
    fun containsWord(text: String, token: String): Boolean {
        if (token.isBlank()) return false
        val t = normalize(token)
        if (t.isBlank()) return false
        val n = normalize(text)
        if (n.contains(" $t ") || n.startsWith("$t ") || n.endsWith(" $t") || n == t) return true
        return n.split(' ').any { w ->
            val bare = stripPrefix(w)
            w == t || bare == t || (t.length >= 4 && (w.startsWith(t) || bare.startsWith(t)))
        }
    }

    fun containsAny(text: String, tokens: List<String>): Boolean = tokens.any { containsWord(text, it) }

    /** Finds the first number in a sentence, tolerating "١٢٥٠.٥" and "1,250". */
    fun firstNumber(text: String): Double? {
        val m = Regex("\\d[\\d,]*(\\.\\d+)?").find(ArabicNumerals.toWestern(text)) ?: return null
        return m.value.replace(",", "").toDoubleOrNull()
    }

    fun allNumbers(text: String): List<Double> =
        Regex("\\d[\\d,]*(\\.\\d+)?").findAll(ArabicNumerals.toWestern(text)).mapNotNull { it.value.replace(",", "").toDoubleOrNull() }.toList()

    /** Removes the amount and currency words so the remaining text can match categories. */
    fun stripNumbers(text: String): String =
        ArabicNumerals.toWestern(text).replace(Regex("\\d[\\d,]*(\\.\\d+)?"), " ").replace(Regex("\\s+"), " ").trim()
}

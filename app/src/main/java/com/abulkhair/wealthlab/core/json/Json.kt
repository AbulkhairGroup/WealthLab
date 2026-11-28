package com.abulkhair.wealthlab.core.json

/**
 * A tiny, dependency-free JSON reader/writer.
 *
 * Why hand-written: the backup envelope, recurring-rule templates and saved filters need exact,
 * auditable, versioned JSON, and a 200-line implementation is easier for a beginner to trust than a
 * reflection-based serializer. Numbers are handled as `Long`/`Double`/`BigDecimal`-free text so a
 * 64-bit id or a money amount can never lose precision through a Double.
 */
sealed class Json {
    data class Obj(val fields: Map<String, Json>) : Json()
    data class Arr(val items: List<Json>) : Json()
    data class Str(val value: String) : Json()
    data class Num(val raw: String) : Json()
    data class Bool(val value: Boolean) : Json()
    object Null : Json()

    /** Typed accessors keep call sites readable. */
    operator fun get(key: String): Json? = (this as? Obj)?.fields?.get(key)
    fun str(key: String, default: String = ""): String = ((this[key] as? Str)?.value) ?: default
    fun strOrNull(key: String): String? = (this[key] as? Str)?.value
    fun long(key: String, default: Long = 0L): Long = (this[key] as? Num)?.raw?.toLongOrNull() ?: default
    fun longOrNull(key: String): Long? = (this[key] as? Num)?.raw?.toLongOrNull()
    fun int(key: String, default: Int = 0): Int = long(key, default.toLong()).toInt()
    fun bool(key: String, default: Boolean = false): Boolean = (this[key] as? Bool)?.value ?: default
    fun arr(key: String): List<Json> = (this[key] as? Arr)?.items ?: emptyList()
    fun obj(key: String): Json? = this[key] as? Obj

    fun toJsonString(): String = buildString { Json.write(this, this@Json) }
    override fun toString(): String = toJsonString()

    companion object {
        fun obj(vararg pairs: Pair<String, Json?>): Json = Obj(linkedMapOf<String, Json>().apply {
            pairs.forEach { (k, v) -> if (v != null) put(k, v) }
        })
        fun objOf(map: Map<String, Json?>): Json = Obj(linkedMapOf<String, Json>().apply {
            map.forEach { (k, v) -> if (v != null) put(k, v) }
        })
        fun arr(items: List<Json>): Json = Arr(items)
        fun str(v: String): Json = Str(v)
        fun num(v: Long): Json = Num(v.toString())
        fun num(v: Int): Json = Num(v.toString())
        fun num(raw: String): Json = Num(raw)
        fun bool(v: Boolean): Json = Bool(v)
        fun nullableStr(v: String?): Json? = v?.let { Str(it) }
        fun nullableLong(v: Long?): Json? = v?.let { Num(it.toString()) }

        fun parse(text: String): Json? = try { Parser(text).parseValue().also { } } catch (e: Exception) { null }

        internal fun write(sb: StringBuilder, v: Json) {
            when (v) {
                is Obj -> {
                    sb.append('{')
                    var first = true
                    v.fields.forEach { (k, value) ->
                        if (!first) sb.append(',')
                        first = false
                        writeString(sb, k); sb.append(':'); write(sb, value)
                    }
                    sb.append('}')
                }
                is Arr -> {
                    sb.append('[')
                    v.items.forEachIndexed { i, item -> if (i > 0) sb.append(','); write(sb, item) }
                    sb.append(']')
                }
                is Str -> writeString(sb, v.value)
                is Num -> sb.append(v.raw)
                is Bool -> sb.append(if (v.value) "true" else "false")
                Null -> sb.append("null")
            }
        }

        private fun writeString(sb: StringBuilder, s: String) {
            sb.append('"')
            for (c in s) {
                when (c) {
                    '"' -> sb.append("\\\"")
                    '\\' -> sb.append("\\\\")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    '\b' -> sb.append("\\b")
                    '\u000C' -> sb.append("\\f")
                    else -> if (c < ' ') sb.append("\\u").append(c.code.toString(16).padStart(4, '0')) else sb.append(c)
                }
            }
            sb.append('"')
        }
    }

    private class Parser(private val s: String) {
        private var i = 0

        fun parseValue(): Json {
            skipWs()
            if (i >= s.length) throw IllegalArgumentException("unexpected end of json")
            return when (val c = s[i]) {
                '{' -> parseObj()
                '[' -> parseArr()
                '"' -> Str(parseString())
                't' -> { expect("true"); Bool(true) }
                'f' -> { expect("false"); Bool(false) }
                'n' -> { expect("null"); Null }
                else -> if (c == '-' || c.isDigit()) parseNumber() else throw IllegalArgumentException("unexpected '$c' at $i")
            }
        }

        private fun parseObj(): Json {
            i++ // {
            val map = linkedMapOf<String, Json>()
            skipWs()
            if (peek() == '}') { i++; return Obj(map) }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                if (peek() != ':') throw IllegalArgumentException("expected ':' at $i")
                i++
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> { i++ }
                    '}' -> { i++; return Obj(map) }
                    else -> throw IllegalArgumentException("expected ',' or '}' at $i")
                }
            }
        }

        private fun parseArr(): Json {
            i++ // [
            val items = mutableListOf<Json>()
            skipWs()
            if (peek() == ']') { i++; return Arr(items) }
            while (true) {
                items += parseValue()
                skipWs()
                when (peek()) {
                    ',' -> { i++ }
                    ']' -> { i++; return Arr(items) }
                    else -> throw IllegalArgumentException("expected ',' or ']' at $i")
                }
            }
        }

        private fun parseString(): String {
            if (peek() != '"') throw IllegalArgumentException("expected string at $i")
            i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s[i++]
                        when (e) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> throw IllegalArgumentException("bad escape \\$e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }

        private fun parseNumber(): Json {
            val start = i
            if (peek() == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            return Num(s.substring(start, i))
        }

        private fun peek(): Char = if (i < s.length) s[i] else '\u0000'
        private fun skipWs() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun expect(word: String) { if (!s.startsWith(word, i)) throw IllegalArgumentException("expected $word at $i"); i += word.length }
    }
}

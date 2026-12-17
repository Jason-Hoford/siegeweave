package io.github.hoford.siegeweave.content

import java.math.BigDecimal

/** A parsed JSON value. Objects keep their keys in file order. */
sealed interface JsonValue

data class JsonObject(
    val fields: Map<String, JsonValue>,
) : JsonValue

data class JsonArray(
    val items: List<JsonValue>,
) : JsonValue

data class JsonString(
    val value: String,
) : JsonValue

/** Numbers stay exact decimals; the simulation never sees a float. */
data class JsonNumber(
    val value: BigDecimal,
) : JsonValue

data class JsonBool(
    val value: Boolean,
) : JsonValue

data object JsonNull : JsonValue

class JsonParseException(
    message: String,
) : Exception(message)

/** A small strict JSON parser with line and column in its errors. No dependencies, same result on every platform. */
object Json {
    private val NUMBER = Regex("""-?(0|[1-9][0-9]*)(\.[0-9]+)?([eE][+-]?[0-9]+)?""")

    fun parse(text: String): JsonValue {
        val p = Parser(text)
        p.skipSpace()
        val v = p.value()
        p.skipSpace()
        if (p.pos < text.length) p.fail("unexpected text after the JSON value")
        return v
    }

    /** Canonical text: keys sorted, no spaces, numbers without trailing zeros. Equal data gives equal text. */
    fun canonical(v: JsonValue): String = StringBuilder().also { write(v, it) }.toString()

    private fun write(
        v: JsonValue,
        out: StringBuilder,
    ) {
        when (v) {
            is JsonObject -> {
                out.append('{')
                v.fields.keys.sorted().forEachIndexed { i, k ->
                    if (i > 0) out.append(',')
                    writeString(k, out)
                    out.append(':')
                    write(v.fields.getValue(k), out)
                }
                out.append('}')
            }

            is JsonArray -> {
                out.append('[')
                v.items.forEachIndexed { i, item ->
                    if (i > 0) out.append(',')
                    write(item, out)
                }
                out.append(']')
            }

            is JsonString -> {
                writeString(v.value, out)
            }

            is JsonNumber -> {
                out.append(if (v.value.signum() == 0) "0" else v.value.stripTrailingZeros().toPlainString())
            }

            is JsonBool -> {
                out.append(v.value)
            }

            JsonNull -> {
                out.append("null")
            }
        }
    }

    private fun writeString(
        s: String,
        out: StringBuilder,
    ) {
        out.append('"')
        for (c in s) {
            when {
                c == '"' -> out.append("\\\"")
                c == '\\' -> out.append("\\\\")
                c < ' ' -> out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> out.append(c)
            }
        }
        out.append('"')
    }

    private class Parser(
        val text: String,
    ) {
        var pos = 0

        fun fail(message: String): Nothing {
            var line = 1
            var col = 1
            for (i in 0 until minOf(pos, text.length)) {
                if (text[i] == '\n') {
                    line++
                    col = 1
                } else {
                    col++
                }
            }
            throw JsonParseException("line $line, column $col: $message")
        }

        fun skipSpace() {
            while (pos < text.length && text[pos] in " \n\r\t") pos++
        }

        fun value(): JsonValue {
            if (pos >= text.length) fail("unexpected end of file")
            return when (val c = text[pos]) {
                '{' -> obj()
                '[' -> array()
                '"' -> JsonString(string())
                't' -> word("true", JsonBool(true))
                'f' -> word("false", JsonBool(false))
                'n' -> word("null", JsonNull)
                else -> if (c == '-' || c in '0'..'9') number() else fail("unexpected character '$c'")
            }
        }

        private fun word(
            w: String,
            v: JsonValue,
        ): JsonValue {
            if (!text.startsWith(w, pos)) fail("expected $w")
            pos += w.length
            return v
        }

        private fun number(): JsonValue {
            val start = pos
            if (text[pos] == '-') pos++
            while (pos < text.length && (text[pos] in '0'..'9' || text[pos] in ".eE+-")) pos++
            val raw = text.substring(start, pos)
            if (!NUMBER.matches(raw)) {
                pos = start
                fail("bad number '$raw'")
            }
            return JsonNumber(BigDecimal(raw))
        }

        private fun string(): String {
            pos++
            val out = StringBuilder()
            while (true) {
                if (pos >= text.length) fail("unterminated string")
                val c = text[pos++]
                when {
                    c == '"' -> {
                        return out.toString()
                    }

                    c == '\\' -> {
                        if (pos >= text.length) fail("unterminated string")
                        when (val e = text[pos++]) {
                            '"', '\\', '/' -> {
                                out.append(e)
                            }

                            'n' -> {
                                out.append('\n')
                            }

                            't' -> {
                                out.append('\t')
                            }

                            'r' -> {
                                out.append('\r')
                            }

                            'b' -> {
                                out.append('\b')
                            }

                            'f' -> {
                                out.append('\u000C')
                            }

                            'u' -> {
                                val hex = text.substring(pos, minOf(pos + 4, text.length))
                                val code = if (hex.length == 4) hex.toIntOrNull(16) else null
                                out.append((code ?: fail("bad \\u escape")).toChar())
                                pos += 4
                            }

                            else -> {
                                fail("bad escape '\\$e'")
                            }
                        }
                    }

                    c < ' ' -> {
                        fail("control character in string")
                    }

                    else -> {
                        out.append(c)
                    }
                }
            }
        }

        private fun array(): JsonValue {
            pos++
            val items = ArrayList<JsonValue>()
            skipSpace()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return JsonArray(items)
            }
            while (true) {
                skipSpace()
                items += value()
                skipSpace()
                if (pos >= text.length) fail("unterminated array")
                when (text[pos++]) {
                    ',' -> {}

                    ']' -> {
                        return JsonArray(items)
                    }

                    else -> {
                        pos--
                        fail("expected ',' or ']'")
                    }
                }
            }
        }

        private fun obj(): JsonValue {
            pos++
            val fields = LinkedHashMap<String, JsonValue>()
            skipSpace()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return JsonObject(fields)
            }
            while (true) {
                skipSpace()
                if (pos >= text.length || text[pos] != '"') fail("expected a key in quotes")
                val key = string()
                if (key in fields) fail("duplicate key \"$key\"")
                skipSpace()
                if (pos >= text.length || text[pos] != ':') fail("expected ':'")
                pos++
                skipSpace()
                fields[key] = value()
                skipSpace()
                if (pos >= text.length) fail("unterminated object")
                when (text[pos++]) {
                    ',' -> {}

                    '}' -> {
                        return JsonObject(fields)
                    }

                    else -> {
                        pos--
                        fail("expected ',' or '}'")
                    }
                }
            }
        }
    }
}

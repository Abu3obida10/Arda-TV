package com.uobidah.madridtv.datafeed

/** Minimal strict JSON reader. No dependencies, so the module needs nothing outside core and design-kit. */
sealed class JsonValue
object JsonNull : JsonValue()
data class JsonBool(val value: Boolean) : JsonValue()
data class JsonStr(val value: String) : JsonValue()
data class JsonNum(val raw: String) : JsonValue() {
    val isInteger: Boolean get() = INT.matches(raw)
    fun toIntOrNull(): Int? = if (isInteger) raw.toLongOrNull()?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt() else null
    fun toDoubleOrNull(): Double? = raw.toDoubleOrNull()
    private companion object { val INT = Regex("-?\\d+") }
}
data class JsonArr(val items: List<JsonValue>) : JsonValue()
data class JsonObj(val fields: Map<String, JsonValue>) : JsonValue() {
    operator fun get(key: String): JsonValue? = fields[key]
}

class JsonException(message: String) : Exception(message)

object Json {
    fun parse(text: String): JsonValue {
        val p = Reader(text)
        p.ws()
        val v = p.value()
        p.ws()
        if (p.i != text.length) throw JsonException("trailing data at ${p.i}")
        return v
    }

    private class Reader(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++ }
        fun fail(m: String): Nothing = throw JsonException("$m at $i")
        fun value(): JsonValue {
            if (i >= s.length) fail("unexpected end")
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> JsonStr(str())
                't' -> lit("true", JsonBool(true))
                'f' -> lit("false", JsonBool(false))
                'n' -> lit("null", JsonNull)
                else -> if (c == '-' || c in '0'..'9') num() else fail("unexpected '$c'")
            }
        }
        fun lit(w: String, v: JsonValue): JsonValue {
            if (!s.startsWith(w, i)) fail("bad literal")
            i += w.length; return v
        }
        fun num(): JsonValue {
            val st = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i] in '0'..'9' || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
            val raw = s.substring(st, i)
            if (raw.toDoubleOrNull() == null) fail("bad number")
            return JsonNum(raw)
        }
        fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) fail("unterminated string")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) fail("bad escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000c'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("bad unicode escape")
                                val code = s.substring(i, i + 4).toIntOrNull(16) ?: fail("bad unicode escape")
                                sb.append(code.toChar()); i += 4
                            }
                            else -> fail("bad escape '$e'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(): JsonValue {
            i++; ws()
            val out = ArrayList<JsonValue>()
            if (i < s.length && s[i] == ']') { i++; return JsonArr(out) }
            while (true) {
                ws(); out.add(value()); ws()
                if (i >= s.length) fail("unterminated array")
                if (s[i] == ',') { i++; continue }
                if (s[i] == ']') { i++; return JsonArr(out) }
                fail("expected , or ]")
            }
        }
        fun obj(): JsonValue {
            i++; ws()
            val out = LinkedHashMap<String, JsonValue>()
            if (i < s.length && s[i] == '}') { i++; return JsonObj(out) }
            while (true) {
                ws()
                if (i >= s.length || s[i] != '"') fail("expected key")
                val k = str(); ws()
                if (i >= s.length || s[i] != ':') fail("expected :")
                i++; ws()
                out[k] = value(); ws()
                if (i >= s.length) fail("unterminated object")
                if (s[i] == ',') { i++; continue }
                if (s[i] == '}') { i++; return JsonObj(out) }
                fail("expected , or }")
            }
        }
    }
}

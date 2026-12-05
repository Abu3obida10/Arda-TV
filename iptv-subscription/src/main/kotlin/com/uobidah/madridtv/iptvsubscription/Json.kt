package com.uobidah.madridtv.iptvsubscription

/**
 * A small JSON reader, because the panels this module talks to answer with JSON and the module must stay testable on
 * a plain JVM: android.util.JsonReader is a stub off-device, and a stub cannot be trusted to test a parser against.
 *
 * It is deliberately forgiving where panels are: a value may be a number or a string ("exp_date" arrives both ways),
 * and an object may arrive where a list was expected. It never throws: [parse] returns null on anything it cannot
 * read, and the caller turns that into a parse failure it can show.
 */
sealed interface JsonValue {
    data class Obj(val fields: Map<String, JsonValue>) : JsonValue
    data class Arr(val items: List<JsonValue>) : JsonValue
    data class Str(val value: String) : JsonValue
    data class Num(val value: Double, val raw: String) : JsonValue
    data class Bool(val value: Boolean) : JsonValue
    data object Null : JsonValue
}

/** Field access with the panel's own looseness: a number read as text, a missing field as null. */
fun JsonValue?.obj(): JsonValue.Obj? = this as? JsonValue.Obj
fun JsonValue?.arr(): List<JsonValue> = (this as? JsonValue.Arr)?.items ?: emptyList()

/** The field as text, or null when it is absent, JSON null, or the literal string "null". */
fun JsonValue?.text(name: String): String? {
    val v = obj()?.fields?.get(name) ?: return null
    val s = when (v) {
        is JsonValue.Str -> v.value
        is JsonValue.Num -> v.raw
        is JsonValue.Bool -> v.value.toString()
        else -> null
    }
    return s?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", true) }
}

fun JsonValue?.long(name: String): Long? = text(name)?.let { it.toLongOrNull() ?: it.toDoubleOrNull()?.toLong() }
fun JsonValue?.int(name: String): Int? = long(name)?.let { if (it > Int.MAX_VALUE || it < Int.MIN_VALUE) null else it.toInt() }
fun JsonValue?.bool(name: String): Boolean? = text(name)?.let { it == "1" || it.equals("true", true) }

object Json {

    /** The parsed document, or null when the text is not JSON at all. */
    fun parse(text: String): JsonValue? = runCatching { Reader(text).document() }.getOrNull()

    private class Reader(private val s: String) {
        private var i = 0

        fun document(): JsonValue {
            ws()
            val v = value()
            ws()
            if (i < s.length) throw IllegalStateException("trailing text at $i")
            return v
        }

        private fun ws() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t' || s[i] == '\uFEFF')) i++
        }

        private fun value(): JsonValue {
            if (i >= s.length) throw IllegalStateException("unexpected end")
            return when (s[i]) {
                '{' -> objectValue()
                '[' -> arrayValue()
                '"' -> JsonValue.Str(string())
                't' -> literal("true", JsonValue.Bool(true))
                'f' -> literal("false", JsonValue.Bool(false))
                'n' -> literal("null", JsonValue.Null)
                else -> number()
            }
        }

        private fun literal(word: String, v: JsonValue): JsonValue {
            if (!s.startsWith(word, i)) throw IllegalStateException("not $word at $i")
            i += word.length
            return v
        }

        private fun objectValue(): JsonValue.Obj {
            i++ // {
            ws()
            val fields = LinkedHashMap<String, JsonValue>()
            if (i < s.length && s[i] == '}') { i++; return JsonValue.Obj(fields) }
            while (true) {
                ws()
                if (i >= s.length || s[i] != '"') throw IllegalStateException("expected a name at $i")
                val name = string()
                ws()
                if (i >= s.length || s[i] != ':') throw IllegalStateException("expected : at $i")
                i++
                ws()
                fields[name] = value()
                ws()
                if (i >= s.length) throw IllegalStateException("unterminated object")
                when (s[i]) {
                    ',' -> { i++; ws() }
                    '}' -> { i++; return JsonValue.Obj(fields) }
                    else -> throw IllegalStateException("expected , or } at $i")
                }
            }
        }

        private fun arrayValue(): JsonValue.Arr {
            i++ // [
            ws()
            val items = ArrayList<JsonValue>()
            if (i < s.length && s[i] == ']') { i++; return JsonValue.Arr(items) }
            while (true) {
                ws()
                items += value()
                ws()
                if (i >= s.length) throw IllegalStateException("unterminated array")
                when (s[i]) {
                    ',' -> { i++; ws() }
                    ']' -> { i++; return JsonValue.Arr(items) }
                    else -> throw IllegalStateException("expected , or ] at $i")
                }
            }
        }

        private fun string(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) throw IllegalStateException("unterminated string")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) throw IllegalStateException("unterminated escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) throw IllegalStateException("short unicode escape")
                                sb.append(s.substring(i, i + 4).toInt(16).toChar())
                                i += 4
                            }
                            else -> throw IllegalStateException("bad escape $e")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun number(): JsonValue.Num {
            val start = i
            if (i < s.length && (s[i] == '-' || s[i] == '+')) i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '-' || s[i] == '+')) i++
            val raw = s.substring(start, i)
            val d = raw.toDoubleOrNull() ?: throw IllegalStateException("not a number at $start")
            return JsonValue.Num(d, raw)
        }
    }
}

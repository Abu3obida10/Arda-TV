package com.uobidah.madridlauncher.iptv

/**
 * A small JSON reader, just enough for a provider's channel list.
 *
 * It exists instead of org.json so the parser stays plain Kotlin and can be run
 * and tested on a JVM without Android. Values come back as Map/List/String/
 * Double/Boolean/null.
 */
internal object MiniJson {

    class Malformed(message: String) : Exception(message)

    fun parse(text: String): Any? {
        val p = Parser(text)
        p.skipWhitespace()
        val value = p.readValue(0)
        p.skipWhitespace()
        if (!p.atEnd()) throw Malformed("unexpected trailing content at ${p.pos}")
        return value
    }

    private class Parser(private val s: String) {
        var pos = 0
        fun atEnd() = pos >= s.length
        fun skipWhitespace() {
            while (pos < s.length && s[pos].let { it == ' ' || it == '\n' || it == '\r' || it == '\t' }) pos++
        }

        fun readValue(depth: Int): Any? {
            if (depth > 64) throw Malformed("nesting too deep")
            skipWhitespace()
            if (atEnd()) throw Malformed("unexpected end")
            return when (s[pos]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> readNumber()
            }
        }

        private fun literal(word: String, value: Any?): Any? {
            if (!s.startsWith(word, pos)) throw Malformed("bad literal at $pos")
            pos += word.length
            return value
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            pos++ // {
            val out = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (!atEnd() && s[pos] == '}') { pos++; return out }
            while (true) {
                skipWhitespace()
                if (atEnd() || s[pos] != '"') throw Malformed("expected key at $pos")
                val key = readString()
                skipWhitespace()
                if (atEnd() || s[pos] != ':') throw Malformed("expected ':' at $pos")
                pos++
                out[key] = readValue(depth + 1)
                skipWhitespace()
                if (atEnd()) throw Malformed("unterminated object")
                when (s[pos]) {
                    ',' -> { pos++; continue }
                    '}' -> { pos++; return out }
                    else -> throw Malformed("expected ',' or '}' at $pos")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            pos++ // [
            val out = ArrayList<Any?>()
            skipWhitespace()
            if (!atEnd() && s[pos] == ']') { pos++; return out }
            while (true) {
                out.add(readValue(depth + 1))
                skipWhitespace()
                if (atEnd()) throw Malformed("unterminated array")
                when (s[pos]) {
                    ',' -> { pos++; continue }
                    ']' -> { pos++; return out }
                    else -> throw Malformed("expected ',' or ']' at $pos")
                }
            }
        }

        private fun readString(): String {
            pos++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd()) throw Malformed("unterminated string")
                when (val c = s[pos]) {
                    '"' -> { pos++; return sb.toString() }
                    '\\' -> {
                        pos++
                        if (atEnd()) throw Malformed("unterminated escape")
                        when (val e = s[pos]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 >= s.length) throw Malformed("bad \\u escape")
                                val hex = s.substring(pos + 1, pos + 5)
                                sb.append(hex.toIntOrNull(16)?.toChar() ?: throw Malformed("bad \\u escape"))
                                pos += 4
                            }
                            else -> throw Malformed("bad escape \\$e")
                        }
                        pos++
                    }
                    else -> { sb.append(c); pos++ }
                }
            }
        }

        private fun readNumber(): Double {
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '-' || s[pos] == '+' ||
                    s[pos] == '.' || s[pos] == 'e' || s[pos] == 'E')) pos++
            if (start == pos) throw Malformed("unexpected character at $pos")
            return s.substring(start, pos).toDoubleOrNull() ?: throw Malformed("bad number at $start")
        }
    }
}

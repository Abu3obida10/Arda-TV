package com.uobidah.madridlauncher.feature.deen.data

/**
 * Reads a large JSON document without building a tree for all of it.
 *
 * The Quran asset is 1.38 MB and holds 6236 ayah strings. Parsing it into JSONObject/JSONArray
 * would allocate an object per ayah and keep it alive for as long as the reader is open, which is
 * the wrong trade on a 1 GB TV. Instead this scans the document once and records where each value
 * lives, then [JsonScan.unescape] slices one ayah at a time. The small sections (suras, pages,
 * juz, meta) are cut out as substrings and handed to org.json, which is well tested.
 */
internal object JsonScan {

    /** Top-level key to the character span of its value, both ends inclusive. */
    fun topLevelValues(json: String): Map<String, IntRange> {
        val out = LinkedHashMap<String, IntRange>()
        var i = skipWhitespace(json, 0)
        if (i >= json.length || json[i] != '{') throw DeenDataException("document is not a JSON object")
        i += 1
        while (i < json.length) {
            i = skipWhitespace(json, i)
            if (i >= json.length) break
            val c = json[i]
            if (c == '}') break
            if (c == ',') {
                i += 1
                continue
            }
            if (c != '"') throw DeenDataException("expected a key at $i")
            val keyEnd = skipString(json, i)
            val key = unescape(json, i + 1, keyEnd - 1)
            i = skipWhitespace(json, keyEnd)
            if (i >= json.length || json[i] != ':') throw DeenDataException("expected ':' after key $key")
            i = skipWhitespace(json, i + 1)
            val valueEnd = skipValue(json, i)
            if (valueEnd <= i) throw DeenDataException("empty value for key $key")
            out[key] = i..(valueEnd - 1)
            i = valueEnd
        }
        return out
    }

    /** The exact text of a value span, quotes included. */
    fun valueText(json: String, span: IntRange): String = json.substring(span.first, span.last + 1)

    /**
     * Walks the `text` array and records, for every sura, where its first ayah is, and for every
     * ayah the span of its string contents (escapes still intact).
     */
    fun ayahSpans(json: String, span: IntRange): AyahSpans {
        val suraFirst = IntArray(115) { -1 }
        val starts = ArrayList<Int>(6300)
        val ends = ArrayList<Int>(6300)
        var i = skipWhitespace(json, span.first)
        if (i >= json.length || json[i] != '[') throw DeenDataException("text is not an array")
        i += 1
        var suraOrdinal = 0
        while (i < json.length) {
            i = skipWhitespace(json, i)
            val c = json[i]
            if (c == ']') break
            if (c == ',') {
                i += 1
                continue
            }
            if (c != '{') throw DeenDataException("expected a sura object at $i")
            i += 1
            suraOrdinal += 1
            val firstAyahHere = starts.size
            var declaredNumber = 0
            while (i < json.length) {
                i = skipWhitespace(json, i)
                val d = json[i]
                if (d == '}') {
                    i += 1
                    break
                }
                if (d == ',') {
                    i += 1
                    continue
                }
                if (d != '"') throw DeenDataException("expected a sura key at $i")
                val keyEnd = skipString(json, i)
                val key = unescape(json, i + 1, keyEnd - 1)
                i = skipWhitespace(json, keyEnd)
                if (i >= json.length || json[i] != ':') throw DeenDataException("expected ':' in a sura object")
                i = skipWhitespace(json, i + 1)
                if (key == "ayahs") {
                    if (json[i] != '[') throw DeenDataException("ayahs is not an array")
                    i += 1
                    while (i < json.length) {
                        i = skipWhitespace(json, i)
                        val e = json[i]
                        if (e == ']') {
                            i += 1
                            break
                        }
                        if (e == ',') {
                            i += 1
                            continue
                        }
                        if (e != '"') throw DeenDataException("expected an ayah string at $i")
                        val end = skipString(json, i)
                        starts.add(i + 1)
                        ends.add(end - 1)
                        i = end
                    }
                } else if (key == "n") {
                    val valueEnd = skipValue(json, i)
                    declaredNumber = json.substring(i, valueEnd).trim().toIntOrNull() ?: 0
                    i = valueEnd
                } else {
                    i = skipValue(json, i)
                }
            }
            val number = if (declaredNumber in 1..114) declaredNumber else suraOrdinal
            suraFirst[number] = firstAyahHere
        }
        return AyahSpans(suraFirst, starts.toIntArray(), ends.toIntArray())
    }

    /** Decodes the escapes of one JSON string body without copying when there are none. */
    fun unescape(json: String, start: Int, endExclusive: Int): String {
        var i = start
        var hasEscape = false
        while (i < endExclusive) {
            if (json[i] == '\\') {
                hasEscape = true
                break
            }
            i += 1
        }
        if (!hasEscape) return json.substring(start, endExclusive)
        val out = StringBuilder(endExclusive - start)
        i = start
        while (i < endExclusive) {
            val c = json[i]
            if (c != '\\' || i + 1 >= endExclusive) {
                out.append(c)
                i += 1
                continue
            }
            i += 1
            val e = json[i]
            if (e == 'u') {
                if (i + 4 >= endExclusive) throw DeenDataException("truncated \\u escape")
                val code = json.substring(i + 1, i + 5).toIntOrNull(16)
                    ?: throw DeenDataException("bad \\u escape")
                out.append(code.toChar())
                i += 5
            } else {
                when (e) {
                    '"' -> out.append('"')
                    '\\' -> out.append('\\')
                    '/' -> out.append('/')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    else -> out.append(e)
                }
                i += 1
            }
        }
        return out.toString()
    }

    private fun skipWhitespace(json: String, from: Int): Int {
        var i = from
        while (i < json.length) {
            val c = json[i]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i += 1 else break
        }
        return i
    }

    /** Returns the index just past the closing quote of the string that starts at [start]. */
    private fun skipString(json: String, start: Int): Int {
        if (json[start] != '"') throw DeenDataException("expected a string at $start")
        var i = start + 1
        while (i < json.length) {
            val c = json[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == '"') return i + 1
            i += 1
        }
        throw DeenDataException("unterminated string at $start")
    }

    /** Returns the index just past the value that starts at [start]. */
    private fun skipValue(json: String, start: Int): Int {
        val i = skipWhitespace(json, start)
        if (i >= json.length) throw DeenDataException("document ended where a value was expected")
        val c = json[i]
        if (c == '"') return skipString(json, i)
        if (c == '{' || c == '[') {
            var depth = 0
            var j = i
            while (j < json.length) {
                val d = json[j]
                if (d == '"') {
                    j = skipString(json, j)
                    continue
                }
                if (d == '{' || d == '[') {
                    depth += 1
                    j += 1
                    continue
                }
                if (d == '}' || d == ']') {
                    depth -= 1
                    j += 1
                    if (depth == 0) return j
                    continue
                }
                j += 1
            }
            throw DeenDataException("unterminated container at $i")
        }
        var j = i
        while (j < json.length) {
            val d = json[j]
            if (d == ',' || d == '}' || d == ']' || d == ' ' || d == '\n' || d == '\r' || d == '\t') break
            j += 1
        }
        return j
    }
}

/** Where each sura and each ayah sits inside the raw document. */
internal class AyahSpans(
    val suraFirst: IntArray,
    val starts: IntArray,
    val ends: IntArray
)

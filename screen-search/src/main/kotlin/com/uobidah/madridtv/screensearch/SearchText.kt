package com.uobidah.madridtv.screensearch

/**
 * How a string is folded before two of them are compared.
 *
 * Arabic writes the same word several ways: hamza on an alef or a bare alef, a final ya written with dots or without,
 * a ta marbuta or a ha, harakat that most people leave out when they type. A search that compares letters literally
 * finds "الأهلي" but not "الاهلى", which is the same club. So every comparison goes through [fold], on both sides.
 *
 * Latin names are folded the same way (case, accents), because the published data carries both the Arabic name and the
 * Latin slug and he may type either.
 */
object SearchText {

    /** The alef family, the final ya, the ta marbuta and the hamza carriers all fold to one letter each. */
    private fun letter(cp: Int): Int = when (cp) {
        0x0623, 0x0625, 0x0622, 0x0671, 0x0672, 0x0673 -> 0x0627 // أ إ آ ٱ ٲ ٳ -> ا
        0x0649, 0x06CC -> 0x064A                                 // ى -> ي
        0x0629, 0x06C0, 0x06D5 -> 0x0647                          // ة -> ه
        0x0624 -> 0x0648                                          // ؤ -> و
        0x0626 -> 0x064A                                          // ئ -> ي
        0xFEFB, 0xFEFC -> 0x0644                                   // lam-alef ligature -> ل
        0xFEF5, 0xFEF6, 0xFEF7, 0xFEF8, 0xFEF9, 0xFEFA -> 0x0644  // lam-alef with hamza -> ل
        else -> cp
    }

    /** Harakat, Quranic marks, tatweel, Latin combining accents and the invisible direction marks are not letters. */
    private fun ignored(cp: Int): Boolean =
        cp in 0x0300..0x036F ||
            cp in 0x0610..0x061A ||
            cp in 0x064B..0x065F ||
            cp == 0x0670 ||
            cp in 0x06D6..0x06ED ||
            cp == 0x0640 ||
            cp in 0x200B..0x200F ||
            cp in 0x202A..0x202E ||
            cp in 0x2066..0x2069 ||
            cp == 0xFEFF

    private fun digit(cp: Int): Int = when (cp) {
        in 0x0660..0x0669 -> cp - 0x0660 + '0'.code   // Arabic-Indic
        in 0x06F0..0x06F9 -> cp - 0x06F0 + '0'.code   // Persian
        else -> cp
    }

    /** Lower case, no marks, one letter per sound, single spaces, nothing that is not a letter or a digit. */
    fun fold(raw: String): String {
        // Latin accents are decomposed first, so "Café" and "Cafe" are the same word once the marks are dropped below.
        val src = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFD)
        val out = StringBuilder(src.length)
        var i = 0
        while (i < src.length) {
            val cp = src.codePointAt(i)
            i += Character.charCount(cp)
            if (ignored(cp)) continue
            val c = Character.toChars(digit(letter(cp)))
            val s = String(c).lowercase()
            for (ch in s) {
                if (ch.isLetterOrDigit()) out.append(ch) else if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
            }
        }
        while (out.isNotEmpty() && out.last() == ' ') out.deleteAt(out.length - 1)
        return out.toString()
    }

    /**
     * The words of [raw], plus the same words without a leading "ال": he types "ريال" and the data says "الريال",
     * or the other way round, and both must find it. A word of three letters or fewer keeps only its own form.
     */
    fun tokens(raw: String): List<String> {
        val words = fold(raw).split(' ').filter { it.isNotEmpty() }
        val out = ArrayList<String>(words.size * 2)
        for (w in words) {
            out += w
            if (w.length > 3 && w.startsWith("ال")) out += w.substring(2)
        }
        return out
    }

    private fun fieldScore(token: String, field: String): Int {
        val words = field.split(' ')
        var best = 0
        for (w in words) {
            val bare = if (w.length > 3 && w.startsWith("ال")) w.substring(2) else w
            best = maxOf(
                best,
                when {
                    w == token || bare == token -> 100
                    w.startsWith(token) || bare.startsWith(token) -> 70
                    w.contains(token) || bare.contains(token) -> 30
                    else -> 0
                }
            )
        }
        return best
    }

    /**
     * 0 when any word of the query is nowhere in [fields]; otherwise a score that grows with how well it matches.
     * A field that is exactly the query, or starts with it, scores above a field that merely contains it.
     */
    fun score(query: String, fields: List<String>): Int {
        val q = tokens(query)
        if (q.isEmpty()) return 0
        val folded = fields.map { fold(it) }.filter { it.isNotEmpty() }
        if (folded.isEmpty()) return 0
        var total = 0
        // Every word of the query has to land somewhere, but either of its forms will do: "الريال" and "ريال" are one
        // word, and the data may carry either.
        for (word in fold(query).split(' ').filter { it.isNotEmpty() }) {
            val forms = if (word.length > 3 && word.startsWith("ال")) listOf(word, word.substring(2)) else listOf(word)
            var best = 0
            for (form in forms) for (f in folded) best = maxOf(best, fieldScore(form, f))
            if (best == 0) return 0
            total += best
        }
        val whole = fold(query)
        if (whole.isNotEmpty()) {
            if (folded.any { it == whole }) total += 120
            else if (folded.any { it.startsWith(whole) }) total += 60
        }
        return total
    }
}

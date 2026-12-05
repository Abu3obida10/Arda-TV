package com.uobidah.madridtv.designkit

/**
 * The target TV font lacks many symbols. Text must be Arabic letters, Latin letters, digits and plain punctuation.
 * Icons are vector drawables only. Screens assert their own strings with isSafe in tests.
 */
object Glyphs {
    fun isSafe(s: String): Boolean = firstUnsafe(s) == null

    /** The first code point that is not allowed, or null. */
    fun firstUnsafe(s: String): Int? {
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (!allowed(cp)) return cp
            i += Character.charCount(cp)
        }
        return null
    }

    private fun allowed(cp: Int): Boolean = when {
        cp < 0x80 -> true
        cp in 0x0600..0x06FF && cp !in 0x0660..0x0669 && cp !in 0x06F0..0x06F9 -> true
        cp in 0xFE70..0xFEFF -> true
        cp == 0x200F || cp == 0x200E || cp == 0x00A0 -> true
        else -> false
    }

    /** Standard transliterations for letters that have no combining-mark decomposition. */
    private val translit: Map<Int, String> = mapOf(
        0x00F8 to "o", 0x00D8 to "O", 0x00E6 to "ae", 0x00C6 to "AE",
        0x0111 to "d", 0x0110 to "D", 0x0142 to "l", 0x0141 to "L",
        0x00FE to "th", 0x00DE to "Th", 0x00DF to "ss", 0x1E9E to "SS",
        0x00F0 to "d", 0x00D0 to "D", 0x0131 to "i", 0x0130 to "I",
        0x0153 to "oe", 0x0152 to "OE", 0x0127 to "h", 0x0126 to "H"
    )

    /**
     * Display form of a name. A character the font can draw is returned as it is. Only characters it
     * cannot draw are folded: listed letters by standard transliteration, anything else by stripping
     * combining marks to its base letter. A character with no fold is left alone, so isSafe still
     * reports it rather than the name being silently changed. Display only: keep the published name
     * in the model. Pure Kotlin, no Android dependency.
     */
    fun foldForDisplay(name: String): String {
        if (isSafe(name)) return name
        val out = StringBuilder(name.length + 4)
        var i = 0
        while (i < name.length) {
            val cp = name.codePointAt(i)
            i += Character.charCount(cp)
            if (allowed(cp)) { out.appendCodePoint(cp); continue }
            val t = translit[cp]
            if (t != null) { out.append(t); continue }
            val base = java.text.Normalizer.normalize(String(Character.toChars(cp)), java.text.Normalizer.Form.NFD)
                .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() && Character.getType(it) != Character.COMBINING_SPACING_MARK.toInt() && Character.getType(it) != Character.ENCLOSING_MARK.toInt() }
            if (base.isNotEmpty() && base.codePoints().allMatch { allowed(it) }) out.append(base) else out.appendCodePoint(cp)
        }
        return out.toString()
    }
}

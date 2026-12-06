package com.uobidah.madridtv.screensearch

/**
 * The on-screen keyboard, as data: three rows of Arabic letters and a row of commands. It is a second step, never the
 * way in: he narrows with the chips and the category tabs first, and opens this only when he wants to type.
 *
 * Four arrow keys move inside it, the centre key types the letter it is on, and every letter is one press. The query it
 * builds is folded by [SearchText], so what he types and what the data says meet in the middle.
 */
object SearchKeyboard {

    /** Letters in reading order: the first key of a row is the rightmost one, because the screen is Arabic. */
    val rows: List<List<String>> = listOf(
        listOf("ض", "ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "د"),
        listOf("ش", "س", "ي", "ب", "ل", "ا", "ت", "ن", "م", "ك", "ط"),
        listOf("ئ", "ء", "ؤ", "ر", "لا", "ى", "ة", "و", "ز", "ظ", "أ", "إ")
    )

    /** The command row: a space, a backspace, a clear, and the key that puts the keyboard away. */
    const val SPACE = "مسافة"
    const val DELETE = "حذف"
    const val CLEAR = "مسح"
    const val DONE = "تم"

    val commands: List<String> = listOf(SPACE, DELETE, CLEAR, DONE)

    /** The row the commands sit on: one past the last letter row. */
    val commandRow: Int get() = rows.size

    val rowCount: Int get() = rows.size + 1

    fun rowLength(row: Int): Int = if (row == commandRow) commands.size else rows[row].size

    fun keyAt(row: Int, col: Int): String? = when {
        row < 0 || row >= rowCount -> null
        row == commandRow -> commands.getOrNull(col)
        else -> rows[row].getOrNull(col)
    }

    /** The query after [key] is pressed. The commands that change the query are handled here, not in the view. */
    fun apply(query: String, key: String): String = when (key) {
        SPACE -> if (query.isEmpty() || query.endsWith(" ")) query else "$query "
        DELETE -> query.dropLast(1)
        CLEAR -> ""
        DONE -> query
        else -> if (key.length == 1 || key == "لا") query + key else query
    }

    /** True when [key] leaves the keyboard on screen: typing does, closing does not. */
    fun staysOpen(key: String): Boolean = key != DONE
}

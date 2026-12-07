package com.uobidah.madridlauncher.data

/**
 * True when a feed field carries no usable value: blank, a bare dash, or the
 * feed's own word for "we do not know". Nothing on a screen may print these as
 * a value; the screen says its own not-yet sentence instead.
 */
fun isUnknownValue(v: String?): Boolean {
    val t = v?.trim().orEmpty()
    if (t.isEmpty()) return true
    if (t == "غير معروف" || t == "غير معلن" || t.equals("unknown", true) || t.equals("n/a", true)) return true
    return t.all { it == '-' || it == '\u2013' || it == '\u2014' || it.isWhitespace() }
}

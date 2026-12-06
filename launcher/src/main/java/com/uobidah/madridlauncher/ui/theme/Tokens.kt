package com.uobidah.madridlauncher.ui.theme

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/**
 * The design tokens measured off the approved render, loaded from
 * assets/design/tokens.json. Screens read colours and sizes from here instead
 * of carrying hand-written numbers, so a re-measure is a data change.
 *
 * A missing or broken file falls back to the compiled defaults, which are the
 * same numbers, so the launcher never fails to draw over a token file.
 */
object Tokens {
    @Volatile
    private var root: JSONObject? = null

    fun install(raw: String) {
        root = runCatching { JSONObject(raw) }.getOrNull()
    }

    fun load(context: Context) {
        runCatching {
            context.assets.open("design/tokens.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.onSuccess { install(it) }
    }

    /** Colour at colors.<name>.rgb, or [fallback]. */
    fun color(name: String, fallback: Color): Color {
        val rgb = runCatching {
            root!!.getJSONObject("colors").getJSONObject(name).getJSONArray("rgb")
        }.getOrNull() ?: return fallback
        if (rgb.length() < 3) return fallback
        return Color(rgb.getInt(0), rgb.getInt(1), rgb.getInt(2))
    }

    /** Number at a dotted path, or [fallback]. */
    fun num(path: String, fallback: Float): Float {
        val base = root ?: return fallback
        val parts = path.split('.')
        var node: JSONObject = base
        for (i in 0 until parts.size - 1) {
            node = node.optJSONObject(parts[i]) ?: return fallback
        }
        return node.optDouble(parts.last(), fallback.toDouble()).toFloat()
    }

    fun dp(path: String, fallback: Float): Dp = num(path, fallback).dp
}

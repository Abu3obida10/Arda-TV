package com.uobidah.madridtv

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.uobidah.madridtv.designkit.CardView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp
import com.uobidah.madridtv.screenhome.DockTile

/**
 * The app list, over the home. The same list serves both buttons on the row: All apps launches an app, and the add
 * tile picks one to pin. It is a real list of installed apps, so every card here opens something.
 */
class AllAppsOverlay(context: Context) : FrameLayout(context) {

    var isOpen: Boolean = false
        private set

    private val cards = ArrayList<CardView>()

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        visibility = GONE
        setBackgroundColor(Palette.bgDeep)
    }

    fun open(apps: List<DockTile>, title: String, onPick: (DockTile) -> Unit) {
        removeAllViews()
        cards.clear()

        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = LAYOUT_DIRECTION_RTL
            setPadding(context.dp(Space.XL), context.dp(Space.L), context.dp(Space.XL), context.dp(Space.XL))
        }
        col.addView(Txt.make(context, title, Type.TITLE, Palette.textPrimary, bold = true))

        for (row in apps.chunked(COLUMNS)) {
            val line = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = LAYOUT_DIRECTION_RTL
                gravity = Gravity.START
            }
            line.addView(View(context), LinearLayout.LayoutParams(0, 1, 0f))
            for (tile in row) line.addView(card(tile, onPick))
            col.addView(line)
        }

        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        visibility = VISIBLE
        bringToFront()
        isOpen = true
        cards.firstOrNull()?.requestFocus()
    }

    fun close() {
        visibility = GONE
        isOpen = false
        removeAllViews()
        cards.clear()
    }

    private fun card(tile: DockTile, onPick: (DockTile) -> Unit): View {
        val c = CardView(context, focusableCard = true)
        c.artRest()
        c.layoutParams = LinearLayout.LayoutParams(context.dp(TILE_W), context.dp(TILE_H)).apply {
            marginEnd = context.dp(Space.S)
            bottomMargin = context.dp(Space.S)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutDirection = LAYOUT_DIRECTION_RTL
        }
        tile.icon?.let { d ->
            val iv = ImageView(context).apply { setImageDrawable(d); scaleType = ImageView.ScaleType.FIT_CENTER; isFocusable = false }
            col.addView(iv, LinearLayout.LayoutParams(context.dp(44f), context.dp(44f)))
        }
        val label = Txt.make(context, tile.label, Type.LABEL, Palette.textPrimary, bold = true).apply {
            gravity = Gravity.CENTER
            isFocusable = false
            maxLines = 3
        }
        col.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        c.addView(col, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        c.setOnClickListener { onPick(tile) }
        c.setOnFocusChangeListener { _, focused -> if (focused) c.artFocused() else c.artRest() }
        cards.add(c)
        return c
    }

    private companion object {
        const val COLUMNS = 6
        const val TILE_W = 186f
        const val TILE_H = 132f
    }
}

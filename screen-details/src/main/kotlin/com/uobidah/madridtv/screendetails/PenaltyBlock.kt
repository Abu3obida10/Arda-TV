package com.uobidah.madridtv.screendetails

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp
import org.json.JSONObject

/** One penalty the feed published: the side that took it, the taker, the minute, and his face when there is one. */
data class PenaltyRowUi(val home: Boolean, val player: String, val minute: Int?, val photo: String?)

/**
 * The penalty part of the two-team stats block.
 *
 * match_stats.json publishes eighteen stat rows and none of them is penalties, so this cannot be counted from the stats
 * file and is not derived here. What the feed does publish is a penalty goal as its own event type in match_events.json,
 * with the taker's name and his photo, and that is what this reads.
 *
 * The difference that decides what the block may draw: a fixture that has an events list and no penalty goal really had
 * none, so its zero is a real zero; a fixture with no events entry is one the feed has not covered, and there the block
 * draws nothing rather than a zero it cannot support. [homeName] and [awayName] are the page's own names for the two
 * clubs, passed in because the events file carries no names.
 */
data class PenaltyBlockUi(
    val homeName: String?,
    val awayName: String?,
    val penalties: List<PenaltyRowUi>
) {
    val homeCount: Int get() = penalties.count { it.home }
    val awayCount: Int get() = penalties.count { !it.home }
}

object MatchEventsReader {
    private const val TAG = "ArdaMatchEvents"

    fun penalties(root: JSONObject?, matchKey: String?, homeName: String? = null, awayName: String? = null): PenaltyBlockUi? {
        if (root == null || matchKey.isNullOrBlank()) return null
        val matches = root.optJSONArray("matches") ?: return null
        for (i in 0 until matches.length()) {
            val m = matches.optJSONObject(i) ?: continue
            if (m.optString("match_key") != matchKey) continue
            val events = m.optJSONArray("events") ?: return PenaltyBlockUi(homeName, awayName, emptyList())
            val out = ArrayList<PenaltyRowUi>()
            for (j in 0 until events.length()) {
                val e = events.optJSONObject(j) ?: continue
                if (e.optString("type") != "penalty_goal") continue
                val who = e.optString("player_ar").trim()
                // A penalty with no taker named is not attributed to a side's row: the count would be right and the
                // line would be a blank.
                if (who.isEmpty()) continue
                out += PenaltyRowUi(
                    home = e.optString("team") == "home",
                    player = who,
                    minute = if (e.has("minute") && !e.isNull("minute")) e.optInt("minute") else null,
                    photo = e.optString("player_photo").takeIf { it.isNotBlank() }
                )
            }
            return PenaltyBlockUi(homeName, awayName, out)
        }
        return null
    }
}

/**
 * The penalty row, drawn: the two counts against the two club names, then one line per penalty with the taker's face,
 * his name and the minute.
 *
 * Nothing is drawn when the fixture has no penalty goal, even when the feed is sure there were none: a row of two
 * zeros on a page that already says the score is noise, and it is the row he complains about. The counts are Latin
 * digits like every other number on the page.
 *
 * [photo] is the page's image loader, passed in as the league table's crests are: the block owns no cache and no
 * network. A face the loader cannot produce is drawn as the taker's first letter on the same disc, which is the page's
 * own treatment for a player with no published face.
 */
object PenaltyBlock {

    const val TITLE = "ركلات الجزاء"

    private const val FACE_DP = 26f

    fun build(context: Context, ui: PenaltyBlockUi?, photo: ((String) -> Drawable?)? = null): View? {
        if (ui == null || ui.penalties.isEmpty()) return null
        // The page is Arabic-only and every text in it is RTL; the block states its own direction so the counts row
        // reads home-first from the right even when it is laid out on its own, as the harness and the tests do.
        val block = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            clipChildren = false
        }
        block.addView(heading(context, ui), matchWidth())
        for (p in ui.penalties) block.addView(line(context, p, photo), matchWidth())
        return block
    }

    private fun matchWidth() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    /**
     * The title on its own line, the two club counts under it. Putting the title and the first count on one line made
     * the title read as part of that club's row, which is how the previous render looked.
     */
    private fun heading(context: Context, ui: PenaltyBlockUi): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, context.dp(Space.XS), 0, context.dp(Space.XS))
        }
        col.addView(
            Txt.make(context, TITLE, Type.CAPTION, Palette.textMuted, maxLines = 1, gravity = Gravity.START),
            matchWidth()
        )
        col.addView(counts(context, ui), matchWidth())
        return col
    }

    /**
     * The two counts, one club per line: «شتوتغارت 0» over «دينامو دريسدن 1».
     *
     * They are two lines and not one "home 0 — 1 away" line on purpose. A single line mixes Arabic names with Latin
     * digits, and bidi decides which club lands on which side of the dash - the first render put the home club on the
     * left. Two lines have no such freedom: the home club is the upper line whatever the layout direction does.
     */
    private fun counts(context: Context, ui: PenaltyBlockUi): LinearLayout {
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        for ((name, count) in listOf(ui.homeName to ui.homeCount, ui.awayName to ui.awayCount)) {
            if (name.isNullOrBlank()) continue
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(
                Txt.make(context, name, Type.CAPTION, Palette.textSecondary, maxLines = 1, gravity = Gravity.START),
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            )
            row.addView(
                Txt.make(context, count.toString(), Type.CAPTION, Palette.textPrimary, bold = true, maxLines = 1, gravity = Gravity.CENTER)
                    .apply { textDirection = View.TEXT_DIRECTION_LTR },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply { marginStart = context.dp(Space.XS) }
            )
            // The slack goes after the pair, so the count stays against its club instead of at the far edge.
            row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
            col.addView(row, matchWidth())
        }
        return col
    }

    private fun line(context: Context, p: PenaltyRowUi, photo: ((String) -> Drawable?)?): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(Space.XS), 0, context.dp(Space.XS))
        }
        row.addView(face(context, p, photo), LinearLayout.LayoutParams(facePx(context), facePx(context)))
        // The minute sits against the name, not at the far edge: a lone number a hand's width away from the player it
        // belongs to reads as a second column that lost its heading.
        row.addView(
            Txt.make(context, p.player, Type.LABEL, Palette.textPrimary, bold = true, maxLines = 1, gravity = Gravity.START),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(Space.XS) }
        )
        if (p.minute != null) {
            row.addView(
                Txt.make(context, p.minute.toString(), Type.CAPTION, Palette.textMuted, maxLines = 1, gravity = Gravity.CENTER)
                    .apply { textDirection = View.TEXT_DIRECTION_LTR },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = context.dp(Space.XS) }
            )
        }
        row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        return row
    }

    /** The taker's face on a disc: his photo when the loader has it, his first letter when it does not. */
    private fun face(context: Context, p: PenaltyRowUi, photo: ((String) -> Drawable?)?): View {
        val size = facePx(context)
        val disc = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Palette.cardStrong) }
        val frame = FrameLayout(context).apply { background = disc; clipChildren = false }
        val drawable = p.photo?.let { photo?.invoke(it) }
        if (drawable != null) {
            frame.addView(ImageView(context).apply {
                setImageDrawable(drawable)
                scaleType = ImageView.ScaleType.CENTER_CROP
                // A square photo on a round disc shows four corners; the outline keeps the face inside the circle.
                outlineProvider = object : android.view.ViewOutlineProvider() {
                    override fun getOutline(view: View, outline: android.graphics.Outline) {
                        outline.setOval(0, 0, view.width, view.height)
                    }
                }
                clipToOutline = true
            }, FrameLayout.LayoutParams(size, size))
        } else {
            val initial = p.player.firstOrNull()?.toString() ?: ""
            frame.addView(
                Txt.make(context, initial, Type.CAPTION, Palette.textSecondary, bold = true, maxLines = 1, gravity = Gravity.CENTER),
                FrameLayout.LayoutParams(size, size)
            )
        }
        return frame
    }

    fun facePx(context: Context): Int = context.dp(FACE_DP)
}

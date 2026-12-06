package com.uobidah.madridtv.screensettings.pages

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.uobidah.madridtv.designkit.Icons
import com.uobidah.madridtv.screensettings.Scheme

/**
 * Full-screen favourite teams: three cards per club (last, current or next, the one after), goals on the scoring side,
 * scorer photos and minutes, an add-team row. Data comes in from the host; a missing match or value shows "غير متاح".
 */
class FavouriteTeamsPage(
    context: Context,
    teams: List<TeamPage>,
    photos: Photos,
    private val onOpenFixture: (String) -> Unit,
    // Null when the host has no picker behind it: the row is then not drawn at all, the same rule the settings
    // screen applies to a destination row it cannot back with a page.
    private val onAddTeam: (() -> Unit)?,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val page = PageFrame(context, "الفرق المفضلة", "آخر مباراة، الحالية أو القادمة، والتي بعدها")
    private val s: Scheme get() = page.scheme

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        addView(page, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        if (teams.isEmpty()) page.body.addView(textOf(context, "لا يوجد فريق مفضل بعد", 18f, s.muted, lines = 2))
        teams.forEach { t ->
            page.body.addView(teamHeader(t.team, photos))
            page.body.addView(cards(t, photos))
            page.body.addView(spacer(8f))
        }
        if (onAddTeam != null) page.body.addView(addTeamRow())
        post { page.body.findFocus() ?: firstTarget()?.requestFocus() }
    }

    /** Host calls this on BACK. Always consumes and hands control back. */
    fun handleBack(): Boolean { onBack(); return true }

    private fun firstTarget(): View? {
        var found: View? = null
        fun walk(v: View) {
            if (found != null) return
            if (v.isFocusable && v.isClickable) { found = v; return }
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(page)
        return found
    }

    private fun spacer(dp: Float) = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, context.px(dp))
    }

    private fun teamHeader(team: TeamRef, photos: Photos): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.px(10f), context.px(10f), context.px(10f), context.px(6f))
        }
        row.addView(crest(context, photos.team(team.id), team.nameAr, 40f, s))
        row.addView(textOf(context, team.nameAr.ifBlank { ABSENT }, 22f, s.text, bold = true, lines = 2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.px(10f) })
        row.addView(iconOf(context, Icons.Icon.STAR, s.accent, 22f),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = context.px(8f) })
        row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        return row
    }

    private fun cards(t: TeamPage, photos: Photos): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val slots = listOf("آخر مباراة" to t.last, "الحالية أو القادمة" to t.current, "التي بعدها" to t.next)
        slots.forEach { (slot, f) ->
            row.addView(frameOf(context, s, card(slot, f, photos)),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = context.px(6f)
                    marginEnd = context.px(6f)
                })
        }
        return row
    }

    private fun card(slot: String, f: Fixture?, photos: Photos): View {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.px(14f), context.px(12f), context.px(14f), context.px(12f))
            background = cardBg(context, s)
            minimumHeight = context.px(300f)
        }
        col.addView(textOf(context, slot, 14f, s.muted, lines = 1))
        if (f == null) {
            col.addView(textOf(context, ABSENT, 18f, s.text, bold = true, lines = 2),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
            return col
        }
        col.addView(textOf(context, f.competitionAr.ifBlank { ABSENT }, 14f, s.muted, lines = 2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(2f) })
        val opp = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        opp.addView(crest(context, photos.team(f.opponentId), f.opponentAr, 30f, s))
        opp.addView(textOf(context, f.opponentAr.ifBlank { ABSENT }, 18f, s.text, bold = true, lines = 2),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.px(8f) })
        col.addView(opp, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
        col.addView(stateLine(f), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
        if (f.scorers.isNotEmpty()) {
            f.scorers.take(4).forEach { sc ->
                col.addView(scorerRow(sc, photos), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(4f) })
            }
        }
        col.addView(textOf(context, "القناة: " + (f.channelAr?.takeIf { it.isNotBlank() } ?: "لم يُعلن بعد"), 12f, s.muted, lines = 2),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(6f) })
        col.isFocusable = true
        col.isClickable = true
        col.contentDescription = "${slot} ${f.opponentAr} ${f.competitionAr}"
        col.setOnClickListener { onOpenFixture(f.id) }
        return col
    }

    private fun stateLine(f: Fixture): View {
        val row = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val word = when (f.state) {
            FixtureState.FINISHED -> "انتهت"
            FixtureState.LIVE -> "مباشر" + (f.liveMinute?.let { " $it'" } ?: "")
            FixtureState.UPCOMING -> "لم تبدأ"
        }
        val tint = if (f.state == FixtureState.LIVE) s.accent else s.text
        row.addView(textOf(context, word, 14f, tint, bold = true, lines = 1))
        if (f.state == FixtureState.UPCOMING) row.addView(textOf(context, clockAr(f.kickoffEpochMs), 14f, s.muted, lines = 1))
        if (f.state != FixtureState.UPCOMING) {
            row.addView(textOf(context, "أهدافنا " + countAr(f.homeGoals), 14f, s.text, lines = 1),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = context.px(4f) })
            row.addView(textOf(context, "أهدافهم " + countAr(f.awayGoals), 14f, s.muted, lines = 1))
        }
        return row
    }

    private fun scorerRow(sc: Scorer, photos: Photos): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = (if (sc.forHome) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
        }
        val photo = crest(context, photos.player(sc.playerId), sc.nameAr, 18f, s)
        val name = textOf(context, sc.nameAr.ifBlank { ABSENT }, 14f, if (sc.forHome) s.text else s.muted, lines = 2)
        name.maxWidth = context.px(140f)
        val min = textOf(context, "${sc.minute}'", 12f, s.accent, lines = 1)
        fun wrap(start: Int = 0) = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = start }
        // Our goals stay packed on the right of the card, the opponent's on the left: the minute never floats to the far side.
        if (sc.forHome) { row.addView(name); row.addView(min, wrap(context.px(6f))); row.addView(photo, wrap(context.px(6f))) }
        else { row.addView(photo); row.addView(min, wrap(context.px(6f))); row.addView(name, wrap(context.px(6f))) }
        row.contentDescription = "${sc.nameAr} ${sc.minute}"
        return row
    }

    private fun addTeamRow(): View = rowOf(context, s, "إضافة فريق", { onAddTeam?.invoke() }) { row ->
        row.addView(iconOf(context, Icons.Icon.STAR, s.accent, 22f))
        row.addView(textOf(context, "إضافة فريق", 18f, s.text, bold = true, lines = 1),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = context.px(10f) })
        row.addView(iconOf(context, Icons.Icon.CHEVRON, s.muted, 20f))
    }
}

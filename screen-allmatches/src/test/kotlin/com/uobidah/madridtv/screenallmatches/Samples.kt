package com.uobidah.madridtv.screenallmatches

import com.uobidah.madridtv.contracts.ChannelPair
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.Origin
import com.uobidah.madridtv.contracts.Side
import java.time.LocalDate
import java.time.ZoneId

/** Fixed samples: the screen's clock is 2026-12-04 20:00 in Cairo, so every relative tab has a known answer. */
object Samples {
    val cairo: ZoneId = ZoneId.of("Africa/Cairo")
    const val TODAY = "2026-12-04"
    const val YESTERDAY = "2026-12-03"
    const val TWO_DAYS_AGO = "2026-12-02"
    const val TOMORROW = "2026-12-05"
    const val IN_TWO_DAYS = "2026-12-06"

    fun ms(date: String, hh: Int, mm: Int = 0): Long =
        LocalDate.parse(date).atTime(hh, mm).atZone(cairo).toInstant().toEpochMilli()

    val nowMs: Long = ms(TODAY, 20)

    fun pair(ch: String, com: String?) = ChannelPair(ch, com, null, Origin.YS, setOf(Origin.YS), "x", 1)

    fun live(key: String, status: LiveStatus, h: Int?, a: Int?, minute: String? = null, stale: Boolean = false) = LiveScore(
        key, null, "2026-12-04", 0, "", "", null, status, minute, h, a, null, null, null, null, "two_source_agree", null, 0, stale
    )

    fun goal(name: String, side: Side, min: Int, added: Int? = null, st: GoalState = GoalState.CONFIRMED) =
        Goal(name, side, min, added, "goal", null, null, st)

    fun card(
        key: String, at: Long, home: String?, away: String?, hs: String? = "h-$key", aslug: String? = "a-$key",
        live: LiveScore? = null, goals: List<Goal> = emptyList(), pairs: List<ChannelPair> = emptyList(),
        state: CommentatorState = CommentatorState.ANNOUNCED, comp: String? = "الدوري المصري الممتاز", round: String? = "الجولة 12",
        status: String = "confirmed"
    ) = MatchCard(key, at, comp, round, home, away, hs, aslug, null, null, live, goals, pairs, state, null, status)

    /** A stress day: long names, a stale minute, three broadcast lines, absent fields, rows with no teams. */
    fun stressDay(date: String): MatchDay = MatchDay(date, listOf(
        card("m1", ms(date, 18), "الأهلي", "الزمالك", hs = "al-ahly", aslug = "zamalek",
            live = live("m1", LiveStatus.LIVE, 5, 4, "75'"),
            goals = listOf(
                goal("محمود عبد المنعم كهربا", Side.HOME, 3), goal("وسام أبو علي", Side.HOME, 18), goal("حسين الشحات", Side.HOME, 33),
                goal("أحمد سيد زيزو", Side.AWAY, 10), goal("ناصر ماهر", Side.AWAY, 55, st = GoalState.UNCONFIRMED),
                goal("ملغى", Side.AWAY, 73, st = GoalState.CANCELLED)
            ),
            pairs = listOf(pair("بي إن سبورت 1 HD", "عصام الشوالي"), pair("بي إن سبورت 1 HD", "عصام الشوالي"), pair("أون تايم سبورتس", "خالد الغندور"), pair("الكأس HD", null)),
            status = "single-source"),
        card("m2", ms(date, 19), "ريال مدريد", "برشلونة", hs = "real-madrid", aslug = "barcelona", live = live("m2", LiveStatus.NOT_STARTED, 0, 0),
            pairs = emptyList(), state = CommentatorState.NOT_ANNOUNCED_YET, comp = "الدوري الإسباني", round = null),
        card("m3", ms(date, 20), "مانشستر يونايتد", "ليفربول", hs = "man-united", aslug = "liverpool", live = live("m3", LiveStatus.FINISHED, 2, 2),
            goals = listOf(goal("ماركوس راشفورد", Side.HOME, 12), goal("محمد صلاح", Side.AWAY, 40)),
            pairs = listOf(pair("إس إس سي 1", "فارس عوض")), comp = "الدوري الإنجليزي الممتاز"),
        card("m8", ms(date, 22), "بيراميدز", "سيراميكا كليوباترا", live = live("m8", LiveStatus.FINISHED, 3, 1),
            goals = listOf(goal("رمضان صبحي", Side.HOME, 5))),
        card("m4", 0, null, null, hs = null, aslug = null, comp = null, round = null, state = CommentatorState.NO_BROADCAST_INFO),
        card("m6", ms(date, 17), null, "فريق بلا بيانات أخرى", hs = null, aslug = null, comp = null, round = null, state = CommentatorState.UNKNOWN),
        card("m7", ms(date, 16), null, null, hs = null, aslug = null, comp = "بطولة", round = null),
        card("m5", ms(date, 21), "نادي مصر للتأمين الرياضي", "الاتحاد السكندري للألعاب الرياضية", live = live("m5", LiveStatus.LIVE, 1, 0, "12'", stale = true),
            pairs = listOf(pair("قناة ON Sport الرياضية المصرية الأولى", "المعلق الرياضي المعروف أحمد الطيب")))
    ))

    /** Five listed days: the day before yesterday is empty, so a tab with no data is always in reach. */
    fun days(): List<MatchDay> = listOf(
        MatchDay(TWO_DAYS_AGO, emptyList()),
        stressDay(YESTERDAY),
        stressDay(TODAY),
        stressDay(TOMORROW),
        stressDay(IN_TWO_DAYS)
    )

    val favourites: Set<String> = setOf("al-ahly", "real-madrid", "man-united")

    /** Every match the screen should draw for a day: the ones with at least one team name. */
    fun drawn(date: String): Int = stressDay(date).cards.count { it.homeNameAr != null || it.awayNameAr != null }
}

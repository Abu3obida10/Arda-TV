package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.CairoZone
import com.uobidah.madridlauncher.data.LatinDigitsLocale
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.RemoteImages
import com.uobidah.madridlauncher.data.Scorer
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.theme.BackdropBase
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import java.time.Instant
import java.time.format.DateTimeFormatter

/** Drawer rows that open an in-app screen. Quran radio is not one of them. */
/** The three entries that open the deen section; it draws its own chrome. */
private val DeenTitles = setOf("حصن المسلم", "الأذكار", "المصحف")

val ScreenTitles = setOf(
    "كل المباريات", "IPTV", "حصن المسلم", "تلاوات المشايخ", "المصحف", "الأذكار", "تنظيف الذاكرة",
    "تحديث البرنامج", "الإعدادات",
    "إذاعة القرآن", "الابتهالات", "ترتيب البطولات", "الهدافون والأسيستات", "التشكيلات",
)

private val DayFmt = DateTimeFormatter.ofPattern("EEEE d/M", LatinDigitsLocale)
private val TimeFmt = DateTimeFormatter.ofPattern("HH:mm", LatinDigitsLocale)

private fun day(i: Instant?) = i?.let { it.atZone(CairoZone).format(DayFmt) } ?: com.uobidah.madridlauncher.data.MatchJson.UNKNOWN_TIME
private fun hm(i: Instant?) = i?.let { it.atZone(CairoZone).format(TimeFmt) } ?: com.uobidah.madridlauncher.data.MatchJson.UNKNOWN_TIME
private fun hasScore(m: MatchInfo) = m.scoreHome != null && m.scoreAway != null

@Composable
fun DrawerScreen(
    title: String,
    matches: List<MatchInfo>,
    detail: MatchInfo?,
    initialDayOffset: Long = 0L,
    onOpenMatch: (MatchInfo) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // IPTV carries its own title in the content, in gold, the way the approved
    // renders do; the shared white header above it would be a second title.
    val deenTitle = title in DeenTitles
    // The deen section draws its own headers in its own palette (paper or
    // night), so the shared white header above it would be a second title.
    // A match detail belongs to the matches screen and nowhere else: the same
    // state opened from a home card used to leak into every other screen.
    val showDetail = detail != null && title == "كل المباريات"
    val sharedHeader = (title != "IPTV" && !deenTitle) || showDetail
    val context = androidx.compose.ui.platform.LocalContext.current
    val deenPrefs = remember(context) { com.uobidah.madridlauncher.ui.DeenPrefs(context) }
    Column(modifier.background(BackdropBase).padding(horizontal = 48.dp, vertical = 28.dp)) {
        if (sharedHeader) {
            Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (showDetail) "تفاصيل المباراة" else title,
                    color = TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.weight(1f))
                // A remote has to show where it is: this is a focusable button
                // with the launcher's gold ring, not a bare clickable box.
                FocusableBox(
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(14.dp),
                    background = NavyCardAlt,
                    onClick = onBack,
                ) {
                    Box(
                        Modifier.fillMaxHeight().padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("رجوع", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        when {
            showDetail -> com.uobidah.madridlauncher.ui.screens.MatchDetailScreen(detail!!)
            title == "كل المباريات" -> AllMatches(matches, onOpenMatch, initialDayOffset)
            title == "تلاوات المشايخ" -> com.uobidah.madridlauncher.feature.audio.ui.RecitationSection(
                onExit = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            title == "التشكيلات" -> com.uobidah.madridlauncher.feature.lineups.LineupsSection(
                onExit = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            title == "ترتيب البطولات" -> com.uobidah.madridlauncher.feature.tables.StandingsSection(
                onExit = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            title == "الهدافون والأسيستات" -> com.uobidah.madridlauncher.feature.tables.ScorersSection(
                onExit = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            title == "الابتهالات" -> com.uobidah.madridlauncher.feature.audio.ui.IbtihalatSection(
                onExit = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            title == "إذاعة القرآن" -> com.uobidah.madridlauncher.feature.audio.ui.RadioSection(
                onExit = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            title == "المصادر" -> SourcesScreen(onBack = onBack, modifier = Modifier.fillMaxSize())
            title == "التشخيص" -> DiagnosticsScreen(Modifier.fillMaxSize())
            title == "الإعدادات" -> SettingsScreen(Modifier.fillMaxSize())
            title == "حصن المسلم" -> com.uobidah.madridlauncher.feature.deen.ui.DeenSection(
                destination = com.uobidah.madridlauncher.feature.deen.ui.DeenDestination.ADHKAR_BOOK,
                onExit = onBack,
                preferences = deenPrefs,
                modifier = Modifier.fillMaxSize(),
            )
            title == "الأذكار" -> com.uobidah.madridlauncher.feature.deen.ui.DeenSection(
                destination = com.uobidah.madridlauncher.feature.deen.ui.DeenDestination.ADHKAR_MORNING_EVENING,
                onExit = onBack,
                preferences = deenPrefs,
                modifier = Modifier.fillMaxSize(),
            )
            title == "المصحف" -> com.uobidah.madridlauncher.feature.deen.ui.DeenSection(
                destination = com.uobidah.madridlauncher.feature.deen.ui.DeenDestination.QURAN,
                onExit = onBack,
                preferences = deenPrefs,
                modifier = Modifier.fillMaxSize(),
            )
            title == "تحديث البرنامج" -> UpdateScreen(Modifier.fillMaxSize())
            title == "IPTV" -> com.uobidah.madridlauncher.iptv.IptvScreen(
                onBack = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            else -> EmptyState(title)
        }
    }
}

/** The filter could not be read: say so plainly instead of drawing every row. */
@Composable
private fun FilterUnreadable(reason: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(1100.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0D1420))
                .border(1.dp, Color(0xFF1C2740), RoundedCornerShape(16.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("فلتر المباريات مش مقروء", color = Gold, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Text(reason, color = TextSecondary, fontSize = 22.sp)
            Spacer(Modifier.height(6.dp))
            Text(
                "المتوقع نسخة " + com.uobidah.madridlauncher.data.FollowFilter.SCHEMA +
                    " وكل صف شايل علم المتابعة",
                color = TextSecondary, fontSize = 20.sp,
            )
        }
    }
}

@Composable
private fun EmptyState(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("لا يوجد محتوى لهذا القسم بعد", color = Gold, fontSize = 44.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("سيظهر هنا عند توفر بياناته", color = TextSecondary, fontSize = 24.sp)
        }
    }
}

private val ArabicWeekdays = arrayOf(
    "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد",
)
private val ArabicMonths = arrayOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
)

/** His window: seven days back, four days forward. */
private const val DAYS_BACK = 7
private const val DAYS_FORWARD = 4

/**
 * The matches screen: one day at a time behind three day tabs, that day's
 * matches grouped by competition with its round, and the matches laid out as two
 * columns of cards. Each card carries the channel, the commentator and the
 * satellite frequency; a team with no crest in the feed draws nothing at all.
 */
@Composable
private fun AllMatches(allRows: List<MatchInfo>, onOpen: (MatchInfo) -> Unit, initialDayOffset: Long = 0L) {
    // The list shows what he follows, and the flag comes from the data, not
    // from a league list compiled into the APK: changing it must not need a
    // build. When no row carries a flag, nothing is filtered, because an empty
    // list would be a worse answer than an unfiltered one.
    val flagged = remember(allRows) { allRows.filter { it.followed != null } }
    // Silence is not a "no" in the data, but on screen a list of every match with
    // no explanation is the worse answer: say the filter could not be read.
    val filterProblem = com.uobidah.madridlauncher.data.FollowFilter.problem(flagged.size)
    if (filterProblem != null) {
        FilterUnreadable(filterProblem)
        return
    }
    val matches = remember(allRows) { allRows.filter { it.followed == true } }
    if (matches.isEmpty()) { EmptyState("كل المباريات"); return }
    // The window is his, and it is a range rather than a count: seven days back
    // and four days forward, every day its own tab, whether the centre carries
    // fixtures for that day or not. A day with nothing on it says so; it does not
    // vanish. Widening or narrowing the window is then a data question, not a build.
    val today = java.time.LocalDate.now(CairoZone)
    val days = remember(today) {
        (DAYS_BACK downTo -DAYS_FORWARD).map { today.minusDays(it.toLong()) }
    }
    var selected by remember(today) { mutableStateOf(today.plusDays(initialDayOffset)) }
    // The starting day is a seam for the harness, not a lock: changing it moves
    // the strip, so a render can show a day inside the three and a day out at the
    // edge without pressing anything.
    androidx.compose.runtime.LaunchedEffect(initialDayOffset) {
        selected = today.plusDays(initialDayOffset)
    }
    val date = if (selected in days) selected else today
    // Filtered on status, not on a missing date: a postponed row keeps its date
    // on purpose, and it must not stand in a day list as if it were about to play.
    val dayMatches = remember(matches, date) {
        matches.filter { !it.isPostponed && it.kickoff?.atZone(CairoZone)?.toLocalDate() == date }
            .sortedBy { it.kickoff ?: java.time.Instant.MAX }
    }
    val postponed = remember(matches) { matches.filter { it.isPostponed } }
    Column(Modifier.fillMaxSize()) {
        val dayLabel = remember(date, today) {
            val w = ArabicWeekdays[date.dayOfWeek.value - 1]
            val mo = ArabicMonths[date.monthValue - 1]
            val relative = when (java.time.temporal.ChronoUnit.DAYS.between(today, date)) {
                -1L -> "أمس — "
                0L -> "اليوم — "
                1L -> "غدًا — "
                else -> ""
            }
            "$relative$w ${date.dayOfMonth} $mo ${date.year}"
        }
        DayStrip(
            date = date,
            today = today,
            canBack = date.isAfter(days.first()),
            canForward = date.isBefore(days.last()),
            onStep = { step ->
                val next = date.plusDays(step.toLong())
                if (next in days) selected = next
            },
            onToday = { selected = today },
        )
        Spacer(Modifier.height(10.dp))
        if (dayMatches.isEmpty() && postponed.isEmpty()) {
            EmptyDayPanel()
        } else {
            val byCompetition = remember(dayMatches) {
                dayMatches.groupBy { it.competition?.takeIf { c -> c.isNotBlank() } ?: "بطولات أخرى" }
            }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                byCompetition.forEach { (competition, list) ->
                    item(key = "comp-$competition") { LeagueHeader(competition, list.firstOrNull()?.round) }
                    items(list.chunked(3), key = { row -> row.joinToString("|") { it.key } }) { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { m ->
                                MatchTile(m, Modifier.weight(1f)) { onOpen(m) }
                            }
                            repeat(3 - pair.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                // Called-off fixtures stay reachable, in their own block, with
                // مؤجلة where a kickoff time would sit. They are not deleted from
                // the app because they were deleted from the calendar.
                if (postponed.isNotEmpty()) {
                    item(key = "postponed-header") { LeagueHeader("مؤجلة", null) }
                    items(postponed.chunked(3), key = { r -> "post-" + r.joinToString("|") { it.key } }) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { m -> MatchTile(m, Modifier.weight(1f)) { onOpen(m) } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The day strip: a large arrow at each end, one day named in the middle, and the
 * whole fortnight reachable by pressing.
 *
 * His words: «هيبقى في شريط بس في اتجاه يمين واتجاه شمال كبير كده... ومكتوب في اليوم
 * امس او اليوم او غدا... وفي نفس الوقت بيتقلب الاسبوع اللي ورا والاسبوع اللي قدام».
 *
 * Three decisions are made here rather than assumed:
 *  - each arrow carries the day it would move to, so a press is never blind;
 *  - the middle keeps his three words for أمس / اليوم / غدًا and uses the weekday and
 *    the date for anything further out, because «أمس» means nothing for six days ago;
 *  - «اليوم» sits beside the date whenever he is off today, so one press comes back.
 */
@Composable
internal fun DayStrip(
    date: java.time.LocalDate,
    today: java.time.LocalDate,
    canBack: Boolean,
    canForward: Boolean,
    onStep: (Int) -> Unit,
    onToday: () -> Unit,
) {
    val offset = java.time.temporal.ChronoUnit.DAYS.between(today, date)
    val name = when (offset) {
        -1L -> "أمس"
        0L -> "اليوم"
        1L -> "غدًا"
        else -> "${ArabicWeekdays[date.dayOfWeek.value - 1]} ${date.dayOfMonth}"
    }
    // At the edge the big line already carries the weekday, so the small line
    // carries the month and the year and does not say the weekday twice.
    val full = if (offset == -1L || offset == 0L || offset == 1L) {
        "${ArabicWeekdays[date.dayOfWeek.value - 1]} ${date.dayOfMonth} " +
            "${ArabicMonths[date.monthValue - 1]} ${date.year}"
    } else {
        "${ArabicMonths[date.monthValue - 1]} ${date.year}"
    }
    // 104 dp of arrow plus its caption needs more than the 112 dp the old strip
    // had: at 112 the caption was clipped by the row and only a sliver showed.
    Row(
        Modifier.fillMaxWidth().height(150.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // In an RTL row the first child is the rightmost one, and the strip reads
        // right to left: the right arrow goes back in time and the left arrow goes
        // forward. He corrected this himself - «الاتجاه يمين» is the past.
        ArrowButton(
            pointsLeft = false,
            caption = dayName(today, date.minusDays(1)),
            enabled = canBack,
            onClick = { onStep(-1) },
        )
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                name,
                color = Gold,
                fontSize = 40.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(full, color = Color(0xFF93A0B8), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (offset != 0L) {
                    Spacer(Modifier.width(16.dp))
                    TodayPill(onToday)
                }
            }
        }
        ArrowButton(
            pointsLeft = true,
            caption = dayName(today, date.plusDays(1)),
            enabled = canForward,
            onClick = { onStep(1) },
        )
    }
}

/** أمس / اليوم / غدًا inside the three, the weekday and the number outside them. */
private fun dayName(today: java.time.LocalDate, day: java.time.LocalDate): String =
    when (java.time.temporal.ChronoUnit.DAYS.between(today, day)) {
        -1L -> "أمس"
        0L -> "اليوم"
        1L -> "غدًا"
        else -> "${ArabicWeekdays[day.dayOfWeek.value - 1]} ${day.dayOfMonth}"
    }

/**
 * The thing you press. Big, because he said «كبير» twice, and it says where it
 * goes, so stepping is never blind. At the edge of the fortnight it dims and
 * takes no focus: a control that looks pressable and does nothing is worse than
 * one that is visibly finished.
 */
@Composable
private fun ArrowButton(
    pointsLeft: Boolean,
    caption: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    var focused by remember(pointsLeft) { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .width(148.dp)
                .height(104.dp)
                .clip(shape)
                .background(Color(0xFF101724))
                .then(if (focused && enabled) Modifier.border(3.dp, Gold, shape) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .then(if (enabled) Modifier.focusable().clickable { onClick() } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Canvas(Modifier.width(52.dp).height(70.dp)) {
                val w = size.width
                val h = size.height
                val tint = if (enabled) Gold else Color(0xFF3A4457)
                val path = androidx.compose.ui.graphics.Path().apply {
                    if (pointsLeft) {
                        moveTo(w, 0f); lineTo(w, h); lineTo(0f, h / 2f)
                    } else {
                        moveTo(0f, 0f); lineTo(0f, h); lineTo(w, h / 2f)
                    }
                    close()
                }
                drawPath(path, tint)
            }
        }
        Spacer(Modifier.height(6.dp))
        // The caption stays inside the arrow's own width, so it can never run off
        // the page edge on the side the arrow sits flush to.
        Text(
            caption,
            color = if (enabled) Color(0xFF93A0B8) else Color(0xFF3A4457),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(148.dp),
        )
    }
}

/** One press back to today, from anywhere in the fortnight. */
@Composable
private fun TodayPill(onToday: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .height(38.dp)
            .clip(shape)
            .background(Color(0xFF131B2A))
            .then(if (focused) Modifier.border(2.dp, Gold, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onToday() }
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("اليوم", color = Gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun LeagueHeader(competition: String, round: String?) {
    Row(
        Modifier.fillMaxWidth().height(35.dp).padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(competition, color = Color(0xFFDCE5F5), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(12.dp))
        // The hairline fills from the end of the name to the page edge.
        Box(Modifier.weight(1f).height(1.dp).background(Color(0xFF1C2740)))
        Spacer(Modifier.width(12.dp))
        // The round slot keeps its place; nothing is printed when the feed has none.
        Text(
            round ?: "",
            color = Color(0xFF7E8CA6),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(140.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

@Composable
private fun EmptyDayPanel() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.width(918.dp).height(190.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0D1420))
                .border(1.dp, Color(0xFF1C2740), RoundedCornerShape(16.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(62.dp))
            Text("لا مباريات في هذا اليوم", color = Color(0xFFDCE5F5), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(12.dp))
            Text("جرّب يومًا آخر من التبويبات أعلاه", color = Color(0xFF7E8CA6), fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }
    }
}
@Composable
private fun MatchTile(m: MatchInfo, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember(m.key) { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.height(116.dp)
            .clip(shape)
            .background(if (focused) Color(0xFF1E2B4E) else Color(0xFF101724))
            .then(if (focused) Modifier.border(3.dp, Gold, shape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        // Teams row: names outward, crests inward, the centre value between them.
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    m.home.name, color = Color(0xFFE9EFFA), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(10.dp))
                TileCrest(m.home.crestUrl, 36.dp)
            }
            Box(Modifier.width(150.dp), contentAlignment = Alignment.Center) {
                if (hasScore(m)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${m.scoreHome} - ${m.scoreAway}", color = Gold, fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold, fontFamily = LatinFamily,
                            style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                        )
                        Text(hm(m.kickoff), color = Color(0xFF7E8CA6), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else if (m.isPostponed) {
                    // Where the kickoff would sit. Never a time on a called-off row.
                    Text("مؤجلة", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                } else {
                    Text(hm(m.kickoff), color = Gold, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, fontFamily = LatinFamily)
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TileCrest(m.away.crestUrl, 36.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    m.away.name, color = Color(0xFFE9EFFA), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // Meta line: channel, commentator, 26E with the transponder. All three always
        // render, so the line never reflows.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            // No unknown value and no bare dash reaches this line: a field the
            // feed does not really carry drops out and the not-yet sentence
            // takes its place.
            val channelText = com.uobidah.madridlauncher.data.channelLine(m.channelState, m.channel, null, m.isPostponed)
                .takeIf { it.isNotEmpty() }
            val commentatorText = m.commentator?.takeUnless { com.uobidah.madridlauncher.data.isUnknownValue(it) }
            Text(
                channelText ?: "لم يُعلن بعد",
                color = Color(0xFFE9EFFA), fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            MetaDot()
            Text(
                commentatorText ?: "لم يعلن المعلق بعد",
                color = if (commentatorText == null) Color(0xFF8E9BB3) else Color(0xFFB9C4D6),
                fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            )
            // The position is the channel's own, from the book: this line used to
            // print a hard-coded 26E beside any transponder, which claimed a
            // satellite for channels that are not on it.
            val position = com.uobidah.madridlauncher.data.ChannelsBook.positionLabel(m.channel)
            val transponder = com.uobidah.madridlauncher.data.ChannelsBook.transponderLabel(m.channel)
            if (position != null && transponder != null) {
                MetaDot()
                Text(
                    position.replace(".0E", "E"),
                    color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold, fontFamily = LatinFamily,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    transponder,
                    color = Color(0xFF8E9AB1), fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    fontFamily = LatinFamily,
                    style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                )
            }
        }
    }
}

private val LatinFamily = androidx.compose.ui.text.font.FontFamily.SansSerif

/** 3px dot, 10px each side. */
@Composable
private fun MetaDot() {
    Spacer(Modifier.width(10.dp))
    Box(Modifier.size(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF2C3A57)))
    Spacer(Modifier.width(10.dp))
}

/** A crest, or nothing at all: the 36px slot is kept either way. */
@Composable
private fun TileCrest(url: String?, size: androidx.compose.ui.unit.Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { com.uobidah.madridlauncher.data.RemoteImages.load(it) } }
    val image = bmp
    if (image != null) {
        androidx.compose.foundation.Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Box(Modifier.size(size))
    }
}
@Composable
private fun androidx.compose.foundation.layout.RowScope.TeamSideTile(
    crestUrl: String?,
    name: String,
    alignEnd: Boolean = false,
) {
    Row(
        Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.Start else Arrangement.End,
    ) {
        if (crestUrl != null) {
            Crest(crestUrl, 34.dp, name)
            Spacer(Modifier.width(10.dp))
        }
        Text(
            name,
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = if (alignEnd) TextAlign.Start else TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
private fun MatchDetail(m: MatchInfo) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${m.competition ?: ""}  ${day(m.kickoff)}  ${hm(m.kickoff)}", color = TextSecondary, fontSize = 24.sp)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Team(m.home.name, m.home.crestUrl, m.scorersHome, Modifier.weight(1f))
            Column(Modifier.width(260.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (hasScore(m)) ScoreRow(m, 64.sp)
                else Text(hm(m.kickoff), color = Gold, fontSize = 56.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text(stateText(m), color = if (m.status == "live") LiveRed else TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Team(m.away.name, m.away.crestUrl, m.scorersAway, Modifier.weight(1f))
        }
        Spacer(Modifier.height(28.dp))
        // Channel with its satellite frequency, commentator, referee and
        // stadium: whatever the row has, said plainly when it has nothing.
        Row(horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
            val freq = com.uobidah.madridlauncher.data.ChannelsBook.frequencyLabel(m.channel)
            Text(
                listOfNotNull(m.channel ?: "القناة غير معلنة", freq).joinToString(" \u00B7 "),
                color = Gold,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
            )
            Text("المعلق: ${m.commentator ?: "لم يُعلن المعلق بعد"}", color = TextPrimary, fontSize = 24.sp)
            Text("الحكم: ${m.referee ?: "لم يُعلن الحكم بعد"}", color = TextPrimary, fontSize = 24.sp)
        }
        if (!m.stadium.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("الملعب: ${m.stadium}", color = TextSecondary, fontSize = 20.sp)
        }
        Spacer(Modifier.height(24.dp))
        StatsBlock(m)
    }
}

/** Home score first: it sits on the home team's side (right in RTL). One light colour, thin long dash. */
@Composable
private fun ScoreRow(m: MatchInfo, size: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${m.scoreHome}", color = TextPrimary, fontSize = size, fontWeight = FontWeight.ExtraBold)
        Box(Modifier.padding(horizontal = (size.value * 0.25f).dp).width((size.value * 0.55f).dp).height(3.dp).background(TextSecondary))
        Text("${m.scoreAway}", color = TextPrimary, fontSize = size, fontWeight = FontWeight.ExtraBold)
    }
}

private fun stateText(m: MatchInfo): String = when {
    // The centre published no state and said so: the row waits, it does not
    // read as an empty cell.
    m.statusUnresolved != null || m.status.isBlank() -> "بانتظار البيانات"
    // finished first: a row that says finished never carries a minute
    m.status == "finished" -> "النهاية"
    // the centre's own unconfirmed row: no live claim, no minute
    m.scoreUnconfirmed -> "الحالة غير مؤكدة"
    else -> stateTextByStatus(m)
}

private fun stateTextByStatus(m: MatchInfo): String = when (m.status) {
    "live" -> "مباشر" + (m.minute?.let { " · $it\u2032" } ?: "")
    "finished" -> "النهاية"
    "postponed" -> "مؤجلة"
    else -> "لم تبدأ"
}

@Composable
private fun StatsBlock(m: MatchInfo) {
    var rows by remember(m.key) { mutableStateOf<List<com.uobidah.madridlauncher.data.StatRow>?>(null) }
    LaunchedEffect(m.key) { rows = com.uobidah.madridlauncher.data.StatsBook.load(m) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(NavyCard).padding(horizontal = 32.dp, vertical = 16.dp)) {
        Text("الأرقام", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        val list = rows
        if (list == null || list.isEmpty()) {
            Spacer(Modifier.height(24.dp))
            // Never a loader that never resolves: the moment the read comes
            // back empty the page says so in plain words.
            Text(
                if (list == null) "جارٍ قراءة الأرقام" else "لا توجد أرقام منشورة لهذه المباراة بعد",
                color = TextSecondary,
                fontSize = 24.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(24.dp))
        } else list.take(6).forEach { r ->
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.home, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(90.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(r.label, color = TextPrimary, fontSize = 20.sp)
                    Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
                        Box(Modifier.weight(r.homeShare.coerceIn(0.02f, 0.98f)).fillMaxSize().background(Gold))
                        Box(Modifier.weight((1f - r.homeShare).coerceIn(0.02f, 0.98f)).fillMaxSize().background(NavyBorderBar))
                    }
                }
                Text(r.away, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(90.dp))
            }
        }
    }
}

private val NavyBorderBar = androidx.compose.ui.graphics.Color(0xFF4C8DFF)

@Composable
private fun Team(name: String, crest: String?, scorers: List<Scorer>, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Crest(crest, 140.dp, name)
        Spacer(Modifier.height(10.dp))
        Text(name, color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        scorers.forEach {
            val tag = if (it.penalty) " (ض)" else if (it.ownGoal) " (ع)" else ""
            val who = com.uobidah.madridlauncher.data.PlayerNames.ar(it.name)
            Text("$who${it.minute?.let { m -> " $m'" } ?: ""}$tag", color = TextSecondary, fontSize = 20.sp, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Superseded by com.uobidah.madridlauncher.iptv.IptvScreen: a channel list read
 * from the match feed is not IPTV. Kept out of the tree's way rather than
 * deleted, so the launcher lane can drop it in its own commit.
 */
@Composable
private fun Channels(matches: List<MatchInfo>) {
    val now = Instant.now()
    val rows = remember(matches) {
        matches.filter { !it.channel.isNullOrBlank() && (it.kickoff?.isAfter(now.minusSeconds(3 * 3600)) == true) }
            .groupBy { it.channel!! }
            .map { (ch, ms) ->
                Triple(ch, ms.mapNotNull { it.commentator }.distinct(), ms.size)
            }.sortedByDescending { it.third }
    }
    if (rows.isEmpty()) { EmptyState("IPTV"); return }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text("القنوات الناقلة والمعلقون في المباريات القادمة", color = TextSecondary, fontSize = 20.sp) }
        items(rows) { (ch, comms, n) ->
            Row(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp)).background(NavyCard).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(ch, color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(420.dp), maxLines = 1)
                Text(comms.take(4).joinToString("  ·  ").ifEmpty { "لم يعلن المعلق بعد" }, color = TextPrimary, fontSize = 20.sp, maxLines = 1, modifier = Modifier.weight(1f))
                Text("$n", color = TextSecondary, fontSize = 24.sp)
            }
        }
    }
}

@Composable
private fun Crest(url: String?, size: Dp, name: String = "") {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var failed by remember(url) { mutableStateOf(url == null) }
    LaunchedEffect(url) { if (url != null) { bmp = RemoteImages.load(url); failed = bmp == null } }
    val b = bmp
    when {
        b != null -> Image(b.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Fit)
        failed -> Box(Modifier.size(size))
        else -> Box(Modifier.size(size))
    }
}


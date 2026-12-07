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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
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
val ScreenTitles = setOf(
    "كل المباريات", "IPTV", "حصن المسلم", "تلاوات المشايخ", "المصحف", "الأذكار", "تنظيف الذاكرة",
)

private val DayFmt = DateTimeFormatter.ofPattern("EEEE d/M", LatinDigitsLocale)
private val TimeFmt = DateTimeFormatter.ofPattern("HH:mm", LatinDigitsLocale)

private fun day(i: Instant) = i.atZone(CairoZone).format(DayFmt)
private fun hm(i: Instant) = i.atZone(CairoZone).format(TimeFmt)
private fun hasScore(m: MatchInfo) = m.scoreHome != null && m.scoreAway != null

@Composable
fun DrawerScreen(
    title: String,
    matches: List<MatchInfo>,
    detail: MatchInfo?,
    onOpenMatch: (MatchInfo) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // IPTV carries its own title in the content, in gold, the way the approved
    // renders do; the shared white header above it would be a second title.
    val sharedHeader = title != "IPTV" || detail != null
    Column(modifier.background(BackdropBase).padding(horizontal = 48.dp, vertical = 28.dp)) {
        if (sharedHeader) {
            Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (detail != null) "تفاصيل المباراة" else title,
                    color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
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
                    ) { Text("رجوع", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        when {
            detail != null -> com.uobidah.madridlauncher.ui.screens.MatchDetailScreen(detail)
            title == "كل المباريات" -> AllMatches(matches, onOpenMatch)
            title == "IPTV" -> com.uobidah.madridlauncher.iptv.IptvScreen(
                onBack = onBack,
                modifier = Modifier.fillMaxSize(),
            )
            else -> EmptyState(title)
        }
    }
}

@Composable
private fun EmptyState(title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("لا يوجد محتوى لهذا القسم بعد", color = Gold, fontSize = 40.sp, fontWeight = FontWeight.Bold)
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

/**
 * Every match, grouped by the day it is played: one section per Cairo day with
 * its own header, never one long undifferentiated list. Each row carries the
 * channel, the commentator and the satellite position on the row itself.
 */
@Composable
private fun AllMatches(matches: List<MatchInfo>, onOpen: (MatchInfo) -> Unit) {
    if (matches.isEmpty()) { EmptyState("كل المباريات"); return }
    val now = Instant.now()
    val sorted = remember(matches) {
        matches.filter { it.kickoff.isAfter(now.minusSeconds(3 * 3600)) }.sortedBy { it.kickoff }
            .ifEmpty { matches.sortedByDescending { it.kickoff } }
    }
    val byDay = remember(sorted) {
        sorted.take(120).groupBy { it.kickoff.atZone(CairoZone).toLocalDate() }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        byDay.forEach { (date, dayMatches) ->
            item(key = "day-$date") { DayHeader(date, dayMatches.size) }
            items(dayMatches, key = { it.key.ifEmpty { it.hashCode().toString() } }) { m ->
                MatchRow(m) { onOpen(m) }
            }
        }
    }
}

@Composable
private fun DayHeader(date: java.time.LocalDate, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${ArabicWeekdays[date.dayOfWeek.value - 1]} ${date.dayOfMonth} ${ArabicMonths[date.monthValue - 1]}",
            color = Gold,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(14.dp))
        Text("$count مباراة", color = TextSecondary, fontSize = 18.sp)
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth(0.62f).height(1.dp).background(com.uobidah.madridlauncher.ui.theme.NavyBorder))
    }
}

@Composable
private fun MatchRow(m: MatchInfo, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(NavyCard)
            .then(if (focused) Modifier.border(2.dp, Gold, RoundedCornerShape(14.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(260.dp)) {
            Text(day(m.kickoff), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(hm(m.kickoff), color = TextSecondary, fontSize = 18.sp)
        }
        // Home first: the right-hand side in RTL, same as every card.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Crest(m.home.crestUrl, 52.dp, m.home.name)
            Spacer(Modifier.width(12.dp))
            Text(m.home.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, modifier = Modifier.weight(1f))
            Box(Modifier.width(130.dp), contentAlignment = Alignment.Center) {
                if (hasScore(m)) ScoreRow(m, 28.sp) else Text("vs", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(m.away.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Crest(m.away.crestUrl, 52.dp, m.away.name)
        }
        // Channel, satellite position and commentator ride on the row itself.
        Column(Modifier.width(320.dp), horizontalAlignment = Alignment.End) {
            Text(m.competition ?: "", color = TextSecondary, fontSize = 16.sp, maxLines = 1)
            // Channel from the row, frequency and satellite from
            // channels_frequencies.json; no entry means no frequency, never a
            // made-up number.
            Text(
                listOfNotNull(
                    m.channel ?: "القناة غير معلنة",
                    com.uobidah.madridlauncher.data.ChannelsBook.frequencyLabel(m.channel),
                ).joinToString(" \u00B7 "),
                color = Gold,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                "المعلق: ${m.commentator ?: "لم يُعلن المعلق بعد"}",
                color = TextPrimary,
                fontSize = 16.sp,
                maxLines = 1,
            )
        }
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
                else Text(hm(m.kickoff), color = Gold, fontSize = 64.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(8.dp))
                Text(stateText(m), color = if (m.status == "live") LiveRed else TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            Team(m.away.name, m.away.crestUrl, m.scorersAway, Modifier.weight(1f))
        }
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Text("القناة: ${m.channel ?: "غير معلنة"}", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("المعلق: ${m.commentator ?: "غير معلن"}", color = TextPrimary, fontSize = 26.sp)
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

private fun stateText(m: MatchInfo): String = when (m.status) {
    "live" -> "مباشر" + (m.minute?.let { " · $it\u2032" } ?: "")
    "finished" -> "النهاية"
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
            Text(if (list == null) "جارٍ تحميل الأرقام" else "لا توجد أرقام لهذه المباراة بعد", color = TextSecondary, fontSize = 24.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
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
            Text("$who${it.minute?.let { m -> " $m'" } ?: ""}$tag", color = TextSecondary, fontSize = 22.sp, textAlign = TextAlign.Center)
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
        matches.filter { !it.channel.isNullOrBlank() && it.kickoff.isAfter(now.minusSeconds(3 * 3600)) }
            .groupBy { it.channel!! }
            .map { (ch, ms) ->
                Triple(ch, ms.mapNotNull { it.commentator }.distinct(), ms.size)
            }.sortedByDescending { it.third }
    }
    if (rows.isEmpty()) { EmptyState("IPTV"); return }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("القنوات الناقلة والمعلقون في المباريات القادمة", color = TextSecondary, fontSize = 22.sp) }
        items(rows) { (ch, comms, n) ->
            Row(Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(14.dp)).background(NavyCard).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(ch, color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(420.dp), maxLines = 1)
                Text(comms.take(4).joinToString("  ·  ").ifEmpty { "—" }, color = TextPrimary, fontSize = 22.sp, maxLines = 1, modifier = Modifier.weight(1f))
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
        failed -> NeutralCrest(name, size)
        else -> Box(Modifier.size(size))
    }
}

/** Explicit fallback when a team has no crest anywhere: a muted disc with the team's first letter. */
@Composable
fun NeutralCrest(name: String, size: Dp) {
    Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(NavyCardAlt), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1), color = TextSecondary, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.ExtraBold)
    }
}

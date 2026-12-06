package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
    Column(modifier.background(BackdropBase).padding(horizontal = 48.dp, vertical = 28.dp)) {
        Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (detail != null) "تفاصيل المباراة" else title,
                color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)
                    .clickable { onBack() }.padding(horizontal = 28.dp, vertical = 14.dp),
            ) { Text("رجوع", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(20.dp))
        when {
            detail != null -> MatchDetail(detail)
            title == "كل المباريات" -> AllMatches(matches, onOpenMatch)
            title == "IPTV" -> Channels(matches)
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

@Composable
private fun AllMatches(matches: List<MatchInfo>, onOpen: (MatchInfo) -> Unit) {
    if (matches.isEmpty()) { EmptyState("كل المباريات"); return }
    val now = Instant.now()
    val sorted = remember(matches) {
        matches.filter { it.kickoff.isAfter(now.minusSeconds(3 * 3600)) }.sortedBy { it.kickoff }
            .ifEmpty { matches.sortedByDescending { it.kickoff } }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(sorted.take(120)) { m -> MatchRow(m) { onOpen(m) } }
    }
}

@Composable
private fun MatchRow(m: MatchInfo, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(14.dp)).background(NavyCard)
            .clickable { onClick() }.padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(260.dp)) {
            Text(day(m.kickoff), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(hm(m.kickoff), color = TextSecondary, fontSize = 18.sp)
        }
        // Home first: the right-hand side in RTL, same as every card.
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Crest(m.home.crestUrl, 52.dp)
            Spacer(Modifier.width(12.dp))
            Text(m.home.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, modifier = Modifier.weight(1f))
            Box(Modifier.width(130.dp), contentAlignment = Alignment.Center) {
                if (hasScore(m)) ScoreRow(m, 28.sp) else Text("vs", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(m.away.name, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Crest(m.away.crestUrl, 52.dp)
        }
        Column(Modifier.width(300.dp), horizontalAlignment = Alignment.End) {
            Text(m.competition ?: "", color = TextSecondary, fontSize = 18.sp, maxLines = 1)
            Text(m.channel ?: "", color = Gold, fontSize = 18.sp, maxLines = 1)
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
                if (m.status == "live" && m.minute != null) Text("${m.minute}'", color = LiveRed, fontSize = 24.sp)
            }
            Team(m.away.name, m.away.crestUrl, m.scorersAway, Modifier.weight(1f))
        }
        Spacer(Modifier.height(32.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
            Text("القناة: ${m.channel ?: "غير معلنة"}", color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("المعلق: ${m.commentator ?: "غير معلن"}", color = TextPrimary, fontSize = 26.sp)
        }
    }
}

/** Home score first: it sits on the home team's side (right in RTL), on every screen. */
@Composable
private fun ScoreRow(m: MatchInfo, size: androidx.compose.ui.unit.TextUnit) {
    val c = if (m.status == "live") LiveRed else Gold
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${m.scoreHome}", color = c, fontSize = size, fontWeight = FontWeight.ExtraBold)
        Text(" - ", color = c, fontSize = size, fontWeight = FontWeight.ExtraBold)
        Text("${m.scoreAway}", color = c, fontSize = size, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun Team(name: String, crest: String?, scorers: List<Scorer>, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Crest(crest, 140.dp)
        Spacer(Modifier.height(10.dp))
        Text(name, color = TextPrimary, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, textAlign = TextAlign.Center)
        Spacer(Modifier.height(10.dp))
        scorers.forEach {
            val tag = if (it.penalty) " (ض)" else if (it.ownGoal) " (ع)" else ""
            Text("${it.name}${it.minute?.let { m -> " $m'" } ?: ""}$tag", color = TextSecondary, fontSize = 22.sp, textAlign = TextAlign.Center)
        }
    }
}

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
private fun Crest(url: String?, size: Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Fit)
    else Box(Modifier.size(size))
}

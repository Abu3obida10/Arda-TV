package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.H2hMeeting
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.RemoteImages
import com.uobidah.madridlauncher.data.Scorer
import com.uobidah.madridlauncher.data.StatRow
import com.uobidah.madridlauncher.data.StatsBook
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The match detail screen, built to the approved renders. Every value comes from
 * the feed; a value the feed does not carry yet renders as a designed empty state
 * with the source line underneath, never as a blank area and never as a guess.
 */
private object Detail {
    val Page = Color(0xFF080B12)
    val Card = Color(0xFF101724)
    val CardBorder = Color(0xFF1B2331)
    val Inner = Color(0xFF0C121D)
    val Hair = Color(0xFF161E2B)
    val Gold = Color(0xFFE9B84C)
    val BlueFill = Color(0xFF5C79A6)
    val Track = Color(0xFF1B2331)
    val Text = Color(0xFFF2F5FA)
    val Strong = Color(0xFFE7EDF6)
    val Secondary = Color(0xFF98A5B9)
    val Label = Color(0xFF7E8A9E)
    val Source = Color(0xFF6E7A8F)
    val Live = Color(0xFFE23B32)
    val Badge = Color(0xFF1B2438)
}

private val CairoLatin = androidx.compose.ui.text.font.FontFamily.SansSerif
private val DayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("ar-EG-u-nu-latn"))
private val TimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("ar-EG-u-nu-latn"))

private fun dayOf(i: Instant): String = DayFmt.format(i.atZone(ZoneId.of("Africa/Cairo")))
private fun timeOf(i: Instant): String = TimeFmt.format(i.atZone(ZoneId.of("Africa/Cairo")))

@Composable
fun MatchDetailScreen(m: MatchInfo, modifier: Modifier = Modifier) {
    var stats by remember(m.key) { mutableStateOf<List<StatRow>?>(null) }
    var h2h by remember(m.key) { mutableStateOf<List<H2hMeeting>?>(null) }
    LaunchedEffect(m.key) {
        stats = StatsBook.load(m)
        h2h = StatsBook.loadH2h(m)
    }
    Column(
        modifier
            .fillMaxSize()
            .background(Detail.Page)
            .verticalScroll(rememberScrollState())
            .padding(start = 30.dp, end = 30.dp, top = 20.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MatchHeader(m)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            InfoCard(m, Modifier.weight(1f))
            ScorersCard(m, Modifier.weight(1f))
        }
        StatsCard(stats)
        LineupsEmpty()
        TeamsInfoEmpty()
        H2hCard(h2h)
    }
}

@Composable
private fun MatchHeader(m: MatchInfo) {
    val live = m.status == "live"
    val finished = m.status == "finished"
    val height = if (live) 272.dp else if (finished) 221.dp else 164.dp
    Row(
        Modifier.fillMaxWidth().height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(Detail.Card)
            .border(1.dp, Detail.CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 34.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // RTL: the first child sits on the right, which is the home side.
        TeamColumn(m.home.name, m.home.crestUrl, Modifier.weight(1f))
        Column(
            Modifier.width(430.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                listOfNotNull(m.competition, m.status.let { null }).joinToString(" · "),
                color = Detail.Secondary, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            if (m.scoreHome != null && m.scoreAway != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${m.scoreHome}", color = Detail.Text, fontSize = 74.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin)
                    Box(
                        Modifier.padding(horizontal = 22.dp).width(40.dp).height(4.dp)
                            .clip(RoundedCornerShape(2.dp)).background(Color(0xFF2A3446)),
                    )
                    Text("${m.scoreAway}", color = Detail.Text, fontSize = 74.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin)
                }
            } else {
                Text(timeOf(m.kickoff), color = Detail.Gold, fontSize = 74.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin)
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (live) {
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Live)
                            .padding(start = 14.dp, end = 14.dp, top = 3.dp, bottom = 4.dp),
                    ) { Text("مباشر", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold) }
                    m.minute?.let {
                        Spacer(Modifier.width(10.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Badge)
                                .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 3.dp),
                        ) { Text("$it\u2032", color = Detail.Gold, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin) }
                    }
                } else {
                    Text(
                        if (finished) "انتهت" else "لم تبدأ",
                        color = Detail.Text, fontSize = 66.sp, fontWeight = FontWeight.ExtraBold,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(dayOf(m.kickoff), color = Detail.Secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        }
        TeamColumn(m.away.name, m.away.crestUrl, Modifier.weight(1f))
    }
}

@Composable
private fun TeamColumn(name: String, crest: String?, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RemoteCrest(crest, name, 80.dp)
        Spacer(Modifier.width(16.dp))
        Text(
            name, color = Detail.Text, fontSize = 38.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RemoteCrest(url: String?, name: String, size: androidx.compose.ui.unit.Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val image = bmp
    if (image != null) {
        androidx.compose.foundation.Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(name.take(1), color = Detail.Secondary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** One card with the design's header, and a source line under the body. */
@Composable
private fun DetailCard(
    title: String,
    source: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScopeAlias.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Detail.Card)
                .border(1.dp, Detail.CardBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 22.dp, vertical = 14.dp),
        ) {
            Text(title, color = Detail.Gold, fontSize = 23.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            Spacer(Modifier.height(8.dp))
            content(ColumnScopeAlias)
        }
        if (source != null) SourceNote(source)
    }
}

/** Marker object so the card body lambda reads as a plain Column scope. */
private object ColumnScopeAlias

@Composable
private fun SourceNote(text: String) {
    Text(
        text, color = Detail.Source, fontSize = 15.sp, fontWeight = FontWeight.Medium,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center,
    )
}

@Composable
private fun InfoCard(m: MatchInfo, modifier: Modifier = Modifier) {
    DetailCard("معلومات المباراة", "المصدر: التغذية", modifier) {
        InfoRow("القناة", m.channel, "لم تعلن القناة بعد")
        InfoRow("المعلق", m.commentator, "لم يعلن المعلق بعد")
        InfoRow("الملعب", stadiumOf(m), "لم يعلن الملعب بعد")
        InfoRow("الحكم", refereeOf(m), "لم يعلن الحكم بعد", last = true)
    }
}

@Composable
private fun InfoRow(label: String, value: String?, empty: String, last: Boolean = false) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Detail.Label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(160.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                value ?: empty,
                color = if (value != null) Detail.Strong else Detail.Secondary,
                fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
    }
}

@Composable
private fun ScorersCard(m: MatchInfo, modifier: Modifier = Modifier) {
    val all: List<Scorer> = m.scorersHome + m.scorersAway
    DetailCard(
        "مسجلو المباراة",
        "مسجلو هذه المباراة فقط. التغطية لا تشمل أرقامًا موسمية، فلا يوجد ترتيب هدافين بعد.",
        modifier,
    ) {
        if (all.isEmpty()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 120.dp), contentAlignment = Alignment.Center) {
                Text("لم يسجل أحد بعد", color = Detail.Secondary, fontSize = 21.sp)
            }
        } else {
            all.take(6).forEach { scorer ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 92.dp)
                        .clip(RoundedCornerShape(14.dp)).background(Detail.Inner)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RemotePhoto(scorer.photo, scorer.name, 72.dp)
                    Spacer(Modifier.width(18.dp))
                    Text(scorer.name, color = Detail.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    scorer.minute?.let {
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Badge)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Text("هدف $it\u2032", color = Detail.Gold, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun RemotePhoto(url: String?, name: String, size: androidx.compose.ui.unit.Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val image = bmp
    Box(
        Modifier.size(size).clip(CircleShape).background(Detail.Badge),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            androidx.compose.foundation.Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        } else {
            // The fallback is the player's initial, never the words "no image".
            Text(name.take(1), color = Detail.Secondary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatsCard(rows: List<StatRow>?) {
    DetailCard("أرقام الفريقين", "المصدر: التغذية", Modifier) {
        when {
            rows == null -> EmptyLine("جارٍ تحميل الأرقام")
            rows.isEmpty() -> EmptyLine("لا توجد أرقام لهذه المباراة بعد")
            else -> {
                val core = rows.filter { it.core }
                val extra = rows.filterNot { it.core }
                core.forEach { StatLine(it) }
                if (extra.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("أرقام إضافية", color = Detail.Secondary, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
                    Spacer(Modifier.height(4.dp))
                    extra.forEach { StatLine(it) }
                }
            }
        }
    }
}

@Composable
private fun StatLine(row: StatRow) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.home, color = Detail.Gold, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin, modifier = Modifier.width(90.dp))
            Text(row.label, color = Detail.Secondary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text(row.away, color = Color(0xFF6FA0DA), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin, modifier = Modifier.width(90.dp), textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(5.dp))
        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Detail.Track)) {
            Box(Modifier.weight(row.homeShare.coerceIn(0.02f, 0.98f)).fillMaxSize().background(Detail.Gold))
            Box(Modifier.weight((1f - row.homeShare).coerceIn(0.02f, 0.98f)).fillMaxSize().background(Detail.BlueFill))
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
    }
}

@Composable
private fun EmptyLine(text: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = 90.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Detail.Secondary, fontSize = 21.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun LineupsEmpty() {
    DetailCard("التشكيلة والبدلاء", "المصدر: التغذية", Modifier) {
        EmptyLine("لم تعلن التشكيلة بعد — تُعلن عادة قبل انطلاق المباراة بساعة")
    }
}

@Composable
private fun TeamsInfoEmpty() {
    DetailCard("معلومات الفريقين", "المصدر: التغذية", Modifier) {
        EmptyLine("بيانات الفريقين (المدرب، القائمة، القيمة السوقية، آخر 5 نتائج) لسه مش في التغذية")
    }
}

@Composable
private fun H2hCard(meetings: List<H2hMeeting>?) {
    DetailCard(
        if (meetings == null || meetings.size <= 6) "آخر 6 مواجهات" else "المواجهات المباشرة",
        "المصدر: التغذية",
        Modifier,
    ) {
        when {
            meetings == null -> EmptyLine("جارٍ تحميل المواجهات")
            meetings.isEmpty() -> EmptyLine("لا توجد مواجهات سابقة في التغذية")
            else -> meetings.take(6).forEach { meet ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        meet.dateUtc?.take(10) ?: "—",
                        color = Detail.Secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        fontFamily = CairoLatin, modifier = Modifier.width(120.dp),
                    )
                    Text(
                        meet.competition ?: "", color = Detail.Label, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(220.dp),
                    )
                    Text(
                        "${meet.home ?: "—"}  ${meet.homeGoals ?: "-"} — ${meet.awayGoals ?: "-"}  ${meet.away ?: "—"}",
                        color = Detail.Strong, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
            }
        }
    }
}

// The feed carries these two names; the accessors keep the screen free of key names.
private fun stadiumOf(m: MatchInfo): String? = m.stadium
private fun refereeOf(m: MatchInfo): String? = m.referee

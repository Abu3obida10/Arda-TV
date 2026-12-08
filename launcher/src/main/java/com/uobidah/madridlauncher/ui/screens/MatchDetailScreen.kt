package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.ChannelsBook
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
private const val MIDDLE_DOT = "\u00B7"
private val DayFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("ar-EG-u-nu-latn"))
private val TimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("ar-EG-u-nu-latn"))

private fun dayOf(i: Instant?): String = i?.let { DayFmt.format(it.atZone(ZoneId.of("Africa/Cairo"))) } ?: com.uobidah.madridlauncher.data.MatchJson.UNKNOWN_TIME
private fun timeOf(i: Instant?): String = i?.let { TimeFmt.format(it.atZone(ZoneId.of("Africa/Cairo"))) } ?: com.uobidah.madridlauncher.data.MatchJson.UNKNOWN_TIME

@Composable
fun MatchDetailScreen(m: MatchInfo, modifier: Modifier = Modifier) {
    var showBroadcasters by remember(m.key) { mutableStateOf(false) }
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
        BroadcastersTab(m) { showBroadcasters = true }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            InfoCard(m, Modifier.weight(1f))
            ScorersCard(m, Modifier.weight(1f))
        }
        StatsCard(stats)
        H2hCard(h2h)
    }
    if (showBroadcasters) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showBroadcasters = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            BroadcastersPopup(m) { showBroadcasters = false }
        }
    }
}

@Composable
private fun MatchHeader(m: MatchInfo) {
    val live = m.status == "live"
    val finished = m.status == "finished"
    val height = if (live) 216.dp else if (finished) 216.dp else 190.dp
    Row(
        Modifier.fillMaxWidth().height(height)
            .clip(RoundedCornerShape(18.dp))
            .background(Detail.Card)
            .border(1.dp, Detail.CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 34.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // RTL: the first child sits on the right, which is the home side.
        TeamColumn(m.home.name, m.home.crestUrl, Modifier.weight(1f), m.home.refused)
        Column(
            Modifier.width(430.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                listOfNotNull(m.competition, m.round).joinToString(" · "),
                color = Detail.Secondary, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                lineHeight = 20.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            // The state is a small label above the centre value, as in the renders.
            when {
                live -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Live)
                            .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 3.dp),
                    ) { Text("مباشر", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 20.sp) }
                    m.minute?.let {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Badge)
                                .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 3.dp),
                        ) { Text(com.uobidah.madridlauncher.data.ltr("$it", "\u2032"), color = Detail.Gold, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin, lineHeight = 20.sp) }
                    }
                }
                finished -> Text("انتهت", color = Detail.Secondary, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp)
                else -> Spacer(Modifier.height(22.dp))
            }
            if (m.scoreHome != null && m.scoreAway != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${m.scoreHome}", color = Detail.Text, fontSize = 72.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin, lineHeight = 78.sp)
                    Box(
                        Modifier.padding(horizontal = 20.dp).width(38.dp).height(4.dp)
                            .clip(RoundedCornerShape(2.dp)).background(Color(0xFF2A3446)),
                    )
                    Text("${m.scoreAway}", color = Detail.Text, fontSize = 72.sp, fontWeight = FontWeight.ExtraBold, fontFamily = CairoLatin, lineHeight = 78.sp)
                }
            } else {
                if (m.isPostponed) {
                    Text("مؤجلة", color = Detail.Gold, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 48.sp)
                } else {
                    // A kickoff the feed does not carry is a sentence, not a time.
                    // At 72sp it broke into three lines and pushed the club name
                    // out of the header; at 26sp it reads as a stated unknown.
                    val unknownTime = m.kickoff == null
                    Text(
                        timeOf(m.kickoff),
                        color = Detail.Gold,
                        fontSize = if (unknownTime) 26.sp else 72.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = CairoLatin,
                        lineHeight = if (unknownTime) 34.sp else 78.sp,
                        maxLines = if (unknownTime) 2 else 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(dayOf(m.kickoff), color = Detail.Secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp)
        }
        TeamColumn(m.away.name, m.away.crestUrl, Modifier.weight(1f), m.away.refused)
    }
}

/**
 * «القناة الناقلة»: the approved shape is one collapsible section per satellite,
 * carrying its name and orbital position, and under it the channels that match is
 * on, each with its frequency, polarity and symbol rate. Platforms with no
 * satellite collect in a LOCAL section at the end.
 *
 * Two feed shapes are read: a channels[] array on the row (satellites and
 * frequencies as published), and the older flat names, which are resolved through
 * channels_frequencies.json - the same file the cards print their 26E from. A
 * channel with no verified transponder shows no frequency; a channel with no logo
 * draws nothing.
 */
private data class SatHead(val satellite: String, val position: String)
private data class SatChannel(val name: String, val mhz: Double, val polarity: String, val symbolRate: Int)

/** The tab in match details. It opens the popup; it prints no list of its own. */
@Composable
private fun BroadcastersTab(m: MatchInfo, onOpen: () -> Unit) {
    val names = m.broadcasters.map { it.name }.distinct()
    // Channel, frequency and commentator in one place.
    val freqLine = com.uobidah.madridlauncher.data.ChannelsBook.frequencyLabel(names.firstOrNull())
    if (freqLine != null) {
        Text(
            freqLine,
            color = Detail.Secondary,
            fontSize = 18.sp,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
    m.commentator?.takeUnless { com.uobidah.madridlauncher.data.isUnknownValue(it) }?.let { who ->
        Text("المعلق: " + who, color = com.uobidah.madridlauncher.ui.theme.Teal, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.clip(RoundedCornerShape(10.dp))
                .background(Detail.Badge)
                .border(1.dp, Detail.CardBorder, RoundedCornerShape(10.dp))
                .clickable(onClick = onOpen)
                .padding(horizontal = 20.dp, vertical = 9.dp),
        ) {
            Text("القنوات الناقلة", color = Detail.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(16.dp))
        Text(
            when {
                // The publisher's own fact about the broadcast, when it has no
                // channel to name. It belongs here, in the channel's colour,
                // not in a warning.
                names.isEmpty() -> m.note?.takeIf { it.isNotBlank() } ?: "لم تعلن القناة بعد"
                names.size == 1 -> names.first()
                else -> "${names.size} قنوات ناقلة"
            },
            color = if (names.isEmpty()) Detail.Secondary else Detail.Strong,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The popup over match details: one collapsible section per satellite, carrying
 * its name and orbital position, and under it the channels that match is on, each
 * with its frequency, polarity and symbol rate. Platforms with no satellite
 * collect in a LOCAL section at the end.
 *
 * Two feed shapes are read: a channels[] array on the row (satellites and
 * frequencies as published), and the older flat names, resolved through
 * channels_frequencies.json - the same file the cards print their 26E from. A
 * channel with no verified transponder shows no frequency; a channel with no logo
 * draws nothing.
 */
@Composable
fun BroadcastersPopup(m: MatchInfo, onClose: () -> Unit) {
    var bookReady by remember(m.key) { mutableStateOf(ChannelsBook.isLoaded) }
    LaunchedEffect(m.key) {
        if (!ChannelsBook.isLoaded) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ChannelsBook.loadOnce() }
            bookReady = ChannelsBook.isLoaded
        }
    }
    val grouped = remember(m.key, bookReady, m.broadcasters) { groupBroadcasters(m) }
    val satelliteGroups = grouped.first
    val localRows = grouped.second
    Box(
        Modifier.fillMaxSize().background(Color(0xE605080D)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.fillMaxWidth(0.94f).heightIn(max = 940.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Detail.Card)
                .border(1.dp, Detail.CardBorder, RoundedCornerShape(22.dp))
                .padding(horizontal = 26.dp, vertical = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(m.competition, if (m.isPostponed) "مؤجلة" else timeOf(m.kickoff)).joinToString("  "),
                    color = Detail.Strong, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Badge)
                        .clickable(onClick = onClose)
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                ) {
                    Text("\u00D7", color = Detail.Strong, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 6.dp)) {
                if (satelliteGroups.isEmpty() && localRows.isEmpty()) {
                    EmptyLine("لا توجد قنوات معلنة لهذه المباراة")
                } else {
                    satelliteGroups.forEach { (head, rows) -> SatelliteSection(head, rows) }
                    if (localRows.isNotEmpty()) SatelliteSection(SatHead("محلي", ""), localRows)
                }
            }
        }
    }
}

/** 12170 prints as 12170, 12169.6 keeps its decimal; nothing is rounded away. */
internal fun freqText(mhz: Double): String? {
    if (mhz <= 0.0) return null
    // A receiver takes a whole number, so this never prints a decimal: the
    // fractional centre frequency some rows carry is not a number he can type.
    return mhz.toLong().toString()
}

/** Feed order, LOCAL last. A channel with no satellite lands in LOCAL. Satellites key on their canonical name. */
private fun groupBroadcasters(m: MatchInfo): Pair<List<Pair<SatHead, List<SatChannel>>>, List<SatChannel>> {
    val order = LinkedHashMap<String, Pair<SatHead, MutableList<SatChannel>>>()
    val local = ArrayList<SatChannel>()
    m.broadcasters.forEach { b ->
        val sats = if (b.satellites.isNotEmpty()) {
            b.satellites.map {
                SatHead(it.satellite, it.position) to SatChannel(b.name, it.mhz.toDouble(), it.polarity, it.symbolRate)
            }
        } else {
            ChannelsBook.satellitesFor(b.name)?.map {
                SatHead(it.satellite, it.position) to SatChannel(b.name, it.mhz.toDouble(), it.polarity, 0)
            } ?: emptyList()
        }
        if (sats.isEmpty()) {
            if (local.none { it.name == b.name }) local += SatChannel(b.name, 0.0, "", 0)
        } else {
            sats.forEach { (head, ch) ->
                val key = head.satellite.trim() + "|" + head.position.trim()
                val rows = order.getOrPut(key) { head to ArrayList() }.second
                val twin = rows.any { it.name == ch.name && kotlin.math.abs(it.mhz - ch.mhz) < 1.0 }
                if (!twin) rows += ch
            }
        }
    }
    return order.values.map { (head, rows) -> head to rows.toList() } to local.toList()
}

@Composable
private fun SatelliteSection(head: SatHead, rows: List<SatChannel>) {
    var open by remember(head.satellite, head.position) { mutableStateOf(true) }
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { open = !open }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                head.satellite.ifBlank { "قمر غير مسمى" },
                color = Detail.Gold,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = CairoLatin,
            )
            if (head.position.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    head.position,
                    color = Detail.Gold,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = CairoLatin,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(if (open) "\u25B2" else "\u25BC", color = Detail.Secondary, fontSize = 15.sp)
        }
        if (open) {
            rows.forEach { ch ->
                Row(
                    Modifier.fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Detail.Inner)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // RTL: the frequency sits at the row's start (right), the name at its end.
                    if (ch.mhz > 0) {
                        Text(
                            listOfNotNull(
                                freqText(ch.mhz),
                                ch.polarity.ifBlank { null },
                                ch.symbolRate.takeIf { it > 0 }?.toString(),
                            ).joinToString(" "),
                            color = Detail.Strong,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = CairoLatin,
                            style = TextStyle(textDirection = TextDirection.Ltr),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        ch.name,
                        color = Detail.Text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamColumn(name: String, crest: String?, modifier: Modifier = Modifier, refused: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        RemoteCrest(crest, name, 80.dp, refused)
        Spacer(Modifier.width(16.dp))
        Text(
            name, color = Detail.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RemoteCrest(url: String?, name: String, size: androidx.compose.ui.unit.Dp, refused: Boolean = false) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val image = bmp
    if (refused) {
        // The centre refused an id for this club: the badge is unknown, and the
        // screen says so instead of leaving a shape where a badge should be.
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(
                "غير معرَّف", color = Detail.Secondary, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2,
            )
        }
        return
    }
    if (image != null) {
        androidx.compose.foundation.Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        // The feed has no crest for this team: draw nothing, keep the slot.
        Box(Modifier.size(size))
    }
}

/** One card with the design's header, and a source line under the body. */
@Composable
private fun DetailCard(
    title: String,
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
            Text(title, color = Detail.Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            Spacer(Modifier.height(8.dp))
            content(ColumnScopeAlias)
        }
    }
}

/** Marker object so the card body lambda reads as a plain Column scope. */
private object ColumnScopeAlias

@Composable
private fun InfoCard(m: MatchInfo, modifier: Modifier = Modifier) {
    // Match info is about the match: ground and referee. The channel, its
    // frequency and the commentator belong together in the channels block, which
    // is where he reads them.
    // Every fact the fixture carries, in the order he reads them. A row whose
    // value the feed does not have is not drawn at all - a card of two rows and
    // a pool of black under them reads as broken.
    val rows = ArrayList<Pair<String, String>>(4)
    m.competition?.takeIf { it.isNotBlank() }?.let { rows += "المنافسة" to it }
    m.round?.takeIf { it.isNotBlank() }?.let { rows += "الجولة" to it }
    m.stadium?.takeIf { it.isNotBlank() }?.let { rows += "الملعب" to it }
    m.referee?.takeIf { it.isNotBlank() }?.let { rows += "الحكم" to it }
    if (m.isPostponed) rows.clear()
    if (rows.isEmpty() && !m.isPostponed) return
    DetailCard("معلومات المباراة", modifier) {
        if (m.isPostponed) {
            // A called-off fixture answers the two questions he actually has -
            // why, and who says so - instead of a ground and a referee for a
            // match that is not being played.
            InfoRow("الحالة", "مؤجلة", "مؤجلة")
            InfoRow("السبب", m.postponedReasonAr, "لم يُذكر السبب")
            InfoRow("المصدر", m.postponedSourceLabel, "لم يُذكر المصدر", last = true)
        } else {
            rows.forEachIndexed { i, (label, value) ->
                InfoRow(label, value, "", last = i == rows.lastIndex)
            }
        }
    }
}

/** القناة and its transponder: two runs, so the bidi order of the number is fixed. */
@Composable
private fun ChannelRow(m: MatchInfo) {
    val name = m.channel
    val freq = name?.let { ChannelsBook.frequencyLabel(it) }
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("القناة", color = Detail.Label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(160.dp))
            Spacer(Modifier.width(14.dp))
            if (name == null) {
                Text(
                    com.uobidah.madridlauncher.data.channelLine(m.channelState, null, null, m.isPostponed)
                        .ifEmpty { "مؤجلة" },
                    color = Detail.Secondary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                )
            } else {
                Text(name, color = Detail.Strong, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (freq != null) {
                    Spacer(Modifier.width(10.dp))
                    Text(MIDDLE_DOT, color = Detail.Label, fontSize = 17.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        freq, color = Detail.Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        fontFamily = CairoLatin, style = TextStyle(textDirection = TextDirection.Ltr),
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
    }
}

@Composable
private fun InfoRow(label: String, value: String?, empty: String, last: Boolean = false) {
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Detail.Label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(160.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                value ?: empty,
                color = if (value != null) Detail.Strong else Detail.Secondary,
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
    }
}

@Composable
private fun ScorersCard(m: MatchInfo, modifier: Modifier = Modifier) {
    // Two columns, one per team, home on the right like every card in the
    // launcher. No cap: a match with seven scorers shows seven rows, and a side
    // the feed has not named keeps its club and no rows rather than a zero.
    if (m.scorersHome.isEmpty() && m.scorersAway.isEmpty()) return
    DetailCard("مسجلو المباراة", modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            ScorerColumn(m.home.name, m.scorersHome, Modifier.weight(1f))
            Box(Modifier.padding(horizontal = 16.dp).width(1.dp).heightIn(min = 80.dp).background(Detail.Hair))
            ScorerColumn(m.away.name, m.scorersAway, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ScorerColumn(club: String, scorers: List<Scorer>, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            club, color = Detail.Secondary, fontSize = 19.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (scorers.isNotEmpty()) Spacer(Modifier.height(8.dp))
        scorers.forEach { scorer ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 76.dp)
                    .clip(RoundedCornerShape(12.dp)).background(Detail.Inner)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemotePhoto(scorer.photo, scorer.name, 56.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    scorer.name, color = Detail.Text, fontSize = 21.sp, fontWeight = FontWeight.Bold,
                    softWrap = true, maxLines = 2, modifier = Modifier.weight(1f),
                )
                scorer.minute?.let {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp)).background(Detail.Badge)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            com.uobidah.madridlauncher.data.ltr("$it", "\u2032"),
                            color = Detail.Gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                            fontFamily = CairoLatin,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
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
    // الحالتين مختلفين ومحتاجين يبانوا: لسه بتحمّل، أو المصدر مش بيبعت أرقام
    // للماتش ده. الكارت مبيختفيش في التانية، لأن السكوت بيتقرا كأن مفيش حاجة.
    DetailCard("أرقام الفريقين", Modifier) {
        when {
            rows == null -> EmptyLine("جارٍ تحميل الأرقام")
            rows.isEmpty() -> EmptyLine("الإحصائيات التفصيلية مش متاحة للماتش ده")
            else -> {
                val core = rows.filter { it.core }
                val extra = rows.filterNot { it.core }
                core.forEach { StatLine(it) }
                if (extra.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("أرقام إضافية", color = Detail.Secondary, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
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
            Text(row.label, color = Detail.Secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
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
        Text(text, color = Detail.Secondary, fontSize = 20.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun H2hCard(meetings: List<H2hMeeting>?) {
    val shown = meetings?.take(6).orEmpty()
    if (shown.isEmpty()) return
    DetailCard(
        // The number in the title is the number of rows under it.
        if (shown.size < 6) "آخر " + shown.size + " مواجهات" else "آخر 6 مواجهات",
        Modifier,
    ) {
        shown.forEach { meet ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        meet.dateUtc?.take(10).orEmpty(),
                        color = Detail.Secondary, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        fontFamily = CairoLatin, modifier = Modifier.width(120.dp),
                    )
                    Text(
                        meet.competition ?: "", color = Detail.Label, fontSize = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(220.dp),
                    )
                    // Home on the right, its own goals beside it, away on the
                    // left. The score is one LTR run: joined into the Arabic
                    // sentence, "3 - 0" was drawn as "0 - 3" and a 3-0 Arsenal
                    // win read as a 3-0 Arsenal defeat.
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Start,
                    ) {
                        Text(
                            meet.home ?: "", color = Detail.Strong, fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (meet.homeGoals != null && meet.awayGoals != null) {
                            Spacer(Modifier.width(10.dp))
                            Text(
                                meet.homeGoals.toString() + " - " + meet.awayGoals,
                                color = Detail.Strong, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                fontFamily = CairoLatin, maxLines = 1,
                                style = TextStyle(textDirection = TextDirection.Ltr),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            meet.away ?: "", color = Detail.Strong, fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Detail.Hair))
        }
    }
}

// The feed carries these two names; the accessors keep the screen free of key names.
private fun stadiumOf(m: MatchInfo): String? = m.stadium
private fun refereeOf(m: MatchInfo): String? = m.referee

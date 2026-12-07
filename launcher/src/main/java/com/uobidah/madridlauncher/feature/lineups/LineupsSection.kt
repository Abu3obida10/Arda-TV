package com.uobidah.madridlauncher.feature.lineups

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * التشكيلات, from the feed's `expected_lineups.json`.
 *
 * The feed's own rule is kept here: a side with a published XI is drawn where the
 * source placed it (`x`/`y`), a side without one is not filled in, and a fixture
 * with no XI at all shows the feed's own sentence - «التشكيل لم يُنشر بعد» - in
 * place of a pitch. A predicted XI says «متوقع» on its face; a confirmed one does
 * not. Nothing is derived from position codes and no player is invented.
 */
data class LineupPlayer(
    val nameAr: String?,
    val positionAr: String?,
    val number: Int?,
    val x: Float?,
    val y: Float?,
)

data class LineupSide(
    val teamNameAr: String?,
    val formation: String?,
    /** The side's own state from the feed: "predicted", "confirmed", or absent. */
    val status: String?,
    val statusLabelAr: String?,
    val hasPositions: Boolean,
    val starters: List<LineupPlayer>,
    val bench: List<LineupPlayer>,
)

data class LineupFixture(
    val matchKey: String,
    /** ISO-8601 kickoff as the feed writes it, so rows can sit nearest-first. */
    val kickoffUtc: String?,
    val competitionAr: String?,
    val homeNameAr: String,
    val awayNameAr: String,
    val state: String,
    val reasonAr: String?,
    val home: LineupSide?,
    val away: LineupSide?,
) {
    val hasLineup: Boolean
        get() = (home?.starters?.isNotEmpty() == true) || (away?.starters?.isNotEmpty() == true)

    /**
     * Only a side the feed itself calls confirmed may read as official. A
     * fixture whose sides are both "confirmed" is the only case that does; the
     * fixture's own `state` is not enough, because "both" means both sides
     * published an XI, not that either one is final.
     */
    val predicted: Boolean
        get() = !(home?.status == "confirmed" && away?.status == "confirmed")
}

object LineupsRepository {
    const val ASSET = "expected_lineups.json"

    fun fromAssets(context: Context): List<LineupFixture> =
        context.assets.open(ASSET).use { parse(it.reader(Charsets.UTF_8).readText()) }

    fun parse(raw: String): List<LineupFixture> {
        val top = JSONObject(raw)
        val arr = top.optJSONArray("fixtures") ?: return emptyList()
        val out = ArrayList<LineupFixture>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val home = o.optString("home_name_ar").trim()
            val away = o.optString("away_name_ar").trim()
            if (home.isEmpty() || away.isEmpty()) continue
            out.add(
                LineupFixture(
                    matchKey = o.optString("match_key"),
                    kickoffUtc = o.optString("kickoff_utc").takeIf { it.isNotBlank() && it != "null" },
                    competitionAr = o.optString("competition_ar").takeIf { it.isNotBlank() && it != "null" },
                    homeNameAr = home,
                    awayNameAr = away,
                    state = o.optString("state"),
                    reasonAr = o.optString("reason_ar").takeIf { it.isNotBlank() && it != "null" },
                    home = side(o.optJSONObject("home")),
                    away = side(o.optJSONObject("away")),
                ),
            )
        }
        // The fixtures that have a lineup come first: a list that opens on what
        // exists is a list he can use.
        // A confirmed XI first, then a predicted one, and inside each the match
        // that kicks off soonest: this screen is opened before a match he is
        // waiting for, so nearest beats alphabetical. The kickoff strings are
        // all the feed's own ISO-8601 shape, so comparing them as text is the
        // same order as comparing them as times.
        return out.sortedWith(
            compareBy(
                { !it.hasLineup },
                { it.predicted },
                { it.kickoffUtc ?: "9999" },
                { it.homeNameAr },
            ),
        )
    }

    private fun side(o: JSONObject?): LineupSide? {
        if (o == null) return null
        return LineupSide(
            teamNameAr = o.optString("team_name_ar").takeIf { it.isNotBlank() && it != "null" },
            formation = o.optString("formation").takeIf { it.isNotBlank() && it != "null" },
            status = o.optString("status").takeIf { it.isNotBlank() && it != "null" },
            statusLabelAr = o.optString("status_label_ar").takeIf { it.isNotBlank() && it != "null" },
            hasPositions = o.optBoolean("has_field_positions", false),
            starters = players(o.optJSONArray("starters")),
            bench = players(o.optJSONArray("bench")),
        )
    }

    private fun players(arr: org.json.JSONArray?): List<LineupPlayer> {
        if (arr == null) return emptyList()
        val out = ArrayList<LineupPlayer>(arr.length())
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            out.add(
                LineupPlayer(
                    nameAr = p.optString("n").takeIf { it.isNotBlank() && it != "null" },
                    positionAr = p.optString("pos").takeIf { it.isNotBlank() && it != "null" },
                    number = if (p.has("num") && !p.isNull("num")) p.optInt("num") else null,
                    x = if (p.has("x") && !p.isNull("x")) p.optDouble("x").toFloat() else null,
                    y = if (p.has("y") && !p.isNull("y")) p.optDouble("y").toFloat() else null,
                ),
            )
        }
        return out
    }
}

@Composable
fun LineupsSection(
    onExit: () -> Unit,
    load: (suspend () -> List<LineupFixture>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<LineupFixture>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<LineupFixture?>(null) }

    LaunchedEffect(Unit) {
        val loader = load ?: { LineupsRepository.fromAssets(context) }
        runCatching { withContext(Dispatchers.IO) { loader() } }
            .onSuccess { all = it }
            .onFailure { error = it.message ?: it::class.java.simpleName }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                open?.let { it.homeNameAr + " × " + it.awayNameAr } ?: "التشكيلات",
                color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
            )
            Spacer(Modifier.width(18.dp))
            Text(
                if (open == null) all?.count { it.hasLineup }?.toString()?.plus(" تشكيل") ?: "" else "",
                color = TextSecondary, fontSize = 22.sp,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(62.dp).clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)
                    .clickable { if (open == null) onExit() else open = null }.padding(horizontal = 26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (open == null) "رجوع" else "كل المباريات",
                    color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        val list = all
        val current = open
        when {
            error != null -> CenterLine("تعذّر قراءة التشكيلات: " + error)
            list == null -> CenterLine("جارٍ التحميل")
            list.isEmpty() -> CenterLine("ملف التشكيلات رجع فاضي")
            current != null && !current.hasLineup -> CenterLine(
                // The feed's own sentence, printed as it stands.
                current.reasonAr ?: "التشكيل لم يُنشر بعد",
            )
            current != null -> Pitch(current)
            else -> FixtureGrid(list) { open = it }
        }
    }
}

@Composable
private fun FixtureGrid(list: List<LineupFixture>, onOpen: (LineupFixture) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                row.forEach { f ->
                    Column(
                        Modifier.weight(1f).height(128.dp).clip(RoundedCornerShape(14.dp))
                            .background(NavyCard).border(1.dp, NavyCardAlt, RoundedCornerShape(14.dp))
                            .clickable { onOpen(f) }.padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            f.homeNameAr + " × " + f.awayNameAr, color = TextPrimary, fontSize = 24.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            f.competitionAr ?: "", color = TextSecondary, fontSize = 16.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                !f.hasLineup -> f.reasonAr ?: "التشكيل لم يُنشر بعد"
                                f.predicted -> "تشكيل متوقع"
                                else -> "تشكيل رسمي"
                            },
                            color = if (f.hasLineup) Gold else TextSecondary, fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

/** The two elevens on the panel's own pitch, each side in its own half. */
@Composable
private fun Pitch(f: LineupFixture) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SideHeader(f.home, f.predicted, Alignment.Start, Modifier.weight(1f))
            Box(
                Modifier.width(160.dp).height(40.dp).clip(RoundedCornerShape(10.dp))
                    .background(NavyCardAlt),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    // The side's own label when the feed gives one, so the screen
                    // says what the source says; otherwise the flag above.
                    f.home?.statusLabelAr ?: f.away?.statusLabelAr
                        ?: if (f.predicted) "متوقع" else "مؤكد",
                    color = Gold, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                )
            }
            SideHeader(f.away, f.predicted, Alignment.End, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp))
                .background(NavyCard).border(1.dp, NavyCardAlt, RoundedCornerShape(16.dp)),
        ) {
            val w = maxWidth
            val h = maxHeight
            // The lines of the pitch, in the app's own palette: no green anywhere.
            Canvas(Modifier.fillMaxSize()) {
                val line = Color(0xFF1C2740)
                val stroke = Stroke(width = 3f)
                drawRect(color = line, style = stroke)
                drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3f)
                drawCircle(line, radius = size.height / 8, center = Offset(size.width / 2, size.height / 2), style = stroke)
                drawRect(
                    color = line, style = stroke,
                    topLeft = Offset(size.width / 2 - size.width / 8, 0f),
                    size = androidx.compose.ui.geometry.Size(size.width / 4, size.height / 10),
                )
                drawRect(
                    color = line, style = stroke,
                    topLeft = Offset(size.width / 2 - size.width / 8, size.height * 0.9f),
                    size = androidx.compose.ui.geometry.Size(size.width / 4, size.height / 10),
                )
            }
            f.home?.let { side ->
                // Home in the lower half, attacking up: the feed's y runs from
                // its own goal line, so it is mapped into that half.
                Players(side, w.value, h.value, ownHalfBottom = true)
            }
            f.away?.let { side ->
                Players(side, w.value, h.value, ownHalfBottom = false)
            }
        }
    }
}

@Composable
private fun SideHeader(
    side: LineupSide?,
    predicted: Boolean,
    align: Alignment.Horizontal,
    modifier: Modifier,
) {
    Column(modifier, horizontalAlignment = align) {
        Text(
            side?.teamNameAr ?: "", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        side?.formation?.let {
            Text(it, color = TextSecondary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private const val CHIP_W = 168f
private const val CHIP_H = 26f

private fun playersWithPositions(side: LineupSide): List<LineupPlayer> =
    side.starters.filter { it.x != null && it.y != null }

@Composable
private fun androidx.compose.foundation.layout.BoxWithConstraintsScope.Players(
    side: LineupSide,
    widthDp: Float,
    heightDp: Float,
    ownHalfBottom: Boolean,
) {
    val placed = playersWithPositions(side)
    val unplaced = side.starters - placed.toSet()
    placed.forEach { p ->
        val x = p.x ?: return@forEach
        val y = p.y ?: return@forEach
        // y runs from the side's own goal line: 0 is its own end. Home defends
        // the bottom, so its own goal line is 100% and its furthest man stops at
        // the halfway line; the away side is the mirror of that. These two were
        // the other way round, which put every keeper on the centre spot and
        // every forward on its own goal line.
        val fy = if (ownHalfBottom) 100f - (y / 2f) else y / 2f
        val left = (x / 100f * widthDp - CHIP_W / 2f).coerceIn(4f, widthDp - CHIP_W - 4f)
        val top = (fy / 100f * heightDp - CHIP_H / 2f).coerceIn(2f, heightDp - CHIP_H - 2f)
        PlayerChip(p, Modifier.offset(x = left.dp, y = top.dp))
    }
    // A side whose source gave no coordinates still has eleven names: they run
    // as a column in its half rather than vanishing from the screen.
    unplaced.forEachIndexed { i, p ->
        val top = if (ownHalfBottom) heightDp * 0.55f + i * 24f else 6f + i * 24f
        val left = if (ownHalfBottom) 8f else widthDp - CHIP_W - 8f
        PlayerChip(p, Modifier.offset(x = left.dp, y = top.dp))
    }
}

@Composable
private fun PlayerChip(p: LineupPlayer, modifier: Modifier) {
    Row(
        // 168dp, not 120: a twelve-letter Arabic name was being cut to "بارينش لي…"
        // at the old width. The chip carries the pitch colour so a line of the
        // pitch never strikes through a name.
        modifier.width(CHIP_W.dp).height(CHIP_H.dp).clip(RoundedCornerShape(6.dp))
            .background(NavyCard),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        p.number?.let {
            Box(
                Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(NavyDeep),
                contentAlignment = Alignment.Center,
            ) { Text(it.toString(), color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(4.dp))
        }
        Text(
            p.nameAr ?: "", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CenterLine(text: String) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 28.sp, textAlign = TextAlign.Center)
    }
}

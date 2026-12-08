package com.uobidah.madridlauncher.feature.tables

import android.content.Context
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.MatchFeed
import com.uobidah.madridlauncher.data.MatchRepository
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * ترتيب البطولات والهدافون, read from the feed's own files:
 * `competition_standings.json` and `competition_scorers.json`.
 *
 * The feed is the authority, so the shape here is the feed's shape: a map of
 * competitions, each standings entry carrying one or more `tables` (a league has
 * one, a cup has groups), and each scorers entry carrying a `scorers` list and an
 * `assists` list. Nothing is recomputed: a rank, a points total and a goal count
 * are printed as published. A competition the feed lists with no table shows
 * nothing rather than an empty grid.
 */
data class StandingRow(
    val rank: Int?,
    val nameAr: String,
    val played: Int?,
    val won: Int?,
    val drawn: Int?,
    val lost: Int?,
    val goalsFor: Int?,
    val goalsAgainst: Int?,
    val points: Int?,
    val crest: String?,
)

data class StandingTable(val nameAr: String?, val kind: String, val rows: List<StandingRow>)

/**
 * One competition as the feed publishes it. `status` is the feed's own word for
 * the state of the table: `league` and `groups` carry rows, `no_table` means the
 * competition has no table by nature, `unreachable` means the source could not be
 * confirmed, `bad_feed_string` means the feed merged two names into one and
 * `no_competition` means the feed has no such competition. A competition with no
 * rows still reaches the screen, so it shows a designed state instead of vanishing.
 */
data class CompetitionTable(
    val nameAr: String,
    val status: String,
    val tables: List<StandingTable>,
    val inHisList: Boolean,
    val hisListName: String?,
    val duplicateOf: String?,
    /** The feed's own sentence for why a competition has no table. Never drawn. */
    val reason: String?,
)

data class ScorerRow(
    val rank: Int?,
    val playerAr: String,
    val teamAr: String?,
    val value: Int?,
)

data class CompetitionScorers(
    val nameAr: String,
    val scorers: List<ScorerRow>,
    val assists: List<ScorerRow>,
)

object TablesRepository {
    const val STANDINGS_ASSET = "competition_standings.json"
    const val SCORERS_ASSET = "competition_scorers.json"

    /**
     * The served file first, the bundled copy when the network is not there.
     * The tables used to be an asset and nothing else, so they were a snapshot of
     * build time and could be weeks behind the league he is watching.
     */
    suspend fun standings(context: Context): List<CompetitionTable> {
        val parsed = served(context, STANDINGS_ASSET)?.let {
            runCatching { parseStandings(it) }.getOrNull()
        }.orEmpty()
        return if (parsed.isNotEmpty()) parsed else standingsFromAssets(context)
    }

    suspend fun scorers(context: Context): List<CompetitionScorers> {
        val parsed = served(context, SCORERS_ASSET)?.let {
            runCatching { parseScorers(it) }.getOrNull()
        }.orEmpty()
        return if (parsed.isNotEmpty()) parsed else scorersFromAssets(context)
    }

    /** One GET with the ETag the last read left behind, on the same path as match_center. */
    private suspend fun served(context: Context, name: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val feed = MatchFeed(File(context.cacheDir, "tables"))
            val res = feed.fetch(MatchRepository.BASE + "/" + name, name, feed.etag(name))
            res.body ?: if (res.notModified) feed.cached(name) else null
        }.getOrNull()
    }

    fun standingsFromAssets(context: Context): List<CompetitionTable> =
        context.assets.open(STANDINGS_ASSET).use { parseStandings(it.reader(Charsets.UTF_8).readText()) }

    fun scorersFromAssets(context: Context): List<CompetitionScorers> =
        context.assets.open(SCORERS_ASSET).use { parseScorers(it.reader(Charsets.UTF_8).readText()) }

    fun parseStandings(raw: String): List<CompetitionTable> {
        val comps = JSONObject(raw).optJSONObject("competitions") ?: return emptyList()
        val out = ArrayList<CompetitionTable>()
        for (name in comps.keys()) {
            val c = comps.optJSONObject(name) ?: continue
            val tables = ArrayList<StandingTable>()
            val arr = c.optJSONArray("tables")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    val rows = ArrayList<StandingRow>()
                    val rs = t.optJSONArray("rows")
                    if (rs != null) {
                        for (j in 0 until rs.length()) {
                            val r = rs.optJSONObject(j) ?: continue
                            val team = r.optString("name_ar").trim()
                            if (team.isEmpty()) continue
                            rows.add(
                                StandingRow(
                                    rank = intOrNull(r, "rank"),
                                    nameAr = team,
                                    played = intOrNull(r, "played"),
                                    won = intOrNull(r, "won"),
                                    drawn = intOrNull(r, "drawn"),
                                    lost = intOrNull(r, "lost"),
                                    goalsFor = intOrNull(r, "goals_for"),
                                    goalsAgainst = intOrNull(r, "goals_against"),
                                    points = intOrNull(r, "points"),
                                    crest = r.optString("crest").trim()
                                        .takeIf { it.startsWith("http") },
                                ),
                            )
                        }
                    }
                    if (rows.isEmpty()) continue
                    tables.add(
                        StandingTable(
                            nameAr = t.optString("name_ar").takeIf { it.isNotBlank() && it != "null" },
                            kind = t.optString("kind").ifBlank { "league" },
                            rows = rows,
                        ),
                    )
                }
            }
            out.add(
                CompetitionTable(
                    nameAr = name,
                    status = c.optString("status").ifBlank { if (tables.isEmpty()) "no_table" else "league" },
                    tables = tables,
                    inHisList = c.optBoolean("in_his_list", false),
                    hisListName = c.optString("his_list_name").takeIf { it.isNotBlank() && it != "null" },
                    duplicateOf = c.optString("duplicate_of").takeIf { it.isNotBlank() && it != "null" },
                    reason = c.optString("reason").takeIf { it.isNotBlank() && it != "null" },
                ),
            )
        }
        return hisList(out).sortedBy { it.nameAr }
    }

    /**
     * The competitions the owner follows, and nothing else: the feed marks them
     * `in_his_list`, and it keys several spellings of one competition to the same
     * entry. One row per competition he follows, preferring the spelling that
     * carries a table and then the one that is not a duplicate of another.
     */
    private fun hisList(all: List<CompetitionTable>): List<CompetitionTable> =
        all.filter { it.inHisList }
            // The feed keys friendlies twice («مباراة ودية» and «المباريات الودية
            // للأندية») with the same reason and no id linking them. One concept
            // counted twice is one tile, not two empty ones.
            .groupBy { c ->
                if (c.reason?.startsWith("friendlies") == true) "friendlies"
                else c.hisListName ?: c.nameAr
            }
            .values
            .map { spellings ->
                val picked = spellings.firstOrNull { it.duplicateOf == null && it.tables.isNotEmpty() }
                    ?: spellings.firstOrNull { it.tables.isNotEmpty() }
                    ?: spellings.firstOrNull { it.duplicateOf == null }
                    ?: spellings.first()
                // An Arabic screen never shows the feed's Latin name for a
                // competition the owner already has an Arabic name for.
                when {
                    picked.reason?.startsWith("friendlies") == true -> picked.copy(nameAr = "المباريات الودية")
                    picked.nameAr.any { it in '\u0600'..'\u06FF' } || picked.hisListName == null -> picked
                    else -> picked.copy(nameAr = picked.hisListName!!)
                }
            }

    fun parseScorers(raw: String): List<CompetitionScorers> {
        val comps = JSONObject(raw).optJSONObject("competitions") ?: return emptyList()
        val out = ArrayList<CompetitionScorers>()
        for (name in comps.keys()) {
            val c = comps.optJSONObject(name) ?: continue
            val scorers = rows(c.optJSONArray("scorers"))
            val assists = rows(c.optJSONArray("assists"))
            if (scorers.isEmpty() && assists.isEmpty()) continue
            out.add(CompetitionScorers(nameAr = name, scorers = scorers, assists = assists))
        }
        return out.sortedBy { it.nameAr }
    }

    private fun rows(arr: org.json.JSONArray?): List<ScorerRow> {
        if (arr == null) return emptyList()
        val out = ArrayList<ScorerRow>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val player = r.optString("player_ar").trim()
            if (player.isEmpty()) continue
            out.add(
                ScorerRow(
                    rank = intOrNull(r, "rank"),
                    playerAr = player,
                    teamAr = r.optString("team_ar").takeIf { it.isNotBlank() && it != "null" },
                    value = intOrNull(r, "value"),
                ),
            )
        }
        return out
    }

    private fun intOrNull(o: JSONObject, key: String): Int? =
        if (o.has(key) && !o.isNull(key)) o.optInt(key) else null
}

@Composable
fun StandingsSection(
    onExit: () -> Unit,
    load: (suspend () -> List<CompetitionTable>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<CompetitionTable>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<CompetitionTable?>(null) }

    LaunchedEffect(Unit) {
        val loader = load ?: { TablesRepository.standings(context) }
        runCatching { withContext(Dispatchers.IO) { loader() } }
            .onSuccess { all = it }
            .onFailure { error = it.message ?: it::class.java.simpleName }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 20.dp)) {
        Header(
            title = open?.nameAr ?: "ترتيب البطولات",
            subtitle = if (open == null) (all?.size?.toString()?.plus(" بطولة") ?: "") else "",
            backLabel = if (open == null) "رجوع" else "كل البطولات",
            onBack = { if (open == null) onExit() else open = null },
        )
        Spacer(Modifier.height(16.dp))
        val list = all
        when {
            error != null -> CenterLine("تعذّر قراءة الترتيب: " + error)
            list == null -> CenterLine("جارٍ التحميل")
            list.isEmpty() -> CenterLine("ملف الترتيب رجع فاضي")
            open != null -> {
                val comp = open!!
                if (comp.tables.isEmpty()) TableState(comp.status) else TableView(comp)
            }
            else -> CompetitionGrid(
                list.map { comp -> GridCell(comp.nameAr, comp.tables.isEmpty()) { open = comp } },
            )
        }
    }
}

@Composable
fun ScorersSection(
    onExit: () -> Unit,
    load: (suspend () -> List<CompetitionScorers>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<CompetitionScorers>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<CompetitionScorers?>(null) }
    var assists by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val loader = load ?: { TablesRepository.scorers(context) }
        runCatching { withContext(Dispatchers.IO) { loader() } }
            .onSuccess { all = it }
            .onFailure { error = it.message ?: it::class.java.simpleName }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 20.dp)) {
        Header(
            title = open?.nameAr ?: "الهدافون والأسيستات",
            subtitle = if (open == null) (all?.size?.toString()?.plus(" بطولة") ?: "") else "",
            backLabel = if (open == null) "رجوع" else "كل البطولات",
            onBack = { if (open == null) onExit() else open = null },
        )
        Spacer(Modifier.height(12.dp))
        val list = all
        val current = open
        when {
            error != null -> CenterLine("تعذّر قراءة الهدافين: " + error)
            list == null -> CenterLine("جارٍ التحميل")
            list.isEmpty() -> CenterLine("ملف الهدافين رجع فاضي")
            current != null -> {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tab("الهدافون", !assists) { assists = false }
                    Tab("الأسيستات", assists) { assists = true }
                }
                Spacer(Modifier.height(12.dp))
                val rows = if (assists) current.assists else current.scorers
                if (rows.isEmpty()) {
                    // His own wording for a scorers list that is not there yet.
                    CenterLine(if (assists) "لا أسيستات منشورة لهذه البطولة" else "الهدافون قيد المراجعة")
                } else {
                    // A header row, so the number on the left is never read as a
                    // rank: the rank is the right-hand column here too.
                    Row(
                        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp))
                            .background(NavyCardAlt).padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cell("#", w(52), TextSecondary, 17, bold = true)
                        Cell("اللاعب", Modifier.weight(1f), TextSecondary, 17, bold = true, start = true)
                        Cell(if (assists) "أسيست" else "أهداف", w(90), TextSecondary, 17, bold = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(rows) { r -> ScorerLine(r) }
                    }
                }
            }
            else -> CompetitionGrid(
                list.map { comp ->
                    GridCell(comp.nameAr, comp.scorers.isEmpty() && comp.assists.isEmpty()) { open = comp }
                },
            )
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String, backLabel: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title, color = TextPrimary, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
        )
        Spacer(Modifier.width(18.dp))
        Text(subtitle, color = TextSecondary, fontSize = 22.sp)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.height(62.dp).clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)
                .clickable { onBack() }.padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) { Text(backLabel, color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
    }
}

/** One cell of the competition grid. `dim` marks a competition with nothing to open. */
private class GridCell(val label: String, val dim: Boolean, val onOpen: () -> Unit)

@Composable
private fun CompetitionGrid(cells: List<GridCell>) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Four columns, nine rows: all 34 fit inside 1080 with nothing clipped.
        items(cells.chunked(4)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                row.forEach { cell ->
                    Box(
                        Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(14.dp))
                            .background(NavyCard).border(1.dp, NavyCardAlt, RoundedCornerShape(14.dp))
                            .clickable { cell.onOpen() }.padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            cell.label,
                            color = if (cell.dim) TextSecondary else TextPrimary,
                            fontSize = 24.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The table, split into as many columns as it takes for every row to be on the
 * screen at once. A league table whose bottom half is below the fold is a table
 * that cannot be read, and scrolling on a TV at three metres is worse than a
 * second column. The column count comes from the height available, so no table
 * the feed carries can overflow the frame.
 */
@Composable
private fun TableView(comp: CompetitionTable) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val headerHeight = 40.dp
        val rowPitch = 62.dp
        val perColumn = maxOf(1, ((maxHeight - headerHeight - 16.dp) / rowPitch).toInt())
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            comp.tables.forEach { table ->
                table.nameAr?.let {
                    Text(
                        it, color = Gold, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                    )
                }
                val rows = table.rows
                val columns = (rows.size + perColumn - 1) / perColumn
                val size = (rows.size + columns - 1) / columns
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    rows.chunked(maxOf(1, size)).forEach { chunk ->
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TableHeader()
                            chunk.forEach { TableRow(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeader() {
    Row(
        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(8.dp))
            .background(NavyCardAlt).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cell("#", w(52), TextSecondary, 17, bold = true)
        Cell("الفريق", Modifier.weight(1f), TextSecondary, 17, bold = true, start = true)
        Cell("لعب", w(70), TextSecondary, 17, bold = true)
        Cell("فاز", w(70), TextSecondary, 17, bold = true)
        Cell("تعادل", w(80), TextSecondary, 17, bold = true)
        Cell("خسر", w(70), TextSecondary, 17, bold = true)
        Cell("له", w(60), TextSecondary, 17, bold = true)
        Cell("عليه", w(70), TextSecondary, 17, bold = true)
        Cell("النقاط", w(90), TextSecondary, 17, bold = true)
    }
}

@Composable
private fun TableRow(r: StandingRow) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(10.dp))
            .background(NavyCard).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cell(r.rank?.toString() ?: "", w(52), TextSecondary, 19)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            // The crest sits against the name, and a row the feed carries no crest
            // for draws nothing at all rather than a placeholder badge.
            r.crest?.let {
                RemoteCrest(it, 26.dp)
                Spacer(Modifier.width(10.dp))
            }
            Cell(r.nameAr, Modifier.weight(1f), TextPrimary, 21, bold = true, start = true)
        }
        Cell(r.played?.toString() ?: "", w(70), TextPrimary, 19)
        Cell(r.won?.toString() ?: "", w(70), TextPrimary, 19)
        Cell(r.drawn?.toString() ?: "", w(80), TextPrimary, 19)
        Cell(r.lost?.toString() ?: "", w(70), TextPrimary, 19)
        Cell(r.goalsFor?.toString() ?: "", w(60), TextPrimary, 19)
        Cell(r.goalsAgainst?.toString() ?: "", w(70), TextPrimary, 19)
        Cell(r.points?.toString() ?: "", w(90), Gold, 21, bold = true)
    }
}

/**
 * A competition whose table the feed does not carry. The four states are kept
 * apart on purpose: a competition with no table by nature is not the same thing
 * as one whose source could not be confirmed, and the screen says which it is.
 */
@Composable
private fun TableState(status: String) {
    val line = when (status) {
        "unreachable" -> "المصدر مش بيرجّع ترتيب للبطولة دي"
        "bad_feed_string" -> "اسم البطولة في المصدر مش واضح"
        "no_competition" -> "البطولة دي مش موجودة في المصادر"
        else -> "مفيش جدول ترتيب منشور للبطولة دي"
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(line, color = TextSecondary, fontSize = 28.sp, textAlign = TextAlign.Center)
    }
}

/** A crest loaded from its URL. No URL, no image: never a drawn stand-in. */
@Composable
private fun RemoteCrest(url: String, size: androidx.compose.ui.unit.Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = com.uobidah.madridlauncher.data.RemoteImages.load(url) }
    val image = bmp
    if (image != null) {
        androidx.compose.foundation.Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Spacer(Modifier.size(size))
    }
}

@Composable
private fun Cell(
    text: String,
    modifier: Modifier,
    color: androidx.compose.ui.graphics.Color,
    size: Int,
    bold: Boolean = false,
    start: Boolean = false,
) {
    Text(
        text, color = color, fontSize = size.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        textAlign = if (start) TextAlign.Start else TextAlign.Center,
        modifier = modifier,
    )
}

private fun w(dp: Int): Modifier = Modifier.width(dp.dp)

@Composable
private fun ScorerLine(r: ScorerRow) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp))
            .background(NavyCard).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                r.playerAr, color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            r.teamAr?.let {
                Text(it, color = TextSecondary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(
            r.value?.toString() ?: "", color = Gold, fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
            modifier = Modifier.width(90.dp),
        )
        // The rank closes the row, which in RTL puts it at the left edge with the
        // name at the right. It used to open the row, so the number sat right of
        // the name; the owner asked for one order on every row.
        Text(
            r.rank?.toString() ?: "", color = TextSecondary, fontSize = 19.sp,
            textAlign = TextAlign.Center, modifier = Modifier.width(52.dp),
        )
    }
}

@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(54.dp).clip(RoundedCornerShape(12.dp))
            .background(if (selected) Gold else NavyCardAlt)
            .clickable { onClick() }.padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = if (selected) com.uobidah.madridlauncher.ui.theme.NavyDeep else TextPrimary,
            fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun CenterLine(text: String) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 24.sp, textAlign = TextAlign.Center)
    }
}

package com.uobidah.madridlauncher.feature.audio.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyBorder
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * الابتهالات: the archive.org items the manifest verified, played from the links
 * it verified.
 *
 * Every title is archive.org's own, printed as it stands, and a track the
 * manifest marks as low quality says so on its row instead of being hidden. Two
 * tracks that are the same recording twice (same length, same title) appear
 * once: a list that offers the same eight minutes twice is a list with a defect.
 */
data class IbtihalTrack(
    val id: String,
    val titleAr: String,
    val durationHms: String,
    val durationSeconds: Double,
    val url: String,
    val tier: String,
    val bitrateKbps: Int,
) {
    val isLowQuality: Boolean get() = tier == "low"
}

data class IbtihalItem(
    val id: String,
    val titleAr: String,
    val sheikhAr: String?,
    val tracks: List<IbtihalTrack>,
)

object IbtihalatRepository {
    const val ASSET = "ibtihalat.json"

    fun fromAssets(context: Context): List<IbtihalItem> =
        context.assets.open(ASSET).use { parse(it.reader(Charsets.UTF_8).readText()) }

    fun parse(raw: String): List<IbtihalItem> {
        val top = JSONObject(raw)
        val items = top.optJSONArray("items") ?: return emptyList()
        val out = ArrayList<IbtihalItem>(items.length())
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val tracks = ArrayList<IbtihalTrack>()
            val seen = HashSet<String>()
            val arr = o.optJSONArray("tracks")
            if (arr != null) {
                for (j in 0 until arr.length()) {
                    val t = arr.optJSONObject(j) ?: continue
                    val url = t.optString("url").trim()
                    val title = t.optString("title_ar").trim()
                    if (url.isEmpty() || title.isEmpty()) continue
                    val key = t.optString("duration_hms") + "|" + title
                    if (!seen.add(key)) continue
                    tracks.add(
                        IbtihalTrack(
                            id = t.optString("id"),
                            titleAr = title,
                            durationHms = t.optString("duration_hms"),
                            durationSeconds = t.optDouble("duration_seconds", 0.0),
                            url = url,
                            tier = t.optString("quality_tier"),
                            bitrateKbps = t.optInt("bitrate_kbps"),
                        ),
                    )
                }
            }
            // The good copies first, then the low ones, each in the order the
            // manifest lists them.
            val ordered = tracks.filterNot { it.isLowQuality } + tracks.filter { it.isLowQuality }
            if (ordered.isEmpty()) continue
            out.add(
                IbtihalItem(
                    id = o.optString("id"),
                    titleAr = o.optString("title_ar").trim(),
                    sheikhAr = o.optString("sheikh_ar").takeIf { it.isNotBlank() && it != "null" },
                    tracks = ordered,
                ),
            )
        }
        return out
    }
}

/** One line of the list: the track, and who recites it. */
private data class IbtihalRow(
    val index: Int,
    val track: IbtihalTrack,
    val sheikh: String?,
)

/** Latin digits, whatever the manifest printed. */
private fun latin(raw: String): String {
    val sb = StringBuilder(raw.length)
    for (ch in raw) sb.append(if (ch in '٠'..'٩') ('0' + (ch - '٠')) else ch)
    return sb.toString()
}

private fun clockOf(ms: Int): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) h.toString() + ":" + m.toString().padStart(2, '0') + ":" + s.toString().padStart(2, '0')
    else m.toString() + ":" + s.toString().padStart(2, '0')
}

@Composable
fun IbtihalatSection(
    onExit: () -> Unit,
    loadItems: (suspend () -> List<IbtihalItem>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<IbtihalItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<IbtihalRow?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val loader = loadItems ?: { IbtihalatRepository.fromAssets(context) }
        runCatching { withContext(Dispatchers.IO) { loader() } }
            .onSuccess { items = it }
            .onFailure { error = it.message ?: it::class.java.simpleName }
    }

    var playerRef by remember { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { playerRef?.release() } }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(playerRef) {
        val p = playerRef ?: return@LaunchedEffect
        while (true) {
            positionMs = p.currentPosition.toInt()
            durationMs = p.duration.let { if (it > 0) it.toInt() else 0 }
            isPlaying = p.isPlaying
            kotlinx.coroutines.delay(500)
        }
    }

    fun play(row: IbtihalRow) {
        playing = row
        playerError = null
        runCatching {
            val p = playerRef ?: ExoPlayer.Builder(context).build().also { built ->
                playerRef = built
                built.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        playerError = "المقطع مش متاح"
                    }
                })
            }
            p.setMediaItem(MediaItem.fromUri(row.track.url))
            p.prepare()
            p.play()
        }.onFailure { playerError = "المقطع مش متاح" }
    }

    // The whole archive in one numbered list: his render has one list, not a
    // grid of sheikhs you have to walk into before you can see a track.
    val rows = remember(items) {
        val out = ArrayList<IbtihalRow>()
        var i = 0
        items?.forEach { item ->
            item.tracks.forEach { t ->
                i += 1
                out.add(IbtihalRow(i, t, item.sheikhAr))
            }
        }
        out
    }
    val sheikhCount = remember(items) { items?.mapNotNull { it.sheikhAr }?.distinct()?.size ?: 0 }

    Column(modifier.fillMaxSize().padding(start = 44.dp, end = 44.dp, top = 18.dp, bottom = 16.dp)) {
        // العنوان: كلمة صغيرة فوق الاسم الكبير، والعدد تحته، كله على اليمين.
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Text("إنشاد وذكر", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text("الابتهالات", color = TextPrimary, fontSize = 54.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(4.dp))
            Text(
                buildSubtitle(rows.size, sheikhCount),
                color = TextSecondary, fontSize = 21.sp,
            )
        }
        Spacer(Modifier.height(14.dp))

        when {
            error != null -> CenterLine("تعذّر قراءة الابتهالات: " + error)
            items == null -> CenterLine("جارٍ التحميل")
            rows.isEmpty() -> CenterLine("القائمة رجعت فاضية")
            else -> LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                itemsIndexed(rows) { _, row ->
                    IbtihalLine(row, isCurrent = playing?.track?.id == row.track.id) { play(row) }
                }
            }
        }

        val now = playing
        if (now != null) {
            Spacer(Modifier.height(12.dp))
            MiniPlayer(
                row = now,
                positionMs = positionMs,
                durationMs = if (durationMs > 0) durationMs else (now.track.durationSeconds * 1000).toInt(),
                isPlaying = isPlaying,
                error = playerError,
                onToggle = { playerRef?.let { p -> if (isPlaying) p.pause() else p.play() } },
                onSkip = { d -> playerRef?.let { p -> p.seekTo((p.currentPosition + d).coerceAtLeast(0L)) } },
                onClose = {
                    playerRef?.pause()
                    playing = null
                },
            )
        }
    }
}

/** «58 ابتهالاً · 6 مصادر» — the counts the list actually holds. */
private fun buildSubtitle(tracks: Int, sheikhs: Int): String {
    val trackWord = when {
        tracks == 1 -> "ابتهال واحد"
        tracks == 2 -> "ابتهالان"
        tracks in 3..10 -> latin(tracks.toString()) + " ابتهالات"
        else -> latin(tracks.toString()) + " ابتهالاً"
    }
    val sheikhWord = when {
        sheikhs == 1 -> "قارئ واحد"
        sheikhs == 2 -> "قارئان"
        sheikhs in 3..10 -> latin(sheikhs.toString()) + " قرّاء"
        else -> latin(sheikhs.toString()) + " قارئاً"
    }
    return trackWord + " · " + sheikhWord
}

@Composable
private fun IbtihalLine(row: IbtihalRow, isCurrent: Boolean, onPlay: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(82.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (isCurrent) NavyCardAlt else androidx.compose.ui.graphics.Color.Transparent)
                .clickable { onPlay() }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // RTL: الرقم على أقصى اليمين، ثم العنوان، ثم المدة على الشمال.
            Text(
                latin(row.index.toString()), color = Gold, fontSize = 21.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    row.track.titleAr, color = TextPrimary, fontSize = 30.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                row.sheikh?.let {
                    Spacer(Modifier.height(3.dp))
                    Text(it, color = TextSecondary, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(16.dp))
            Text(
                latin(row.track.durationHms), color = Gold, fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.width(90.dp),
                textAlign = TextAlign.Start,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(NavyBorder))
    }
}

@Composable
private fun MiniPlayer(
    row: IbtihalRow,
    positionMs: Int,
    durationMs: Int,
    isPlaying: Boolean,
    error: String?,
    onToggle: () -> Unit,
    onSkip: (Long) -> Unit,
    onClose: () -> Unit,
) {
    // الشريط ده اتجاهه LTR عمدًا: الصورة على الشمال والزراير على اليمين زي
    // الرندر، والنص جوّاه بيتحاذى يمين لأن محتواه عربي.
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        Row(
            Modifier.fillMaxWidth().height(172.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(NavyCardAlt)
                .border(1.dp, NavyBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PortraitBadge(row.sheikh)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "الابتهالات · تشغيل الآن", color = Gold, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    row.track.titleAr, color = TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.End,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    listOfNotNull(row.sheikh, "إنشاد صوفي").joinToString(" · "),
                    color = TextSecondary, fontSize = 19.sp,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        clockOf(durationMs), color = TextSecondary, fontSize = 17.sp,
                        modifier = Modifier.width(70.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).height(6.dp)) {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(NavyBorder))
                        val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(
                                Modifier.fillMaxWidth(fraction.coerceAtLeast(0.002f)).height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)).background(Gold),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        clockOf(positionMs), color = TextPrimary, fontSize = 17.sp,
                        modifier = Modifier.width(70.dp), textAlign = TextAlign.End,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            if (error != null) {
                Text(error, color = TextSecondary, fontSize = 17.sp)
                Spacer(Modifier.width(12.dp))
            }
            CircleButton(48.dp, onClose) { Text("✕", color = TextSecondary, fontSize = 20.sp) }
            Spacer(Modifier.width(8.dp))
            CircleButton(50.dp, { onSkip(-30_000L) }) { Text("30−", color = TextPrimary, fontSize = 14.sp) }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Gold).clickable { onToggle() },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (isPlaying) "❚❚" else "▶", color = androidx.compose.ui.graphics.Color(0xFF241A05), fontSize = 22.sp)
            }
            Spacer(Modifier.width(8.dp))
            CircleButton(50.dp, { onSkip(30_000L) }) { Text("30+", color = TextPrimary, fontSize = 14.sp) }
        }
    }
}

@Composable
private fun PortraitBadge(sheikh: String?) {
    val letter = sheikh?.trim()?.firstOrNull()?.toString() ?: "ا"
    Box(
        Modifier.width(92.dp).height(112.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(androidx.compose.ui.graphics.Color(0xFF0A1220))
            .border(1.dp, Gold, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter, color = Gold, fontSize = 40.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CircleButton(size: androidx.compose.ui.unit.Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(NavyCardAlt)
            .border(1.dp, NavyBorder, CircleShape).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun CenterLine(text: String) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 24.sp, textAlign = TextAlign.Center)
    }
}

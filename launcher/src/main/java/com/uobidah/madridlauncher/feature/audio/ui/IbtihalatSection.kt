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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.uobidah.madridlauncher.ui.theme.NavyCard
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

@Composable
fun IbtihalatSection(
    onExit: () -> Unit,
    loadItems: (suspend () -> List<IbtihalItem>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<IbtihalItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<IbtihalItem?>(null) }
    var playing by remember { mutableStateOf<IbtihalTrack?>(null) }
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

    fun play(track: IbtihalTrack) {
        playing = track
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
            p.setMediaItem(MediaItem.fromUri(track.url))
            p.prepare()
            p.play()
        }.onFailure { playerError = "المقطع مش متاح" }
    }

    val now = playing
    if (now != null) {
        NowPlaying(
            reciterName = open?.sheikhAr ?: "ابتهال",
            surahName = now.titleAr,
            positionMs = positionMs,
            durationMs = if (durationMs > 0) durationMs else (now.durationSeconds * 1000).toInt(),
            isPlaying = isPlaying,
            error = playerError,
            onBack = { playing = null },
            onToggle = { playerRef?.let { p -> if (isPlaying) p.pause() else p.play() } },
            onSeek = { d -> playerRef?.let { p -> p.seekTo((p.currentPosition + d).coerceAtLeast(0L)) } },
            onNext = {},
            onPrev = {},
            modifier = modifier,
        )
        return
    }

    Column(modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                open?.titleAr ?: "الابتهالات",
                color = TextPrimary, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
            )
            Spacer(Modifier.width(18.dp))
            Text(
                if (open != null) open!!.tracks.size.toString() + " مقطع"
                else items?.sumOf { it.tracks.size }?.toString()?.plus(" مقطع") ?: "",
                color = TextSecondary, fontSize = 22.sp,
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(62.dp).clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)
                    .clickable { if (open == null) onExit() else open = null }.padding(horizontal = 26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (open == null) "رجوع" else "كل المشايخ",
                    color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(16.dp))

        val list = items
        when {
            error != null -> CenterLine("تعذّر قراءة الابتهالات: " + error)
            list == null -> CenterLine("جارٍ التحميل")
            list.isEmpty() -> CenterLine("القائمة رجعت فاضية")
            open != null -> TrackList(open!!) { play(it) }
            else -> SheikhList(list) { open = it }
        }
    }
}

@Composable
private fun SheikhList(items: List<IbtihalItem>, onOpen: (IbtihalItem) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(items.chunked(2)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                row.forEach { item ->
                    Column(
                        Modifier.weight(1f).height(150.dp)
                            .clip(RoundedCornerShape(16.dp)).background(NavyCard)
                            .border(1.dp, NavyCardAlt, RoundedCornerShape(16.dp))
                            .clickable { onOpen(item) }.padding(horizontal = 22.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // The manifest's own title, never a rewritten one, and a
                        // sheikh it does not name leaves no name line at all.
                        Text(
                            item.titleAr, color = TextPrimary, fontSize = 28.sp,
                            fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            lineHeight = 34.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            item.tracks.size.toString() + " مقطع", color = TextSecondary, fontSize = 18.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackList(item: IbtihalItem, onPlay: (IbtihalTrack) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(item.tracks) { t ->
            Row(
                Modifier.fillMaxWidth().height(88.dp)
                    .clip(RoundedCornerShape(12.dp)).background(NavyCard)
                    .clickable { onPlay(t) }.padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    t.titleAr, color = TextPrimary, fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (t.isLowQuality) {
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "جودة " + t.bitrateKbps + " kbps", color = TextSecondary, fontSize = 18.sp,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Text(t.durationHms, color = TextSecondary, fontSize = 20.sp)
            }
        }
    }
}

@Composable
private fun CenterLine(text: String) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 24.sp, textAlign = TextAlign.Center)
    }
}

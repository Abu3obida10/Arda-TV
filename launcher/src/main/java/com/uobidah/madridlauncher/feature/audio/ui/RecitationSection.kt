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
import androidx.compose.foundation.layout.heightIn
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
import com.uobidah.madridlauncher.data.ltr
import com.uobidah.madridlauncher.feature.audio.data.RecitersRepository
import com.uobidah.madridlauncher.feature.audio.data.RecitersRepository.Reciter
import com.uobidah.madridlauncher.feature.deen.data.AssetManagerDeenAssets
import com.uobidah.madridlauncher.feature.deen.data.QuranRepository
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * التلاوات: the reciters mp3quran returns, the surahs each one actually has, and
 * a player that streams them.
 *
 * Everything here comes from the feed: the count is the number of reciters in
 * the response, the surahs are the reciter's own surah_list, and a reciter with
 * 31 surahs says 31. Nothing is padded and nothing is invented. Sized for the
 * panel, not for a phone: the grid fills the screen, the names are read from
 * three metres away, and the player is a screen of its own.
 */
@Composable
fun RecitationSection(
    onExit: () -> Unit,
    /** The default is the list shipped in the APK; a caller may hand in another. */
    loadReciters: (suspend () -> List<Reciter>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var reciters by remember { mutableStateOf<List<Reciter>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Reciter?>(null) }
    var playing by remember { mutableStateOf<Pair<Reciter, Int>?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    // A surah whose file the server does not have: the row says so, and nothing
    // else on the screen turns into an error page.
    var failed by remember { mutableStateOf<Set<Int>>(emptySet()) }

    LaunchedEffect(Unit) {
        if (reciters != null) return@LaunchedEffect
        // The live list first, so the reciters are not a build-day snapshot; the
        // shipped copy is the fallback, so a cold start with no network still
        // draws all 244 rather than an error page.
        val loader = loadReciters ?: {
            runCatching { RecitersRepository.fetch() }.getOrNull()?.takeIf { it.isNotEmpty() }
                ?: RecitersRepository.fromAssets(context)
        }
        runCatching { withContext(Dispatchers.IO) { loader() } }
            .onSuccess { reciters = RecitersRepository.inDisplayOrder(it) }
            .onFailure { error = it.message ?: it::class.java.simpleName }
    }

    val names = remember {
        runCatching {
            QuranRepository.load(AssetManagerDeenAssets(context)).suras.associate { it.n to it.name }
        }.getOrDefault(emptyMap())
    }
    fun surahName(n: Int) = names[n] ?: "سورة " + n

    // Built on the first play, not on the screen: a player that exists before
    // there is anything to play is a resource held for nothing.
    var playerRef by remember { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { playerRef?.release() } }
    var positionMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    LaunchedEffect(playerRef) {
        val player = playerRef ?: return@LaunchedEffect
        while (true) {
            positionMs = player.currentPosition.toInt()
            durationMs = player.duration.let { if (it > 0) it.toInt() else 0 }
            isPlaying = player.isPlaying
            kotlinx.coroutines.delay(500)
        }
    }

    fun play(reciter: Reciter, surah: Int) {
        val url = reciter.urlFor(surah)
        if (url == null) {
            playerError = "هذا القارئ لا يحمل هذه السورة"
            return
        }
        playerError = null
        playing = reciter to surah
        RecitationStore.remember(context, reciter.id, surah)
        runCatching {
            val player = playerRef ?: ExoPlayer.Builder(context).build().also { built ->
                playerRef = built
                // Redirects are followed by default, and must stay that way:
                // one moshaf on mp3quran redirects to another server. A file the
                // server really does not have marks its own surah, not the app.
                built.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        playerError = "المقطع مش متاح"
                        playing?.let { (_, s) -> failed = failed + s }
                    }
                })
            }
            player.setMediaItem(MediaItem.fromUri(url))
            player.prepare()
            player.play()
        }.onFailure { playerError = it.message ?: "تعذّر التشغيل" }
    }

    // Resume where he left off: the last surah he played opens, not plays.
    LaunchedEffect(reciters) {
        val last = RecitationStore.last(context)
        val list = reciters ?: return@LaunchedEffect
        if (last != null && open == null && playing == null) {
            open = list.firstOrNull { it.id == last.first }
        }
    }

    val now = playing
    if (now != null) {
        NowPlaying(
            reciterName = now.first.name,
            surahName = surahName(now.second),
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            error = playerError,
            onBack = { playing = null },
            onToggle = { playerRef?.let { p -> if (isPlaying) p.pause() else p.play() } },
            onSeek = { delta -> playerRef?.let { p -> p.seekTo((p.currentPosition + delta).coerceAtLeast(0L)) } },
            onNext = {
                val surahs = now.first.best?.surahList.orEmpty()
                val i = surahs.indexOf(now.second)
                if (i >= 0 && i + 1 < surahs.size) play(now.first, surahs[i + 1])
            },
            onPrev = {
                val surahs = now.first.best?.surahList.orEmpty()
                val i = surahs.indexOf(now.second)
                if (i > 0) play(now.first, surahs[i - 1])
            },
            modifier = modifier,
        )
        return
    }

    Column(modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (open == null) "تلاوات المشايخ" else open!!.name,
                color = TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.width(20.dp))
            Text(
                when {
                    open != null -> open!!.surahCount.toString() + " سورة"
                    reciters != null -> reciters!!.size.toString() + " قارئاً"
                    else -> ""
                },
                color = TextSecondary, fontSize = 22.sp,
            )
            Spacer(Modifier.weight(1f))
            AudioButton(if (open == null) "رجوع" else "كل القراء", height = 62.dp, textSize = 24) {
                if (open == null) onExit() else open = null
            }
        }
        Spacer(Modifier.height(16.dp))

        val list = reciters
        when {
            error != null -> EmptyLine("تعذّر قراءة قائمة القراء: " + error)
            list == null -> EmptyLine("جارٍ تحميل القراء")
            list.isEmpty() -> EmptyLine("القائمة رجعت فاضية")
            open != null -> SurahList(open!!, names, failed) { surah -> play(open!!, surah) }
            else -> ReciterGrid(list) { r -> open = r }
        }
    }
}

/** Six across, as many rows as the panel holds, the rest by scrolling. */
@Composable
private fun ReciterGrid(reciters: List<Reciter>, onOpen: (Reciter) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(reciters.chunked(6)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // RTL: the filler goes first so the cells stay on the right edge.
                repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                row.forEach { r ->
                    Box(
                        Modifier.weight(1f).height(150.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NavyCard)
                            .border(1.dp, NavyCardAlt, RoundedCornerShape(16.dp))
                            .clickable { onOpen(r) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                r.name, color = TextPrimary, fontSize = 28.sp,
                                fontWeight = FontWeight.Bold, maxLines = 2,
                                textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis,
                                lineHeight = 34.sp,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                r.surahCount.toString() + " سورة", color = TextSecondary, fontSize = 18.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurahList(
    reciter: Reciter,
    names: Map<Int, String>,
    failed: Set<Int>,
    onPlay: (Int) -> Unit,
) {
    val surahs = reciter.best?.surahList.orEmpty()
    if (surahs.isEmpty()) {
        EmptyLine("هذا القارئ لا يحمل قائمة سور")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(surahs.chunked(4)) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                row.forEach { n ->
                    Row(
                        Modifier.weight(1f).height(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(NavyCard)
                            .clickable { onPlay(n) }
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            names[n] ?: "سورة " + n, color = TextPrimary, fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (n in failed) {
                            Text("المقطع مش متاح", color = TextSecondary, fontSize = 15.sp)
                        } else {
                            Text(n.toString(), color = TextSecondary, fontSize = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The playing screen: what he is hearing, how far in, and the controls, on the
 * whole panel. A bar at the bottom of an empty screen was not a screen.
 */
@Composable
internal fun NowPlaying(
    reciterName: String,
    surahName: String,
    positionMs: Int,
    durationMs: Int,
    isPlaying: Boolean,
    error: String?,
    /** A live stream: no duration, no progress, no seek. Radio is this. */
    live: Boolean = false,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "يُتلى الآن", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    surahName, color = TextPrimary, fontSize = 96.sp, fontWeight = FontWeight.ExtraBold,
                    lineHeight = 110.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(reciterName, color = TextSecondary, fontSize = 40.sp, fontWeight = FontWeight.Medium)
            }
            AudioButton("رجوع للقائمة", height = 66.dp, textSize = 24) { onBack() }
        }

        Column(Modifier.fillMaxWidth()) {
            if (live) {
                Text("بث مباشر", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            }
            if (error != null) {
                Text(error, color = Gold, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
            }
            if (!live) Box(
                Modifier.fillMaxWidth().height(22.dp)
                    .clip(RoundedCornerShape(11.dp)).background(NavyCardAlt),
            ) {
                val frac = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                Box(Modifier.fillMaxWidth(frac).height(22.dp).background(Gold))
            }
            if (!live) {
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(clock(positionMs), color = TextPrimary, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (durationMs > 0) clock(durationMs) else "المدة لم تُقرأ بعد",
                        color = TextSecondary, fontSize = 28.sp,
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AudioButton("السابق", height = 112.dp, textSize = 30) { onPrev() }
            if (!live) AudioButton(ltr("-10") + " ثانية", height = 112.dp, textSize = 30) { onSeek(-10_000L) }
            AudioButton(if (isPlaying) "إيقاف مؤقت" else "تشغيل", height = 112.dp, textSize = 34) { onToggle() }
            if (!live) AudioButton(ltr("+10") + " ثانية", height = 112.dp, textSize = 30) { onSeek(10_000L) }
            AudioButton("التالي", height = 112.dp, textSize = 30) { onNext() }
        }
    }
}

@Composable
private fun AudioButton(label: String, height: androidx.compose.ui.unit.Dp, textSize: Int, onClick: () -> Unit) {
    Box(
        Modifier.height(height).clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)
            .clickable(onClick = onClick).padding(horizontal = 26.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = Gold, fontSize = textSize.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun EmptyLine(text: String) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 24.sp, textAlign = TextAlign.Center)
    }
}

private fun clock(ms: Int): String {
    val total = ms / 1000
    val m = total / 60
    val s = total % 60
    return String.format(java.util.Locale.US, "%d:%02d", m, s)
}

/** The last reciter and surah he played, so a restart opens where he stopped. */
internal object RecitationStore {
    private const val FILE = "recitation"
    private const val KEY_RECITER = "last_reciter"
    private const val KEY_SURAH = "last_surah"

    fun remember(context: Context, reciterId: Int, surah: Int) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt(KEY_RECITER, reciterId).putInt(KEY_SURAH, surah).apply()
    }

    fun last(context: Context): Pair<Int, Int>? {
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val r = p.getInt(KEY_RECITER, -1)
        val s = p.getInt(KEY_SURAH, -1)
        return if (r > 0 && s > 0) r to s else null
    }
}

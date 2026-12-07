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
 * الإذاعات: the mp3quran radio directory, shipped in the APK so it opens with
 * the network off.
 *
 * A radio is an open stream, not a file: it has no length, no end and nothing to
 * seek through. The player therefore draws no progress bar and no duration for
 * it, because a bar that can only sit at zero reads as broken.
 */
data class Radio(val id: Int, val name: String, val url: String)

object RadiosRepository {
    const val ASSET = "radios.json"

    fun fromAssets(context: Context): List<Radio> =
        context.assets.open(ASSET).use { parse(it.reader(Charsets.UTF_8).readText()) }

    fun parse(raw: String): List<Radio> {
        val top = JSONObject(raw)
        val arr = top.optJSONArray("radios") ?: return emptyList()
        val out = ArrayList<Radio>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url").trim()
            val name = o.optString("name").trim()
            // A radio with no stream URL is not a radio; it is dropped, not
            // drawn as a row that cannot play.
            if (url.isEmpty() || name.isEmpty()) continue
            out.add(Radio(o.optInt("id"), name, url))
        }
        return out
    }
}

@Composable
fun RadioSection(
    onExit: () -> Unit,
    loadRadios: (suspend () -> List<Radio>)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var radios by remember { mutableStateOf<List<Radio>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<Radio?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var streamError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        val loader = loadRadios ?: { RadiosRepository.fromAssets(context) }
        runCatching { withContext(Dispatchers.IO) { loader() } }
            .onSuccess { radios = it }
            .onFailure { error = it.message ?: it::class.java.simpleName }
    }

    var playerRef by remember { mutableStateOf<ExoPlayer?>(null) }
    DisposableEffect(Unit) { onDispose { playerRef?.release() } }
    LaunchedEffect(playerRef) {
        val p = playerRef ?: return@LaunchedEffect
        while (true) {
            isPlaying = p.isPlaying
            kotlinx.coroutines.delay(500)
        }
    }

    fun tune(radio: Radio) {
        playing = radio
        streamError = null
        runCatching {
            val p = playerRef ?: ExoPlayer.Builder(context).build().also { built ->
                playerRef = built
                built.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        streamError = "البث مش متاح دلوقتي"
                    }
                })
            }
            p.setMediaItem(MediaItem.fromUri(radio.url))
            p.prepare()
            p.play()
        }.onFailure { streamError = "البث مش متاح دلوقتي" }
    }

    val now = playing
    if (now != null) {
        // A radio has no duration and nothing to seek: the live player draws
        // neither a bar nor a clock.
        NowPlaying(
            reciterName = "إذاعة",
            surahName = now.name,
            positionMs = 0,
            durationMs = 0,
            isPlaying = isPlaying,
            error = streamError,
            live = true,
            onBack = { playing = null },
            onToggle = { playerRef?.let { p -> if (isPlaying) p.pause() else p.play() } },
            onSeek = {},
            onNext = {},
            onPrev = {},
            modifier = modifier,
        )
        return
    }

    Column(modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("إذاعة القرآن", color = TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(20.dp))
            Text(radios?.let { it.size.toString() + " إذاعة" } ?: "", color = TextSecondary, fontSize = 22.sp)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.height(62.dp).clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)
                    .clickable { onExit() }.padding(horizontal = 26.dp),
                contentAlignment = Alignment.Center,
            ) { Text("رجوع", color = Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(16.dp))

        val list = radios
        when {
            error != null -> Center("تعذّر قراءة قائمة الإذاعات: " + error)
            list == null -> Center("جارٍ التحميل")
            list.isEmpty() -> Center("القائمة رجعت فاضية")
            else -> LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(list.chunked(3)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        row.forEach { r ->
                            Box(
                                Modifier.weight(1f).height(96.dp)
                                    .clip(RoundedCornerShape(14.dp)).background(NavyCard)
                                    .border(1.dp, NavyCardAlt, RoundedCornerShape(14.dp))
                                    .clickable { tune(r) }.padding(horizontal = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    r.name, color = TextPrimary, fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Center(text: String) {
    Box(Modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
        Text(text, color = TextSecondary, fontSize = 24.sp, textAlign = TextAlign.Center)
    }
}

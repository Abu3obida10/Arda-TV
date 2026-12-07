package com.uobidah.madridlauncher.radio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.uobidah.madridlauncher.data.RadioStations
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

/**
 * The Quran radio, playing inside the app.
 *
 * The station list comes from mp3quran's own JSON, and the stream plays through
 * ExoPlayer with no video surface. Nothing here opens a browser: the previous
 * drawer row fired an ACTION_VIEW at a web page, which on a TV with no browser
 * is a tap that does nothing.
 */
class RadioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    RadioScreen(onClose = { finish() })
                }
            }
        }
    }
}

@Composable
fun RadioScreen(onClose: () -> Unit) {
    var stations by remember { mutableStateOf(RadioStations.stations) }
    var failure by remember { mutableStateOf(RadioStations.lastError) }
    var playing by remember { mutableStateOf<RadioStations.Station?>(null) }
    var status by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (stations.isEmpty()) {
            status = "بجيب قائمة الإذاعات"
            stations = RadioStations.load()
            failure = RadioStations.lastError
            status = if (stations.isEmpty()) "" else "اختار إذاعة من القائمة"
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                status = "البث مش شغال: " + (error.errorCodeName ?: "خطأ")
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    fun play(station: RadioStations.Station) {
        playing = station
        status = "بفتح " + station.name
        runCatching {
            val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
            player.setMediaSource(ProgressiveMediaSource.Factory(http).createMediaSource(MediaItem.fromUri(station.url)))
            player.prepare()
            player.playWhenReady = true
        }.onFailure { status = "مش قادر أشغّل " + station.name }
    }

    Box(Modifier.fillMaxSize().background(NavyDeep)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 80.dp, vertical = 48.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("إذاعة القرآن", color = Gold, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.weight(1f))
                Text(
                    playing?.name ?: "مفيش إذاعة شغالة",
                    color = if (playing != null) LiveRed else TextSecondary,
                    fontSize = 28.sp, fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(status.ifBlank { "اختار إذاعة، وهتشتغل على طول" }, color = TextSecondary, fontSize = 22.sp)
            Spacer(Modifier.height(26.dp))
            when {
                stations.isNotEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                    items(stations) { s ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (playing?.id == s.id) Gold else NavyCard)
                                .clickable { play(s) }
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                s.name,
                                color = if (playing?.id == s.id) NavyDeep else TextPrimary,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.weight(1f))
                            if (playing?.id == s.id) {
                                Text("شغالة", color = NavyDeep, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                // A list that failed names its failure; it never shows an empty
                // page as if the stations did not exist.
                failure != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(failure!!, color = LiveRed, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("اتأكد من الشبكة وأعد المحاولة", color = TextSecondary, fontSize = 22.sp)
                    }
                }
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("بجيب قائمة الإذاعات", color = TextSecondary, fontSize = 26.sp)
                }
            }
        }
    }
}

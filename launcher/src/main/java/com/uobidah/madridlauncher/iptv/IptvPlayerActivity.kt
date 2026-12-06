package com.uobidah.madridlauncher.iptv

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

/**
 * Plays one channel, full window.
 *
 * A separate activity on purpose: video has to fill the whole window, not the
 * letterboxed 1920x1080 design surface, and the owner's back press has to leave
 * the stream without touching the launcher underneath.
 *
 * One stream at a time and nothing preloaded, which is what a 1 GB box on a
 * weak line can carry.
 */
class IptvPlayerActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_URL = "iptv.extra.url"
        private const val EXTRA_NAME = "iptv.extra.name"

        fun intent(context: Context, channel: Channel): Intent =
            Intent(context, IptvPlayerActivity::class.java)
                .putExtra(EXTRA_URL, channel.url)
                .putExtra(EXTRA_NAME, channel.name)
    }

    private var player: ExoPlayer? = null
    private lateinit var surface: SurfaceView
    private var playing by mutableStateOf(false)
    private var errorText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        if (url.isBlank()) { finish(); return }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        surface = SurfaceView(this)

        setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PlayerScreen(
                        channelName = name,
                        surface = surface,
                        playing = playing,
                        error = errorText,
                        onRetry = { start(url) },
                        onExit = { finish() },
                    )
                }
            }
        }
        start(url)
    }

    private fun start(url: String) {
        errorText = null
        playing = false
        player?.release()
        player = null

        val p = ExoPlayer.Builder(this).build()
        p.setVideoSurfaceView(surface)
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                playing = playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    errorText = "البث وقف: السيرفر قفل الاتصال"
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorText = describe(error)
            }
        })
        p.setMediaItem(MediaItem.fromUri(url))
        p.playWhenReady = true
        p.prepare()
        player = p
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
    }

    override fun onResume() {
        super.onResume()
        player?.play()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    /** Names what went wrong instead of a bare "can't play". */
    private fun describe(error: PlaybackException): String {
        val reason = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "مفيش اتصال بالسيرفر، أو السيرفر مش بيرد"
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "السيرفر رفض الطلب — القناة ممكن تكون متوقفة أو محتاجة صلاحية"
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                "الرابط مش موجود على السيرفر"
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "الجهاز مش قادر يشغّل الصيغة دي"
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "الملف اللي على الرابط مش بث مفهوم"
            else -> "البث اتقطع"
        }
        // The code stays in the code: the screen shows Arabic only.
        return reason
    }
}

@Composable
private fun PlayerScreen(
    channelName: String,
    surface: SurfaceView,
    playing: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onExit: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { surface }, modifier = Modifier.fillMaxSize())

        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 28.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                channelName, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, modifier = Modifier.weight(1f),
            )
            Text("رجوع: خروج", color = TextSecondary, fontSize = 20.sp)
        }

        if (error != null) {
            Column(
                Modifier.align(Alignment.Center).width(980.dp).clip(RoundedCornerShape(18.dp))
                    .background(NavyCard).padding(horizontal = 36.dp, vertical = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("مش قادر يشغّل القناة", color = LiveRed, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(12.dp))
                Text(
                    error, color = TextPrimary, fontSize = 22.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(22.dp))
                Row {
                    Action("حاول تاني", Gold, onRetry)
                    Spacer(Modifier.width(12.dp))
                    Action("خروج", TextSecondary, onExit)
                }
            }
        } else if (!playing) {
            CircularProgressIndicator(
                color = Gold, strokeWidth = 4.dp,
                modifier = Modifier.align(Alignment.Center).size(54.dp),
            )
        }
    }
}

@Composable
private fun Action(label: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF16203F))
            .padding(horizontal = 26.dp, vertical = 14.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = tint, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}


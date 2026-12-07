package com.uobidah.madridlauncher.iptv

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import java.io.IOException

/**
 * Plays one channel, full window.
 *
 * A separate activity on purpose: video has to fill the whole window, not the
 * letterboxed 1920x1080 design surface, and the owner's back press has to leave
 * the stream without touching the launcher underneath.
 *
 * One stream at a time and nothing preloaded, which is what a 1 GB box on a
 * weak line can carry.
 *
 * Two things here are not optional for a real provider:
 *  - the per-channel User-Agent and Referer from the playlist, because plenty of
 *    servers answer 403 to a request without them;
 *  - an explicit HLS source. DefaultMediaSourceFactory only sniffs the
 *    extension, and provider URLs often carry none, so a plain MediaItem would
 *    be handed to the progressive source and die on an .m3u8.
 */
class IptvPlayerActivity : ComponentActivity() {

    companion object {
        private const val TAG = "ArdaIptvPlayer"

        private const val EXTRA_URL = "iptv.extra.url"
        private const val EXTRA_NAME = "iptv.extra.name"
        private const val EXTRA_UA = "iptv.extra.ua"
        private const val EXTRA_REFERRER = "iptv.extra.referrer"
        private const val EXTRA_ORIGIN = "iptv.extra.origin"

        /** A player, not the app's own name: some servers refuse a strange agent. */
        private const val DEFAULT_UA = "VLC/3.0.20 LibVLC/3.0.20"

        fun intent(context: Context, channel: Channel): Intent =
            Intent(context, IptvPlayerActivity::class.java)
                .putExtra(EXTRA_URL, channel.url)
                .putExtra(EXTRA_NAME, channel.name)
                .putExtra(EXTRA_UA, channel.userAgent)
                .putExtra(EXTRA_REFERRER, channel.referrer)
                .putExtra(EXTRA_ORIGIN, channel.origin)
    }

    private var player: ExoPlayer? = null
    private lateinit var surface: SurfaceView
    private var playing by mutableStateOf(false)
    private var errorText by mutableStateOf<String?>(null)
    /** The only place a number may reach the screen: the open error card. */
    private var errorDetail by mutableStateOf<String?>(null)

    private var streamUrl: String = ""
    private var userAgent: String? = null
    private var referrer: String? = null
    private var origin: String? = null
    private var triedHls = false
    private var triedProgressive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        streamUrl = intent.getStringExtra(EXTRA_URL).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        userAgent = intent.getStringExtra(EXTRA_UA)?.takeIf { it.isNotBlank() }
        referrer = intent.getStringExtra(EXTRA_REFERRER)?.takeIf { it.isNotBlank() }
        origin = intent.getStringExtra(EXTRA_ORIGIN)?.takeIf { it.isNotBlank() }
        if (streamUrl.isBlank()) { finish(); return }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // الشريط الكحلي اللي على اليمين في الصورة بتاعته هو شريط تنقل أندرويد
        // (رجوع/هوم/الأخيرة) في وضع أفقي. اللانشر بيخفيه، والشاشة دي ما كانتش
        // بتخفيه — فبقى ثابت على المشغل. نفس النداء هنا.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        androidx.core.view.WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        surface = SurfaceView(this)

        setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    // المشغل اللي صممه هو، على القناة: الصورة في سلوت الفيديو
                    // والسكرم والزراير فوقها. شاشة الخطأ تفضل شاشة مستقلة لأنها
                    // لازم تقول السبب في جملة واحدة بدل ما تداري عليه.
                    if (errorText != null) {
                        PlayerScreen(
                            channelName = name,
                            surface = surface,
                            playing = playing,
                            error = errorText,
                            detail = errorDetail,
                            onRetry = { retry() },
                            onExit = { finish() },
                        )
                    } else {
                        var positionMs by remember { mutableStateOf(0L) }
                        var durationMs by remember { mutableStateOf(0L) }
                        var nowPlaying by remember { mutableStateOf(false) }
                        var muted by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) {
                            while (true) {
                                player?.let { p ->
                                    positionMs = p.currentPosition.coerceAtLeast(0L)
                                    durationMs = p.duration.let { if (it > 0) it else 0L }
                                    nowPlaying = p.isPlaying
                                    muted = p.volume == 0f
                                }
                                kotlinx.coroutines.delay(400)
                            }
                        }
                        // المقاسات في الشاشة دي مكتوبة لوحة 1920x1080. على نافذة
                        // 1280 العرض كانت بتطلع بالحجم الحقيقي فالعنوان ياكل تلت
                        // الشاشة ويزحم المسار. DesignSurface هو اللي بيحوّل
                        // الوحدات لوحدات اللوحة، زي اللانشر بالظبط.
                        com.uobidah.madridlauncher.ui.DesignSurface {
                            com.uobidah.madridlauncher.feature.player.FilmPlayerScreen(
                            state = com.uobidah.madridlauncher.feature.player.FilmPlayerUiState(
                                title = name,
                                channel = name,
                                isLive = true,
                                source = runCatching { java.net.URI(streamUrl).host }.getOrNull(),
                                positionMs = positionMs,
                                durationMs = durationMs,
                                isPlaying = nowPlaying,
                                muted = muted,
                                // الجودة والصوت من التراك اللي شغال فعلاً، مش رقم مكتوب.
                                qualityLabel = player?.videoFormat?.height?.takeIf { it > 0 }?.toString(),
                                audioLabel = player?.audioFormat?.language?.let { lang ->
                                    when (lang.lowercase()) {
                                        "ar", "ara" -> "عربي"
                                        "en", "eng" -> "إنجليزي"
                                        "fr", "fra" -> "فرنسي"
                                        else -> null
                                    }
                                },
                            ),
                            video = {
                                AndroidView(factory = { surface }, modifier = Modifier.fillMaxSize())
                            },
                            onBack = { finish() },
                            onTogglePlay = {
                                player?.let { p -> if (p.isPlaying) p.pause() else p.play() }
                            },
                            onSeek = { fraction ->
                                player?.let { p ->
                                    val total = p.duration
                                    if (total > 0) p.seekTo((total * fraction).toLong().coerceIn(0L, total))
                                }
                            },
                            onSkip = { seconds ->
                                player?.let { p ->
                                    p.seekTo((p.currentPosition + seconds * 1000L).coerceAtLeast(0L))
                                }
                            },
                            onToggleMute = {
                                player?.let { p -> p.volume = if (p.volume == 0f) 1f else 0f }
                            },
                            onSpeed = { step ->
                                player?.let { p ->
                                    p.setPlaybackSpeed((p.playbackParameters.speed + step).coerceIn(0.5f, 2f))
                                }
                            },
                            onWindow = {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                    enterPictureInPictureMode(
                                        android.app.PictureInPictureParams.Builder()
                                            .setAspectRatio(android.util.Rational(16, 9)).build(),
                                    )
                                }
                            },
                            section = "IPTV",
                        )
                        }
                    }
                }
            }
        }
        start(preferHls = looksLikeHls(streamUrl))
    }

    /** m3u8 in the URL, or no extension at all: try HLS first. */
    private fun looksLikeHls(url: String): Boolean {
        val path = url.substringBefore('?').lowercase()
        if (path.contains(".m3u8") || path.contains(".m3u")) return true
        val last = path.trimEnd('/').substringAfterLast('/')
        val hasExtension = last.contains('.') && !last.startsWith(".")
        return !hasExtension
    }

    private fun retry() {
        triedHls = false
        triedProgressive = false
        start(preferHls = looksLikeHls(streamUrl))
    }

    private fun start(preferHls: Boolean) {
        errorText = null
        errorDetail = null
        playing = false
        player?.release()
        player = null

        val headers = LinkedHashMap<String, String>()
        referrer?.let { headers["Referer"] = it }
        origin?.let { headers["Origin"] = it }

        val dataSource = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent ?: DEFAULT_UA)
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(20_000)

        val p = ExoPlayer.Builder(this).build()
        p.setVideoSurfaceView(surface)

        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                playing = playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    Log.w(TAG, "stream ended by the server: $streamUrl")
                    errorText = "البث وقف: السيرفر قفل الاتصال"
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                logPlaybackError(error)
                if (fallbackToTheOtherSource(error)) return
                errorText = describe(error)
                errorDetail = technicalDetail(error)
            }
        })

        // The real reason goes to the log; the screen keeps one Arabic sentence.
        p.addAnalyticsListener(object : AnalyticsListener {
            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: LoadEventInfo,
                mediaLoadData: MediaLoadData,
                error: IOException,
                canceled: Boolean,
            ) {
                val code = (error as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                val location = loadEventInfo.responseHeaders["Location"]?.firstOrNull()
                    ?: loadEventInfo.responseHeaders["location"]?.firstOrNull()
                Log.e(
                    TAG,
                    "load error uri=${loadEventInfo.uri} httpCode=$code redirect=$location " +
                        "contentType=${mediaLoadData.trackFormat?.sampleMimeType} " +
                        "type=${error.javaClass.simpleName} message=${error.message}",
                )
            }
        })

        val source = if (preferHls) {
            triedHls = true
            HlsMediaSource.Factory(dataSource)
                .setAllowChunklessPreparation(true)
                .createMediaSource(MediaItem.fromUri(streamUrl))
        } else {
            triedProgressive = true
            ProgressiveMediaSource.Factory(dataSource)
                .createMediaSource(MediaItem.fromUri(streamUrl))
        }
        Log.i(TAG, "playing $streamUrl hls=$preferHls ua=${userAgent ?: DEFAULT_UA} referer=$referrer")
        p.setMediaSource(source)
        p.playWhenReady = true
        p.prepare()
        player = p
    }

    /**
     * One retry on the other source. A provider URL with no extension may be
     * either, and the first attempt is only a guess.
     */
    private fun fallbackToTheOtherSource(error: PlaybackException): Boolean {
        val wasHls = triedHls && !triedProgressive
        if (wasHls && !triedProgressive) {
            Log.w(TAG, "HLS failed, retrying as progressive: ${error.errorCodeName}")
            start(preferHls = false)
            return true
        }
        if (!wasHls && triedProgressive && !triedHls) {
            Log.w(TAG, "progressive failed, retrying as HLS: ${error.errorCodeName}")
            start(preferHls = true)
            return true
        }
        return false
    }

    /**
     * The card's second line: the fact the log would show, small and grey.
     * Latin on purpose - it is a diagnostic panel, not a sentence.
     */
    private fun technicalDetail(error: PlaybackException): String {
        var cause: Throwable? = error
        var http: Int? = null
        var cls = error.javaClass.simpleName
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                http = cause.responseCode
                cls = cause.javaClass.simpleName
            }
            cause = cause.cause
        }
        val kind = if (triedHls) "HLS" else "PROG"
        val code = http?.let { "HTTP $it" } ?: error.errorCodeName
        return "$code · $kind · $cls"
    }

    private fun logPlaybackError(error: PlaybackException) {
        var cause: Throwable? = error
        val chain = StringBuilder()
        while (cause != null) {
            chain.append(cause.javaClass.simpleName).append(": ").append(cause.message).append(" <- ")
            cause = cause.cause
        }
        Log.e(TAG, "playback error ${error.errorCodeName} (${error.errorCode}) url=$streamUrl chain=$chain")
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
        return when (error.errorCode) {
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
    }
}

@Composable
private fun PlayerScreen(
    channelName: String,
    surface: SurfaceView,
    playing: Boolean,
    error: String?,
    detail: String?,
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
                Text(error, color = TextPrimary, fontSize = 20.sp, textAlign = TextAlign.Center)
                if (detail != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(detail, color = TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center)
                }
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
        Text(label, color = tint, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

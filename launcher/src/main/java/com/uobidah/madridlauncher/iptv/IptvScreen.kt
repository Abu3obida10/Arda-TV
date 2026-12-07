package com.uobidah.madridlauncher.iptv

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.uobidah.madridlauncher.data.CairoZone
import com.uobidah.madridlauncher.data.LatinDigitsLocale
import com.uobidah.madridlauncher.data.RemoteImages
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.NavyBorder
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.Tajawal
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val ClockFmt = DateTimeFormatter.ofPattern("HH:mm", LatinDigitsLocale)

/** The one gap used between rows, in both columns, so nothing drifts. */
private val RowGap = 10.dp

/** Count line plus three warning lines: reserved, so the header cannot jump. */
private val StatusBlockHeight = 104.dp

/**
 * The IPTV screen: the owner's own playlist, loaded from a URL or a file,
 * grouped the way his provider grouped it, and each row plays.
 *
 * Drawn inside HomeScreen's 1920x1080 DesignSurface, so it uses the launcher's
 * own colours, type and focus treatment and needs no scaling of its own.
 * The screen title lives in the content, in gold, as the approved renders have
 * it; the header carries no title of its own.
 */
@Composable
fun IptvScreen(onBack: () -> Unit = {}, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { PlaylistStore(context) }

    var source by remember { mutableStateOf<PlaylistSource?>(null) }
    var playlist by remember { mutableStateOf<Playlist?>(null) }

    var group by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<ParseFailure?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf(false) }

    suspend fun storePlaylist(s: PlaylistSource, parsed: Playlist) {
        val now = System.currentTimeMillis()
        val previous = source?.id
        val updated = s.copy(channelCount = parsed.count, lastRefreshAt = now, lastError = null)
        withContext(Dispatchers.IO) {
            store.saveChannels(updated.id, parsed)
            if (previous != null && previous != updated.id) store.delete(previous)
            store.save(listOf(updated))
        }
        source = updated
        playlist = parsed
        group = null
        failure = null
        loadError = null
        loading = false
    }

    fun loadFrom(s: PlaylistSource) {
        loading = true
        failure = null
        loadError = null
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                if (s.kind == PlaylistSource.Kind.FILE) {
                    PlaylistFetcher.loadFile(context, android.net.Uri.parse(s.ref))
                } else {
                    PlaylistFetcher.loadUrl(s.ref)
                }
            }
            when (loaded) {
                is PlaylistFetcher.Loaded.Failed -> {
                    loadError = loaded.message
                    loading = false
                    withContext(Dispatchers.IO) { store.save(listOf(s.copy(lastError = loaded.message))) }
                    source = s.copy(lastError = loaded.message)
                }
                is PlaylistFetcher.Loaded.Parsed -> when (val result = loaded.result) {
                    is ParseResult.Failure -> {
                        failure = result.failure
                        loading = false
                    }
                    is ParseResult.Success -> storePlaylist(s, result.playlist)
                }
            }
        }
    }

    fun addFromUrl(raw: String) {
        val url = raw.trim()
        if (url.isEmpty()) return
        showDialog = false
        val now = System.currentTimeMillis()
        playlist = null
        loadFrom(
            PlaylistSource(
                id = url.hashCode().toUInt().toString(16) + "-" + (now / 1000),
                name = M3uParser.nameFromUrl(url),
                kind = PlaylistSource.Kind.URL,
                ref = url,
                addedAt = now,
            ),
        )
    }

    fun addFromFile(uri: android.net.Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val now = System.currentTimeMillis()
        playlist = null
        loadFrom(
            PlaylistSource(
                id = uri.toString().hashCode().toUInt().toString(16) + "-" + (now / 1000),
                name = PlaylistFetcher.displayName(context, uri),
                kind = PlaylistSource.Kind.FILE,
                ref = uri.toString(),
                addedAt = now,
            ),
        )
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) addFromFile(uri)
    }

    // First open: whatever was saved last time, straight off disk, no network.
    LaunchedEffect(Unit) {
        if (restored) return@LaunchedEffect
        restored = true
        val saved = withContext(Dispatchers.IO) { store.sources().firstOrNull() }
        if (saved == null) {
            // No source saved: a file picker is useless on a TV, so the URL
            // field opens itself and the remote types into it.
            showDialog = true
            return@LaunchedEffect
        }
        source = saved
        val cached = withContext(Dispatchers.IO) { store.channels(saved.id) }
        if (cached != null) playlist = cached else loadFrom(saved)
    }

    Column(modifier.fillMaxSize()) {
        Header(
            hasSource = source != null,
            showStatus = source != null || loading || failure != null || loadError != null,
            statusLines = when {
                loading -> listOf("بيتم تحميل القائمة…")
                loadError != null || failure != null -> listOf("مفيش قائمة محمّلة")
                playlist != null -> {
                    val lines = mutableListOf(
                        countLabel(playlist!!.count, "قناة واحدة", "قناتين", "قنوات", "قناة") + " · " +
                            countLabel(playlist!!.groups.size, "مجموعة واحدة", "مجموعتين", "مجموعات", "مجموعة") +
                            (source?.lastRefreshAt?.let {
                                " · آخر تحديث " + Instant.ofEpochMilli(it).atZone(CairoZone).format(ClockFmt)
                            } ?: ""),
                    )
                    lines.addAll(playlist!!.warnings)
                    lines
                }
                else -> emptyList()
            },
            onAdd = { showDialog = true },
            onPick = { picker.launch(arrayOf("*/*")) },
            onRefresh = { source?.let { loadFrom(it) } },
            onRemove = {
                val s = source ?: return@Header
                scope.launch {
                    withContext(Dispatchers.IO) {
                        store.delete(s.id)
                        store.save(emptyList())
                    }
                    source = null
                    playlist = null
                    group = null
                    failure = null
                    loadError = null
                }
            },
            onBack = onBack,
        )
        Spacer(Modifier.height(RowGap))

        when {
            loading -> LoadingState()
            loadError != null -> ErrorState(
                title = "مش قادر أقرأ القائمة",
                message = loadError!!,
                onRetry = { source?.let { loadFrom(it) } ?: run { showDialog = true } },
            )
            failure != null -> ErrorState(
                title = "مش قادر أقرأ القائمة",
                message = failure!!.message(),
                onRetry = { source?.let { loadFrom(it) } ?: run { showDialog = true } },
            )
            playlist == null -> EmptyState(
                onAddUrl = { showDialog = true },
                onPickFile = { picker.launch(arrayOf("*/*")) },
            )
            else -> LoadedState(
                playlist = playlist!!,
                group = group,
                onGroup = { group = it },
                onPlay = { channel -> context.startActivity(IptvPlayerActivity.intent(context, channel)) },
            )
        }
    }

    if (showDialog) {
        AddUrlDialog(onDismiss = { showDialog = false }, onConfirm = { addFromUrl(it) })
    }
}

// ------------------------------------------------------------------ header

/**
 * One bar, not two: the screen title in gold on the reading side, the actions
 * on the other, and the count under them. The actions only exist once there is
 * a playlist to act on, so the empty state is not surrounded by the same two
 * buttons twice.
 */
@Composable
private fun Header(
    hasSource: Boolean,
    showStatus: Boolean,
    statusLines: List<String>,
    onAdd: () -> Unit,
    onPick: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(70.dp), verticalAlignment = Alignment.CenterVertically) {
            // The system face, because the Arabic face draws the Latin V like a P.
            Text(
                "IPTV", color = Gold, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif,
            )
            Spacer(Modifier.weight(1f))
            if (hasSource) {
                PillButton("إضافة قائمة") { onAdd() }
                Spacer(Modifier.width(RowGap))
                PillButton("اختيار ملف") { onPick() }
                Spacer(Modifier.width(RowGap))
                PillButton("تحديث") { onRefresh() }
                Spacer(Modifier.width(RowGap))
                PillButton("حذف القائمة") { onRemove() }
                Spacer(Modifier.width(RowGap))
            }
            PillButton("رجوع") { onBack() }
        }
        if (showStatus) {
            Spacer(Modifier.height(6.dp))
            // A fixed block: the count line and up to three warnings always have
            // their space, so the header never shrinks or grows under the list
            // while a playlist loads, fails, or arrives with warnings. Every
            // warning the parser produced is shown, not just the first.
            Column(Modifier.fillMaxWidth().height(StatusBlockHeight)) {
                statusLines.forEachIndexed { index, line ->
                    Text(
                        line,
                        color = TextSecondary,
                        fontSize = if (index == 0) 21.sp else 19.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Arabic counting: one, two, 3-10, and 11 and up each take a different word. */
private fun countLabel(n: Int, one: String, two: String, few: String, many: String): String = when {
    n == 1 -> one
    n == 2 -> two
    n in 3..10 -> "$n $few"
    else -> "$n $many"
}

// ------------------------------------------------------------------ states

@Composable
private fun EmptyState(onAddUrl: () -> Unit, onPickFile: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(1520.dp)) {
            Text("مفيش قائمة قنوات لسه", color = Gold, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(16.dp))
            Text(
                "ضيف رابط قائمة من مزودك، أو اختار ملف من الجهاز. " +
                    "بعد ما القائمة تتحمّل، كل قناة بتتفتح على طول والشاشة كلها بتشغلها.",
                color = TextSecondary, fontSize = 24.sp, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(30.dp))
            Row {
                PillButton("ضيف رابط", primary = true, onClick = onAddUrl)
                Spacer(Modifier.width(16.dp))
                PillButton("اختار ملف", onClick = onPickFile)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "بيتقبل ملفات m3u و m3u8، وروابط المزودين، وقوائم بأسماء أو بروابط لوحدها",
                color = TextSecondary, fontSize = 20.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Gold, strokeWidth = 4.dp, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(20.dp))
            Text("بيتم تحميل القائمة…", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("لو الرابط مش شغال، الرسالة هتظهر هنا على طول", color = TextSecondary, fontSize = 20.sp)
        }
    }
}

/**
 * One message, in Arabic, with a retry. The technical reason stays in the code:
 * nothing in English and nothing raw from an exception ever reaches the screen.
 */
@Composable
private fun ErrorState(title: String, message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(1520.dp).clip(RoundedCornerShape(18.dp)).background(NavyCard)
                .padding(horizontal = 48.dp, vertical = 40.dp),
        ) {
            Text(title, color = LiveRed, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(16.dp))
            Text(message, color = TextPrimary, fontSize = 28.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(28.dp))
            PillButton("حاول تاني", primary = true, onClick = onRetry)
        }
    }
}

@Composable
private fun LoadedState(
    playlist: Playlist,
    group: String?,
    onGroup: (String?) -> Unit,
    onPlay: (Channel) -> Unit,
) {
    val shown = remember(playlist, group) {
        if (group == null) playlist.channels else playlist.group(group)?.channels.orEmpty()
    }
    Row(Modifier.fillMaxSize()) {
        // Group rail on the reading side of the screen, like the drawer.
        Column(Modifier.width(380.dp).fillMaxHeight()) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(RowGap),
                contentPadding = PaddingValues(bottom = 28.dp),
            ) {
                item { GroupRow("الكل", playlist.count, group == null) { onGroup(null) } }
                items(playlist.groups, key = { it.name }) { g ->
                    GroupRow(g.name, g.channels.size, group == g.name) { onGroup(g.name) }
                }
            }
        }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("المجموعة دي فاضية", color = TextSecondary, fontSize = 24.sp)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(RowGap),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    items(shown, key = { it.url }) { ch -> ChannelRow(ch) { onPlay(ch) } }
                }
            }
        }
    }
}

/**
 * A group: the selected one is a lighter surface, never gold. Gold on this
 * screen means focus, and only focus.
 */
@Composable
private fun GroupRow(name: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    FocusableBox(
        modifier = Modifier.fillMaxWidth().height(66.dp),
        shape = RoundedCornerShape(14.dp),
        background = if (selected) NavyCardAlt else NavyCard,
        borderColor = NavyBorder,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                name, color = TextPrimary, fontSize = 24.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text("$count", color = TextSecondary, fontSize = 20.sp)
        }
    }
}

/**
 * One channel. The number, the name and "تشغيل" sit together on the reading
 * side; nothing is pushed to the far edge by a weighted spacer.
 */
@Composable
private fun ChannelRow(channel: Channel, onClick: () -> Unit) {
    FocusableBox(
        modifier = Modifier.fillMaxWidth().height(96.dp),
        shape = RoundedCornerShape(14.dp),
        background = NavyCard,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChannelLogo(channel.logoUrl, 62.dp, channel.name)
            Spacer(Modifier.width(16.dp))
            // The number column keeps its width whether or not this channel has
            // a number, so every name starts at the same x down the list.
            Box(Modifier.width(60.dp)) {
                val no = channel.channelNo
                if (no != null) {
                    Text(no, color = TextSecondary, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        channel.name, color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("تشغيل", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    channel.group, color = TextSecondary, fontSize = 20.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * tvg-logo when there is one, the launcher's neutral disc when there is not.
 * The disc is the placeholder, not a background: once the logo is there it goes,
 * so a transparent crest never shows a letter and a ring behind it.
 */
@Composable
private fun ChannelLogo(url: String?, size: Dp, name: String) {
    var bmp by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url) { if (url != null) bmp = RemoteImages.load(url) }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.size(size), contentScale = ContentScale.Fit)
        } else {
            // No logo in the feed: draw nothing, keep the slot.
            Box(Modifier.size(size))
        }
    }
}

@Composable
private fun PillButton(label: String, primary: Boolean = false, onClick: () -> Unit) {
    FocusableBox(
        modifier = Modifier.height(64.dp),
        shape = RoundedCornerShape(14.dp),
        background = if (primary) Gold else NavyCardAlt,
        borderColor = if (primary) Gold else NavyBorder,
        focusBorderColor = if (primary) TextPrimary else Gold,
        onClick = onClick,
    ) {
        Box(Modifier.fillMaxHeight().padding(horizontal = 30.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = if (primary) NavyDeep else TextPrimary,
                fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun AddUrlDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var url by remember { mutableStateOf("") }
    // A dialog the remote cannot reach is the same as no dialog. The field
    // takes focus the moment the dialog is composed.
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.width(1200.dp).clip(RoundedCornerShape(20.dp)).background(NavyCard)
                .padding(horizontal = 40.dp, vertical = 34.dp),
        ) {
            Text(
                "ضيف قائمة IPTV", color = Gold, fontSize = 34.sp, lineHeight = 48.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "حط رابط القائمة من مزودك، أو اختار ملف من الجهاز.",
                color = TextSecondary, fontSize = 20.sp, lineHeight = 32.sp,
            )
            Spacer(Modifier.height(20.dp))
            Box(
                Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(12.dp)).background(NavyDeep)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = TextPrimary, fontSize = 24.sp, lineHeight = 36.sp,
                        fontFamily = Tajawal,
                    ),
                    cursorBrush = SolidColor(Gold),
                    modifier = Modifier.fillMaxWidth().focusRequester(field),
                    decorationBox = { inner ->
                        if (url.isEmpty()) Text("http://…/playlist.m3u8", color = TextSecondary, fontSize = 24.sp)
                        inner()
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
            Row {
                PillButton("إضافة", primary = true) { onConfirm(url) }
                Spacer(Modifier.width(RowGap))
                PillButton("إلغاء", onClick = onDismiss)
            }
        }
    }
}

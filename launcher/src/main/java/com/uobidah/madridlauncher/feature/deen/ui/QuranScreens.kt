package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import com.uobidah.madridlauncher.feature.deen.data.AssetManagerDeenAssets
import com.uobidah.madridlauncher.feature.deen.data.DeenContent
import com.uobidah.madridlauncher.feature.deen.data.QuranText
import com.uobidah.madridlauncher.feature.deen.model.AyahRef
import com.uobidah.madridlauncher.feature.deen.model.QuranPage
import com.uobidah.madridlauncher.feature.deen.model.Sura
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Margin on every side of a mushaf page, in design units. */
private const val DEEN_PAGE_MARGIN = 24f

private sealed interface QuranLoadState {
    object Loading : QuranLoadState
    data class Ready(val quran: QuranText) : QuranLoadState
    object Failed : QuranLoadState
}

/**
 * المصحف: the sura index and the page reader.
 *
 * The reader shows one page at a time. A page is every ayah from the page mark in `pages[]` to the
 * next page mark; the text engine wraps those ayahs at word boundaries. Nothing here paginates,
 * measures or slices text by length.
 *
 * @param highlight an ayah to mark, for the reciters lane's audio; the reader does not play audio.
 */
@Composable
fun QuranSection(
    onExit: () -> Unit = {},
    preferences: DeenReaderPreferences? = null,
    showReaderControls: Boolean = true,
    highlight: AyahRef? = null,
    /**
     * App lane: open the reader straight on a page instead of the sura index.
     * Used by the render harness so a specific page can be inspected; the
     * drawer passes nothing and gets the index, as specified.
     */
    startPage: Int? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val assets = remember(context) { context.assets }
    val catalog = remember(assets) { DeenFonts.catalog(assets) }
    val ui = rememberDeenReaderUiState(preferences, catalog)
    val source = remember(assets) { AssetManagerDeenAssets(assets) }

    val load by produceState<QuranLoadState>(QuranLoadState.Loading, source) {
        value = withContext(Dispatchers.IO) {
            try {
                QuranLoadState.Ready(DeenContent.quran(source))
            } catch (t: Throwable) {
                QuranLoadState.Failed
            }
        }
    }

    var pageNumber by remember { mutableStateOf<Int?>(startPage) }

    BoxWithConstraints(modifier.fillMaxSize().background(ui.colors.background)) {
        val metrics = rememberDeenMetrics()
        val colors = ui.colors
        val fontFamily = ui.fontFamily
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Back || event.key == Key.Escape)
                        ) {
                            if (pageNumber != null) {
                                pageNumber = null
                            } else {
                                onExit()
                            }
                            true
                        } else {
                            false
                        }
                    }
            ) {
                when (val state = load) {
                    is QuranLoadState.Ready -> {
                        val open = pageNumber
                        if (open == null) {
                            SuraIndexScreen(
                                quran = state.quran,
                                metrics = metrics,
                                ui = ui,
                                showReaderControls = showReaderControls,
                                onOpenSura = { sura -> pageNumber = state.quran.pageOfSura(sura) },
                                onBack = onExit
                            )
                        } else {
                            QuranPageScreen(
                                quran = state.quran,
                                pageNumber = open,
                                metrics = metrics,
                                ui = ui,
                                highlight = highlight,
                                onPage = { page -> pageNumber = page },
                                onBack = { pageNumber = null }
                            )
                        }
                    }
                    is QuranLoadState.Failed -> DeenEmptyState(
                        title = "تعذّر تحميل المصحف",
                        subtitle = "أعد تشغيل التطبيق",
                        metrics = metrics,
                        colors = colors,
                        fontFamily = fontFamily
                    )
                    QuranLoadState.Loading -> Unit
                }
            }
        }
    }
}

@Composable
private fun SuraIndexScreen(
    quran: QuranText,
    metrics: DeenMetrics,
    ui: DeenReaderUiState,
    showReaderControls: Boolean,
    onOpenSura: (Int) -> Unit,
    onBack: () -> Unit
) {
    val colors = ui.colors
    val fontFamily = ui.fontFamily
    val firstTile = remember { FocusRequester() }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                // A real margin on all four sides, not a hairline: the fit is
                // measured against this inner box, so a page that fills the
                // screen still cannot touch or cross an edge.
                .padding(
                    horizontal = metrics.dp(DEEN_PAGE_MARGIN),
                    vertical = metrics.dp(DEEN_PAGE_MARGIN),
                )
        ) {
            DeenHeader(
                title = "المصحف",
                subtitle = DeenNumbers.digits(quran.suras.size) + " سورة",
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily,
                onBack = onBack
            )
            Spacer(Modifier.height(metrics.dp(18f)))
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(metrics.dp(10f)),
                verticalArrangement = Arrangement.spacedBy(metrics.dp(10f))
            ) {
                items(quran.suras, key = { it.n }) { sura ->
                    SuraTile(
                        sura = sura,
                        metrics = metrics,
                        colors = colors,
                        fontFamily = fontFamily,
                        focusRequester = if (sura.n == quran.suras.first().n) firstTile else null,
                        onClick = { onOpenSura(sura.n) }
                    )
                }
            }
            RequestFocusOnStart(firstTile)
            if (showReaderControls) {
                Spacer(Modifier.height(metrics.dp(14f)))
                DeenReaderControls(ui = ui, metrics = metrics)
            }
            Spacer(Modifier.height(metrics.dp(12f)))
            DeenSourceLine(
                text = AnnotatedString(DeenSource.QURAN),
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily
            )
        }
    }
}

@Composable
private fun SuraTile(
    sura: Sura,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(metrics.dp(10f))
    TvRow(
        onClick = onClick,
        focusRequester = focusRequester,
        modifier = Modifier.fillMaxWidth().height(metrics.dp(132f))
    ) { focused ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (focused) colors.rowFocusedBackground else Color.Transparent, shape)
                .border(
                    width = metrics.dp(if (focused) 3f else 1f),
                    color = when {
                        focused -> colors.focusRing
                        else -> colors.divider
                    },
                    shape = shape
                )
                .padding(horizontal = metrics.dp(14f), vertical = metrics.dp(12f)),
            verticalArrangement = Arrangement.spacedBy(metrics.dp(4f))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(metrics.dp(8f))
            ) {
                BasicText(
                    text = DeenNumbers.digits(sura.n),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = metrics.sp(DeenType.TILE_META),
                        color = colors.accent
                    )
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = sura.type.arabicLabel,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = metrics.sp(DeenType.TILE_META),
                        color = colors.muted
                    )
                )
            }
            BasicText(
                text = sura.name,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.TILE_NAME),
                    color = colors.text
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            BasicText(
                text = DeenNumbers.ayahs(sura.ayas),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.TILE_META),
                    color = colors.muted
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * One page, filling the screen. No chrome but the source line, and the page number only when the
 * reader setting asks for it.
 */
@Composable
private fun QuranPageScreen(
    quran: QuranText,
    pageNumber: Int,
    metrics: DeenMetrics,
    ui: DeenReaderUiState,
    highlight: AyahRef?,
    onPage: (Int) -> Unit,
    onBack: () -> Unit
) {
    val colors = ui.colors
    val fontFamily = ui.fontFamily
    val focusRequester = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { metrics.dp(260f).roundToPx() }

    val page = remember(quran, pageNumber) { quran.page(pageNumber) }
    // The ayah marker is not a fixed size any more: it is built from the same
    // fitted size as the page, so it grows on a short page and shrinks on a
    // dense one, and it never reads as a speck beside the verse. It is set a
    // touch under the verse size and in the verse colour, because a muted gold
    // at a small size was the thing that made it invisible on a TV.
    val bodyFor: (Float) -> AnnotatedString = { size ->
        buildPageText(
            page = page,
            markerSize = metrics.sp(size * DeenType.MARKER_SCALE),
            markerColor = colors.text,
            highlight = highlight,
            highlightColor = colors.badgeBackground
        )
    }

    LaunchedEffect(pageNumber) { scroll.scrollTo(0) }
    RequestFocusOnStart(focusRequester)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    DeenPaging.NEXT_KEY -> {
                        if (pageNumber < quran.pageCount) onPage(pageNumber + 1)
                        true
                    }
                    DeenPaging.PREVIOUS_KEY -> {
                        if (pageNumber > 1) onPage(pageNumber - 1)
                        true
                    }
                    Key.DirectionDown -> {
                        scope.launch { scroll.animateScrollBy(stepPx.toFloat()) }
                        true
                    }
                    Key.DirectionUp -> {
                        scope.launch { scroll.animateScrollBy(-stepPx.toFloat()) }
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                // A real margin on all four sides: the fit is measured against
                // this inner box, so a page that fills the screen still cannot
                // touch or cross an edge.
                .padding(
                    horizontal = metrics.dp(DEEN_PAGE_MARGIN),
                    vertical = metrics.dp(DEEN_PAGE_MARGIN),
                )
        ) {
            // The block is centred in the well rather than hung from the top, so a
            // short page reads as a page instead of a fragment at the top of a
            // blank screen; a long page still scrolls, because minHeight is the
            // viewport and the content can outgrow it.
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                val widthPx = constraints.maxWidth
                val heightPx = constraints.maxHeight
                // The largest size at which this page fits the well whole. A
                // mushaf page is one page on one screen: a short page earns a
                // big face, the densest page earns a small one, and neither
                // leaves a band of empty screen under it.
                // Both dimensions are constraints, not just the height: the
                // largest size that fits the inner box wins, and a page that
                // would need more lines than the box allows steps down.
                val fitted = remember(page, widthPx, heightPx, fontFamily, highlight) {
                    var chosen = DeenType.AYAH_FIT_MIN
                    var size = DeenType.AYAH_FIT_MAX
                    while (size >= DeenType.AYAH_FIT_MIN) {
                        val laid = measurer.measure(
                            text = bodyFor(size),
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = metrics.sp(size),
                                lineHeight = metrics.sp(size * DeenType.LINE_HEIGHT_AYAH),
                            ),
                            constraints = androidx.compose.ui.unit.Constraints(maxWidth = widthPx),
                        )
                        if (laid.size.height <= heightPx) {
                            chosen = size
                            break
                        }
                        size -= 2f
                    }
                    chosen
                }
                Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = maxHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    BasicText(
                        text = bodyFor(fitted),
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = metrics.sp(fitted),
                            lineHeight = metrics.sp(fitted * DeenType.LINE_HEIGHT_AYAH),
                            color = colors.text,
                            textAlign = TextAlign.Start
                        )
                    )
                }
            }
            if (ui.showPageNumber) {
                Spacer(Modifier.height(metrics.dp(6f)))
                BasicText(
                    text = DeenNumbers.digits(page.number),
                    modifier = Modifier.fillMaxWidth(),
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = metrics.sp(DeenType.META),
                        color = colors.muted,
                        textAlign = TextAlign.Center
                    )
                )
            }

        }
    }
}

/**
 * The page as one string: every ayah verbatim, then its number in an ornamental marker.
 *
 * One text run is what keeps the flow right. Splitting per ayah into separate rows would let each
 * ayah start its own line, which is not how a page reads.
 */
private fun buildPageText(
    page: QuranPage,
    markerSize: TextUnit,
    markerColor: Color,
    highlight: AyahRef?,
    highlightColor: Color
): AnnotatedString = buildAnnotatedString {
    page.ayahs.forEachIndexed { index, ayah ->
        if (index > 0) append(' ')
        val marked = highlight != null && highlight.sura == ayah.sura && highlight.aya == ayah.aya
        if (marked) {
            withStyle(SpanStyle(background = highlightColor)) { append(ayah.text) }
        } else {
            append(ayah.text)
        }
        append(' ')
        // One rosette, not two. U+FD3F and U+FD3E are two separate ornament
        // glyphs, so the number sat between two rosettes; U+06DD is the end of
        // ayah sign, which Amiri Quran draws as a single rosette with the
        // number inside it, the way a printed mushaf reads.
        withStyle(SpanStyle(fontSize = markerSize, color = markerColor)) {
            append('\u06DD')
            append(DeenNumbers.markerDigits(ayah.aya))
        }
    }
}

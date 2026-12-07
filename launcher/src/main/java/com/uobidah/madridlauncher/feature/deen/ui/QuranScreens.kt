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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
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
    onExit: () -> Unit,
    preferences: DeenReaderPreferences? = null,
    showReaderControls: Boolean = true,
    highlight: AyahRef? = null,
    /** صفحة تفتح عليها الشاشة. null = فهرس السور، وده اللي المصحف بيفتح عليه. */
    initialPage: Int? = null,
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

    var pageNumber by remember { mutableStateOf<Int?>(initialPage) }
    // the root holds focus whenever nothing inside does, so Back always has somewhere to land
    val rootFocus = remember { FocusRequester() }

    BoxWithConstraints(modifier.fillMaxSize().background(ui.colors.background)) {
        val metrics = rememberDeenMetrics()
        val colors = ui.colors
        val fontFamily = ui.fontFamily
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(rootFocus)
                    .focusable()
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
                    QuranLoadState.Loading -> DeenLoadingState(
                        metrics = metrics,
                        colors = colors,
                        fontFamily = fontFamily
                    )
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
                .width(metrics.readingColumn)
                .fillMaxHeight()
                .padding(vertical = metrics.dp(36f))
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
            if (quran.suras.isEmpty()) {
                DeenEmptyState(
                    title = "لا سور في المصحف",
                    subtitle = null,
                    metrics = metrics,
                    colors = colors,
                    fontFamily = fontFamily,
                    modifier = Modifier.weight(1f)
                )
            } else {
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
            }
            if (showReaderControls) {
                Spacer(Modifier.height(metrics.dp(14f)))
                DeenReaderControls(ui = ui, metrics = metrics)
            }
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
                if (sura.type.arabicLabel.isNotEmpty()) {
                    BasicText(
                        text = sura.type.arabicLabel,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = metrics.sp(DeenType.TILE_META),
                            color = colors.muted
                        )
                    )
                }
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
    val body = remember(page, fontFamily, colors, highlight) {
        buildPageText(
            page = page,
            markerSize = metrics.sp(DeenType.AYAH_NUMBER),
            markerColor = colors.ayahMarker,
            highlight = highlight,
            highlightColor = colors.badgeBackground
        )
    }

    LaunchedEffect(pageNumber) { scroll.scrollTo(0) }
    RequestFocusOnStart(focusRequester)
    val pageTaps = rememberDeenPageTaps(
        onNext = { if (pageNumber < quran.pageCount) onPage(pageNumber + 1) },
        onPrevious = { if (pageNumber > 1) onPage(pageNumber - 1) }
    )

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
            .focusable()
            .then(pageTaps),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            // The page owns the screen: the reading column was 71% of the width, so
            // the text sat in a narrow strip with a margin on both sides. The mushaf
            // page is the one surface with no side furniture, so it takes the width
            // and lets fitPageSize spend it on a bigger hand.
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = metrics.dp(52f), vertical = metrics.dp(30f))
        ) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // مقاس واحد لكل الصفحات كان بيخلي صفحة الفاتحة (٧ آيات) تاخد
                // شريط رفيع فوق و86% فراغ. المقاس بيتظبط لكل صفحة: أكبر مقاس
                // لسه قاعد في ارتفاع وعرض الصفحة.
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val availW = with(density) { maxWidth.toPx() }
                val availH = with(density) { maxHeight.toPx() }
                val fitted = remember(body, availW, availH, fontFamily, colors.text) {
                    fitPageSize(measurer, body, fontFamily, colors.text, availW, availH)
                }
                Box(modifier = Modifier.fillMaxSize().verticalScroll(scroll)) {
                    BasicText(
                        text = body,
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
 * أكبر مقاس خط تخشى فيه الصفحة كلها في المستطيل المتاح.
 *
 * بحث نصفي على المقاس، والقياس بـ[TextMeasurer] بنفس الستايل اللي هيترسم بيه،
 * فالناتج مش تقدير: نفس المحرك هو اللي بيقول لأ.
 */
private fun fitPageSize(
    measurer: TextMeasurer,
    body: AnnotatedString,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    color: Color,
    availW: Float,
    availH: Float
): Float {
    val base = DeenType.AYAH
    var lo = base * 0.6f
    var hi = base * 3.2f
    var best = lo
    val width = availW.toInt().coerceAtLeast(1)
    repeat(12) {
        val mid = (lo + hi) / 2f
        val res = measurer.measure(
            text = body,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = mid.sp,
                lineHeight = (mid * DeenType.LINE_HEIGHT_AYAH).sp,
                color = color,
                textAlign = TextAlign.Start
            ),
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = width)
        )
        if (res.size.height <= availH * 0.98f) {
            best = mid
            lo = mid
        } else {
            hi = mid
        }
    }
    return best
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
        withStyle(SpanStyle(fontSize = markerSize, color = markerColor)) {
            append('\uFD3F')
            append(DeenNumbers.digits(ayah.aya))
            append('\uFD3E')
        }
    }
}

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.feature.deen.data.AssetManagerDeenAssets
import com.uobidah.madridlauncher.feature.deen.data.DeenContent
import com.uobidah.madridlauncher.feature.deen.model.AdhkarBook
import com.uobidah.madridlauncher.feature.deen.model.AdhkarChapter
import com.uobidah.madridlauncher.feature.deen.model.Dhikr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the adhkar section currently is: index, one chapter, or one dhikr. */
sealed interface AdhkarRoute {
    data class Index(val occasionId: String?) : AdhkarRoute
    data class Chapter(val chapterId: String, val occasionId: String?) : AdhkarRoute
    data class Dhikr(val chapterId: String, val itemIndex: Int, val occasionId: String?) : AdhkarRoute
}

private sealed interface AdhkarLoadState {
    object Loading : AdhkarLoadState
    data class Ready(val book: AdhkarBook) : AdhkarLoadState
    object Failed : AdhkarLoadState
}

/**
 * حصن المسلم: index → chapter → dhikr, one implementation for both drawer entries.
 *
 * @param initialOccasionId the occasion the index opens on; null selects «الكل».
 */
@Composable
fun AdhkarSection(
    initialOccasionId: String? = null,
    onExit: () -> Unit,
    preferences: DeenReaderPreferences? = null,
    showReaderControls: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val assets = remember(context) { context.assets }
    val catalog = remember(assets) { DeenFonts.catalog(assets) }
    val ui = rememberDeenReaderUiState(preferences, catalog)
    val source = remember(assets) { AssetManagerDeenAssets(assets) }

    val load by produceState<AdhkarLoadState>(AdhkarLoadState.Loading, source) {
        value = withContext(Dispatchers.IO) {
            try {
                AdhkarLoadState.Ready(DeenContent.adhkar(source))
            } catch (t: Throwable) {
                AdhkarLoadState.Failed
            }
        }
    }

    var route by remember { mutableStateOf<AdhkarRoute>(AdhkarRoute.Index(initialOccasionId)) }
    // الشاشة اللي بتفتح على «الصباح والمساء» لازم تفتح على الفصل نفسه، مش على
    // الفهرس وعليه شريحة مختارة. الفهرس بيفضل للدخول من غير مناسبة.
    var landedOnChapter by remember { mutableStateOf(false) }
    // the root holds focus whenever nothing inside does, so Back always has somewhere to land
    LaunchedEffect(load) {
        val ready = load as? AdhkarLoadState.Ready ?: return@LaunchedEffect
        if (landedOnChapter || initialOccasionId == null) return@LaunchedEffect
        val first = ready.book.chapters(initialOccasionId).firstOrNull() ?: return@LaunchedEffect
        route = AdhkarRoute.Chapter(first.id, initialOccasionId)
        landedOnChapter = true
    }
    val rootFocus = remember { FocusRequester() }

    fun goBack() {
        route = when (val current = route) {
            is AdhkarRoute.Index -> {
                onExit()
                current
            }
            is AdhkarRoute.Chapter -> AdhkarRoute.Index(current.occasionId)
            is AdhkarRoute.Dhikr -> AdhkarRoute.Chapter(current.chapterId, current.occasionId)
        }
    }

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
                            goBack()
                            true
                        } else {
                            false
                        }
                    }
            ) {
                when (val current = route) {
                    is AdhkarRoute.Index -> when (val state = load) {
                        is AdhkarLoadState.Ready -> AdhkarIndex(
                            book = state.book,
                            occasionId = current.occasionId,
                            metrics = metrics,
                            ui = ui,
                            showReaderControls = showReaderControls,
                            onOccasion = { occasion -> route = AdhkarRoute.Index(occasion) },
                            onChapter = { chapterId -> route = AdhkarRoute.Chapter(chapterId, current.occasionId) },
                            onBack = { goBack() }
                        )
                        is AdhkarLoadState.Failed -> DeenEmptyState(
                            title = "تعذّر تحميل الأذكار",
                            subtitle = "أعد تشغيل التطبيق",
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily
                        )
                        AdhkarLoadState.Loading -> DeenLoadingState(
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily
                        )
                    }
                    is AdhkarRoute.Chapter -> when (val state = load) {
                        is AdhkarLoadState.Ready -> AdhkarChapterScreen(
                            book = state.book,
                            chapterId = current.chapterId,
                            occasionId = current.occasionId,
                            metrics = metrics,
                            ui = ui,
                            onOpenDhikr = { index ->
                                route = AdhkarRoute.Dhikr(current.chapterId, index, current.occasionId)
                            },
                            onBack = { goBack() }
                        )
                        is AdhkarLoadState.Failed -> DeenEmptyState(
                            title = "تعذّر تحميل الأذكار",
                            subtitle = "أعد تشغيل التطبيق",
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily
                        )
                        AdhkarLoadState.Loading -> DeenLoadingState(
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily
                        )
                    }
                    is AdhkarRoute.Dhikr -> when (val state = load) {
                        is AdhkarLoadState.Ready -> AdhkarDhikrScreen(
                            book = state.book,
                            chapterId = current.chapterId,
                            itemIndex = current.itemIndex,
                            metrics = metrics,
                            ui = ui,
                            onSelectItem = { index ->
                                route = AdhkarRoute.Dhikr(current.chapterId, index, current.occasionId)
                            }
                        )
                        is AdhkarLoadState.Failed -> DeenEmptyState(
                            title = "تعذّر تحميل الأذكار",
                            subtitle = "أعد تشغيل التطبيق",
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily
                        )
                        AdhkarLoadState.Loading -> DeenLoadingState(
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdhkarIndex(
    book: AdhkarBook,
    occasionId: String?,
    metrics: DeenMetrics,
    ui: DeenReaderUiState,
    showReaderControls: Boolean,
    onOccasion: (String?) -> Unit,
    onChapter: (String) -> Unit,
    onBack: () -> Unit
) {
    val colors = ui.colors
    val fontFamily = ui.fontFamily
    val chapters = book.chapters(occasionId)
    val firstRow = remember { FocusRequester() }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .width(metrics.readingColumn)
                .fillMaxHeight()
                .padding(vertical = metrics.dp(36f))
        ) {
            DeenHeader(
                title = "حصن المسلم",
                subtitle = "من أذكار الكتاب والسنة",
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily,
                onBack = onBack
            )
            Spacer(Modifier.height(metrics.dp(20f)))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(metrics.dp(12f))
            ) {
                item(key = "all") {
                    DeenChip(
                        label = "الكل",
                        selected = occasionId == null,
                        metrics = metrics,
                        colors = colors,
                        fontFamily = fontFamily,
                        onClick = { onOccasion(null) }
                    )
                }
                items(book.occasions, key = { it.id }) { occasion ->
                    DeenChip(
                        label = occasion.label,
                        selected = occasionId == occasion.id,
                        metrics = metrics,
                        colors = colors,
                        fontFamily = fontFamily,
                        onClick = { onOccasion(occasion.id) }
                    )
                }
            }
            Spacer(Modifier.height(metrics.dp(18f)))
            if (chapters.isEmpty()) {
                DeenEmptyState(
                    title = "لا أبواب في هذا القسم",
                    subtitle = null,
                    metrics = metrics,
                    colors = colors,
                    fontFamily = fontFamily,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(metrics.dp(8f))
                ) {
                    itemsIndexed(chapters, key = { _, chapter -> chapter.id }) { index, chapter ->
                        ChapterRow(
                            chapter = chapter,
                            itemCount = book.itemsOf(chapter.id).size,
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily,
                            focusRequester = if (index == 0) firstRow else null,
                            onClick = { onChapter(chapter.id) }
                        )
                    }
                }
                RequestFocusOnStart(firstRow)
            }
            if (showReaderControls) {
                Spacer(Modifier.height(metrics.dp(14f)))
                DeenReaderControls(ui = ui, metrics = metrics)
            }
            Spacer(Modifier.height(metrics.dp(12f)))
            DeenSourceLine(
                text = AnnotatedString(DeenSource.ADHKAR),
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily
            )
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: AdhkarChapter,
    itemCount: Int,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(metrics.dp(10f))
    TvRow(
        onClick = onClick,
        focusRequester = focusRequester,
        modifier = Modifier.fillMaxWidth().height(metrics.dp(96f))
    ) { focused ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(if (focused) colors.rowFocusedBackground else androidx.compose.ui.graphics.Color.Transparent, shape)
                .border(
                    width = metrics.dp(if (focused) 3f else 0f),
                    color = if (focused) colors.focusRing else androidx.compose.ui.graphics.Color.Transparent,
                    shape = shape
                )
                .padding(horizontal = metrics.dp(18f)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.dp(16f))
        ) {
            BasicText(
                text = DeenNumbers.digits(chapter.n),
                modifier = Modifier.width(metrics.dp(64f)),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.PREVIEW),
                    color = colors.muted
                )
            )
            BasicText(
                text = chapter.titlePlain,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.CHAPTER_ROW_TITLE),
                    color = colors.text
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            BasicText(
                text = DeenNumbers.chapterItems(itemCount),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.META),
                    color = colors.muted
                )
            )
        }
    }
}

@Composable
private fun AdhkarChapterScreen(
    book: AdhkarBook,
    chapterId: String,
    occasionId: String?,
    metrics: DeenMetrics,
    ui: DeenReaderUiState,
    onOpenDhikr: (Int) -> Unit,
    onBack: () -> Unit
) {
    val colors = ui.colors
    val fontFamily = ui.fontFamily
    val chapter = book.chapter(chapterId)
    val items = book.itemsOf(chapterId)
    val firstRow = remember { FocusRequester() }
    // a chapter id the book does not carry draws nothing, never a header with no name
    if (chapter == null) {
        DeenEmptyState(
            title = "مفيش الباب ده",
            subtitle = null,
            metrics = metrics,
            colors = colors,
            fontFamily = fontFamily
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .width(metrics.readingColumn)
                .fillMaxHeight()
                .padding(vertical = metrics.dp(36f))
        ) {
            DeenHeader(
                title = chapter.title,
                subtitle = book.chapterOccasionLabel(chapter),
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily,
                onBack = onBack
            )
            Spacer(Modifier.height(metrics.dp(18f)))
            if (items.isEmpty()) {
                DeenEmptyState(
                    title = "لا أذكار في هذا الباب",
                    subtitle = null,
                    metrics = metrics,
                    colors = colors,
                    fontFamily = fontFamily,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(metrics.dp(8f))
                ) {
                    itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
                        DhikrRow(
                            dhikr = item,
                            index = index,
                            metrics = metrics,
                            colors = colors,
                            fontFamily = fontFamily,
                            focusRequester = if (index == 0) firstRow else null,
                            onClick = { onOpenDhikr(index) }
                        )
                    }
                }
                RequestFocusOnStart(firstRow)
            }
            Spacer(Modifier.height(metrics.dp(12f)))
            DeenSourceLine(
                text = AnnotatedString(DeenSource.ADHKAR),
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily
            )
        }
    }
}

@Composable
private fun DhikrRow(
    dhikr: Dhikr,
    index: Int,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    focusRequester: FocusRequester?,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(metrics.dp(10f))
    TvRow(
        onClick = onClick,
        focusRequester = focusRequester,
        modifier = Modifier.fillMaxWidth()
    ) { focused ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = metrics.dp(120f))
                .background(if (focused) colors.rowFocusedBackground else androidx.compose.ui.graphics.Color.Transparent, shape)
                .border(
                    width = metrics.dp(if (focused) 3f else 0f),
                    color = if (focused) colors.focusRing else androidx.compose.ui.graphics.Color.Transparent,
                    shape = shape
                )
                .padding(horizontal = metrics.dp(18f), vertical = metrics.dp(14f)),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(metrics.dp(14f))
        ) {
            BasicText(
                text = DeenNumbers.digits(index + 1),
                modifier = Modifier.width(metrics.dp(52f)),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.META),
                    color = colors.muted
                )
            )
            BasicText(
                text = dhikr.text,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.PREVIEW),
                    lineHeight = metrics.sp(DeenType.PREVIEW * DeenType.LINE_HEIGHT_PREVIEW),
                    color = colors.text,
                    textAlign = TextAlign.Start
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (dhikr.repeat.showsBadge) {
                DeenBadge(
                    label = dhikr.repeat.label.orEmpty(),
                    metrics = metrics,
                    colors = colors,
                    fontFamily = fontFamily
                )
            }
        }
    }
}

/**
 * One dhikr, full text. Nothing competes with it: no header, no badge, no chrome but the source
 * line. D-pad moves within the chapter and stops at its edges.
 */
@Composable
private fun AdhkarDhikrScreen(
    book: AdhkarBook,
    chapterId: String,
    itemIndex: Int,
    metrics: DeenMetrics,
    ui: DeenReaderUiState,
    onSelectItem: (Int) -> Unit
) {
    val colors = ui.colors
    val fontFamily = ui.fontFamily
    val items = book.itemsOf(chapterId)
    if (items.isEmpty()) {
        DeenEmptyState(
            title = "لا أذكار في هذا الباب",
            subtitle = null,
            metrics = metrics,
            colors = colors,
            fontFamily = fontFamily
        )
        return
    }
    val index = itemIndex.coerceIn(0, items.size - 1)
    val dhikr = items[index]
    val focusRequester = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { metrics.dp(240f).roundToPx() }

    LaunchedEffect(index) { scroll.scrollTo(0) }
    RequestFocusOnStart(focusRequester)
    val dhikrTaps = rememberDeenPageTaps(
        onNext = { if (index + 1 < items.size) onSelectItem(index + 1) },
        onPrevious = { if (index > 0) onSelectItem(index - 1) }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    DeenPaging.NEXT_KEY -> {
                        if (index + 1 < items.size) onSelectItem(index + 1)
                        true
                    }
                    DeenPaging.PREVIOUS_KEY -> {
                        if (index > 0) onSelectItem(index - 1)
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
            .then(dhikrTaps),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .width(metrics.readingColumn)
                .fillMaxHeight()
                .padding(vertical = metrics.dp(40f))
        ) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BasicText(
                        text = dhikr.text,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            fontSize = metrics.sp(DeenType.MATN),
                            lineHeight = metrics.sp(DeenType.MATN * DeenType.LINE_HEIGHT_MATN),
                            color = colors.text,
                            textAlign = TextAlign.Start
                        )
                    )
                    // a dhikr the asset gives no reference for ends at its text, with no blank line
                    if (dhikr.reference.isNotBlank()) {
                        Spacer(Modifier.height(metrics.dp(24f)))
                        BasicText(
                            text = dhikr.reference,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = metrics.sp(DeenType.REFERENCE),
                                color = colors.muted,
                                textAlign = TextAlign.Start
                            )
                        )
                    }
                    if (dhikr.repeat.count != null && !dhikr.repeat.inText && dhikr.repeat.label != null) {
                        Spacer(Modifier.height(metrics.dp(18f)))
                        BasicText(
                            text = dhikr.repeat.label.orEmpty(),
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontSize = metrics.sp(DeenType.PREVIEW),
                                color = colors.accent
                            )
                        )
                    }
                }
            }
            Spacer(Modifier.height(metrics.dp(12f)))
            DeenSourceLine(
                text = AnnotatedString(DeenSource.ADHKAR),
                metrics = metrics,
                colors = colors,
                fontFamily = fontFamily
            )
        }
    }
}

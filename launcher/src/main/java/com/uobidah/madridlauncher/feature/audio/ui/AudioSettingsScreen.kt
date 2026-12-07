package com.uobidah.madridlauncher.feature.audio.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.feature.audio.AlertAudioFiles
import com.uobidah.madridlauncher.feature.audio.AlertAudioSettings
import com.uobidah.madridlauncher.feature.audio.AlertSlot
import com.uobidah.madridlauncher.feature.audio.AlertSound
import com.uobidah.madridlauncher.feature.prayer.AdhanSchedule
import com.uobidah.madridlauncher.feature.audio.PrayerName
import com.uobidah.madridlauncher.feature.prayer.ui.PrayerCardNightColors
import com.uobidah.madridlauncher.feature.prayer.ui.PrayerCardScale

/**
 * Notification sounds, in the shape the user picked (design B):
 *
 * - the defaults said once, as one slim line per slot, above everything they govern;
 * - five prayer cards, each with its adhan time, and the slots that carry an override;
 * - the selected prayer's three rows, the only place that takes the accent focus border.
 *
 * A row that still matches the default writes nothing next to its name, and no name here is
 * invented: the sound library is read from the build, so it is empty until the build ships one.
 */
@Composable
fun AudioSettingsScreen(
    settings: AlertAudioSettings,
    library: List<AlertSound.Resource>,
    onSettingsChange: (AlertAudioSettings) -> Unit,
    modifier: Modifier = Modifier,
    scale: PrayerCardScale = PrayerCardScale.One,
    adhanTimes: Map<PrayerName, String> = emptyMap()
) {
    val m = scale
    val colors = PrayerCardNightColors
    var selected by remember { mutableStateOf(PrayerName.entries.first()) }
    var focus by remember { mutableStateOf<AlertFocus>(AlertFocus.Card(selected)) }
    var editor by remember { mutableStateOf<AlertEditor?>(null) }
    var pendingFileFor by remember { mutableStateOf<AlertEditor?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pendingFileFor
        pendingFileFor = null
        if (uri != null && target != null) {
            // the grant has to outlive the picker, or the file is unreadable after a restart
            AlertAudioFiles.takePersistable(context, uri)
            val chosen = AlertSound.File(uri.toString())
            if (!AlertAudioFiles.isReadable(context, chosen.uri)) {
                fileError = "الملف مش مقروء، اختار ملف تاني"
            } else {
                fileError = null
                onSettingsChange(
                    if (target.prayer == null) settings.withDefault(target.slot, chosen)
                    else settings.withOverride(target.prayer, target.slot, chosen)
                )
                editor = null
            }
        }
    }
    val requester = remember { FocusRequester() }

    val onMove: (Int) -> Unit = { step ->
        val next = atFlat(flatIndex(focus) + step)
        focus = next
        if (next is AlertFocus.Card) selected = next.prayer
    }
    val onSide: (Int) -> Unit = { step ->
        val range = sectionRange(focus)
        val next = atFlat((flatIndex(focus) + step).coerceIn(range.first, range.last))
        focus = next
        if (next is AlertFocus.Card) selected = next.prayer
    }
    val onActivate: () -> Unit = {
        when (val f = focus) {
            is AlertFocus.Card -> {
                selected = f.prayer
                focus = AlertFocus.Row(PRAYER_SLOTS.first())
            }
            is AlertFocus.Row -> editor = AlertEditor(selected, f.slot)
            is AlertFocus.Default -> {
                // the line shows one sound; OK edits that sound's own owner, never the other one
                val line = slotLine(context, settings, selected, f.slot)
                editor = AlertEditor(if (line.fromPrayer) selected else null, f.slot)
            }
            is AlertFocus.Daily -> editor = AlertEditor(null, f.slot)
        }
    }

    LaunchedEffect(editor) { if (editor == null) requester.requestFocus() }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier
                .fillMaxSize()
                .background(colors.background)
                .focusRequester(requester)
                .focusable()
                .onKeyEvent { event ->
                    // the picker is a screen of its own: it takes the keys while it is open
                    if (editor != null) return@onKeyEvent false
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> { onMove(1); true }
                        Key.DirectionUp -> { onMove(-1); true }
                        // in a right-to-left screen the left arrow walks towards the next item
                        Key.DirectionLeft -> { onSide(1); true }
                        Key.DirectionRight -> { onSide(-1); true }
                        Key.DirectionCenter, Key.Enter -> { onActivate(); true }
                        // the picker owns Back while it is open, so Back here only leaves the page
                        Key.Back -> false
                        else -> false
                    }
                }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = m.dp(AlertLayout.SIDE), vertical = m.dp(AlertLayout.TOP))
            ) {
                BasicText(
                    "أصوات التنبيهات",
                    style = TextStyle(
                        color = colors.text,
                        fontSize = m.sp(AlertLayout.TITLE),
                        fontWeight = FontWeight.Bold
                    )
                )
                Spacer(Modifier.height(m.dp(AlertLayout.GAP_TITLE_STRIP)))
                DefaultsStrip(
                    settings = settings,
                    prayer = selected,
                    slots = PRAYER_SLOTS,
                    caption = "اللي هيشتغل في صلاة " + selected.arabic,
                    focus = focus,
                    m = m
                )
                Spacer(Modifier.height(m.dp(AlertLayout.GAP_STRIPS)))
                DefaultsStrip(
                    settings = settings,
                    prayer = null,
                    slots = DAILY_SLOTS,
                    caption = "تنبيهات الأذكار",
                    focus = focus,
                    m = m
                )
                Spacer(Modifier.height(m.dp(AlertLayout.GAP_STRIP_CARDS)))
                PrayerCardsRow(
                    selected = selected,
                    settings = settings,
                    adhanTimes = adhanTimes,
                    m = m
                )
                Spacer(Modifier.height(m.dp(AlertLayout.GAP_CARDS_PANEL)))
                SlotPanel(settings = settings, prayer = selected, focus = focus, m = m)
                Spacer(Modifier.weight(1f))
                HintBar(m = m)
            }

            editor?.let { open ->
                AlertPickerPage(
                    title = open.title(),
                    library = library,
                    minutes = if (open.slot == AlertSlot.IQAMA) settings.iqamaDelayMinutes else null,
                    stepper = open.slot == AlertSlot.IQAMA,
                    fileError = fileError,
                    onMinutes = { onSettingsChange(settings.withIqamaDelay(it)) },
                    onPick = { sound ->
                        onSettingsChange(
                            if (open.prayer == null) settings.withDefault(open.slot, sound)
                            else settings.withOverride(open.prayer, open.slot, sound)
                        )
                        editor = null
                    },
                    onPickFile = {
                        fileError = null
                        pendingFileFor = open
                        filePicker.launch(arrayOf("audio/*"))
                    },
                    onDismiss = { editor = null },
                    m = m
                )
            }
        }
    }
}

// ---------------------------------------------------------------- geometry, in canvas units

private object AlertLayout {
    const val SIDE = 110f
    const val TOP = 56f
    const val TITLE = 36f
    const val CAPTION = 20f
    const val GAP_TITLE_STRIP = 24f
    const val STRIP_HEIGHT = 92f
    const val STRIP_LABEL = 24f
    const val STRIP_VALUE = 20f
    const val STRIP_GLYPH = 27f
    const val GAP_STRIPS = 20f
    const val GAP_STRIP_CARDS = 38f
    const val CARD_HEIGHT = 170f
    const val CARD_GAP = 16f
    const val CARD_NAME = 32f
    const val CARD_TIME = 26f
    const val CARD_MARK = 19f
    const val CARD_MARK_GLYPH = 20f
    const val SELECT_BAR = 6f
    const val GAP_CARDS_PANEL = 40f
    const val ROW_HEIGHT = 96f
    const val PICKER_ROW_HEIGHT = 120f
    // a file the user picked can be named anything; the chip keeps the row's width, not the name's
    const val CHIP_MAX_WIDTH = 420f
    const val ROW_LABEL = 30f
    const val ROW_VALUE = 22f
    const val ROW_GLYPH = 30f
    const val RULE = 1.5f
    const val RADIUS = 20f
    const val FOCUS_BORDER = 3f
    const val HINT = 20f
}

/** The card fill and the focus fill are the two palette steps above the launcher background. */
private val cardFill = Color(0xFF161C24)

/** The slots a prayer owns: each one has a default and a per-prayer override. */
private val PRAYER_SLOTS = listOf(AlertSlot.BEFORE_PRAYER, AlertSlot.ADHAN, AlertSlot.IQAMA)

/** The daily reminders: a default each, and nothing per prayer, because no prayer owns them. */
private val DAILY_SLOTS = listOf(AlertSlot.MORNING_ADHKAR, AlertSlot.EVENING_ADHKAR)

private const val builtInLabel = "صوت البرنامج الأصلي"
private const val fileLabel = "ملف من الجهاز"
private const val notSetLabel = "حدد المدة"

// ---------------------------------------------------------------- focus

private sealed interface AlertFocus {
    /** A line in the prayer-slots strip: the default for that slot. */
    data class Default(val slot: AlertSlot) : AlertFocus

    /** A line in the adhkar strip: a daily reminder with a default and no override. */
    data class Daily(val slot: AlertSlot) : AlertFocus

    data class Card(val prayer: PrayerName) : AlertFocus

    data class Row(val slot: AlertSlot) : AlertFocus
}

private const val DEFAULTS_FROM = 0
private const val DAILY_FROM = DEFAULTS_FROM + 3
private const val CARDS_FROM = DAILY_FROM + 2
private val ROWS_FROM = CARDS_FROM + PrayerName.entries.size
private const val FOCUS_COUNT = 3 + 2 + 5 + 3

private fun flatIndex(f: AlertFocus): Int = when (f) {
    is AlertFocus.Default -> DEFAULTS_FROM + PRAYER_SLOTS.indexOf(f.slot)
    is AlertFocus.Daily -> DAILY_FROM + DAILY_SLOTS.indexOf(f.slot)
    is AlertFocus.Card -> CARDS_FROM + PrayerName.entries.indexOf(f.prayer)
    is AlertFocus.Row -> ROWS_FROM + PRAYER_SLOTS.indexOf(f.slot)
}

private fun atFlat(index: Int): AlertFocus {
    val cards = PrayerName.entries
    return when (val i = index.coerceIn(0, FOCUS_COUNT - 1)) {
        in DEFAULTS_FROM until DAILY_FROM -> AlertFocus.Default(PRAYER_SLOTS[i - DEFAULTS_FROM])
        in DAILY_FROM until CARDS_FROM -> AlertFocus.Daily(DAILY_SLOTS[i - DAILY_FROM])
        in CARDS_FROM until ROWS_FROM -> AlertFocus.Card(cards[i - CARDS_FROM])
        else -> AlertFocus.Row(PRAYER_SLOTS[i - ROWS_FROM])
    }
}

private fun sectionRange(f: AlertFocus): IntRange {
    val cards = PrayerName.entries.size
    return when (f) {
        is AlertFocus.Default -> DEFAULTS_FROM until DAILY_FROM
        is AlertFocus.Daily -> DAILY_FROM until CARDS_FROM
        is AlertFocus.Card -> CARDS_FROM until CARDS_FROM + cards
        is AlertFocus.Row -> ROWS_FROM until ROWS_FROM + PRAYER_SLOTS.size
    }
}

// ---------------------------------------------------------------- the defaults strip

@Composable
private fun DefaultsStrip(
    settings: AlertAudioSettings,
    prayer: PrayerName?,
    slots: List<AlertSlot>,
    caption: String,
    focus: AlertFocus,
    m: PrayerCardScale
) {
    val colors = PrayerCardNightColors
    Column(Modifier.fillMaxWidth()) {
        BasicText(
            // the strip is what will actually play, so the caption says what it is about
            caption,
            modifier = Modifier.padding(bottom = m.dp(10f)),
            style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.CAPTION))
        )
        Rule(m)
        Row(
            Modifier
                .fillMaxWidth()
                .height(m.dp(AlertLayout.STRIP_HEIGHT))
        ) {
            slots.forEachIndexed { index, slot ->
                if (index > 0) VerticalRule(m)
                val focused = when (focus) {
                    is AlertFocus.Default -> prayer != null && focus.slot == slot
                    is AlertFocus.Daily -> prayer == null && focus.slot == slot
                    else -> false
                }
                DefaultSegment(
                    slot = slot,
                    settings = settings,
                    prayer = prayer,
                    focused = focused,
                    modifier = Modifier.weight(1f),
                    m = m
                )
            }
        }
        Rule(m)
    }
}

@Composable
private fun DefaultSegment(
    slot: AlertSlot,
    settings: AlertAudioSettings,
    prayer: PrayerName?,
    focused: Boolean,
    modifier: Modifier,
    m: PrayerCardScale
) {
    val colors = PrayerCardNightColors
    val context = LocalContext.current
    val line = slotLine(context, settings, prayer, slot)
    Row(
        modifier
            .fillMaxSize()
            .padding(horizontal = m.dp(26f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End
    ) {
        Column(horizontalAlignment = Alignment.End) {
            BasicText(
                stripLabel(slot),
                style = TextStyle(
                    color = colors.text,
                    fontSize = m.sp(AlertLayout.STRIP_LABEL),
                    fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal
                )
            )
            Spacer(Modifier.height(m.dp(4f)))
            BasicText(
                line.value,
                style = TextStyle(
                    // a sound this prayer owns is said in the accent, so the line is never read as the default
                    color = if (focused || line.fromPrayer) colors.accent else colors.muted,
                    fontSize = m.sp(AlertLayout.STRIP_VALUE)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(m.dp(16f)))
        AlertGlyph(glyphFor(slot), if (focused) colors.accent else colors.muted, AlertLayout.STRIP_GLYPH, colors.background, m)
    }
}

private fun stripLabel(slot: AlertSlot): String = when (slot) {
    // the lead is the card's own constant, so this line cannot keep an old number
    AlertSlot.BEFORE_PRAYER -> "قبل الصلاة بـ" + minutesLabel(AdhanSchedule.LEAD.toMinutes().toInt())
    AlertSlot.ADHAN -> "الأذان"
    AlertSlot.IQAMA -> "الإقامة بعد الأذان"
    AlertSlot.MORNING_ADHKAR -> "أذكار الصباح"
    AlertSlot.EVENING_ADHKAR -> "أذكار المساء"
}

private fun minutesLabel(minutes: Int): String = when {
    minutes == 1 -> "دقيقة واحدة"
    minutes == 2 -> "دقيقتين"
    minutes in 3..10 -> "$minutes دقائق"
    else -> "$minutes دقيقة"
}

/**
 * Everything the page says about one slot for the chosen prayer, worked out once.
 *
 * The strip and the row both read this, so the summary above can never claim a sound the row
 * below denies. [override] is the prayer's own sound, which is what the row shows; [value] is
 * what the strip shows, and it names the prayer when the sound is the prayer's.
 */
private data class SlotLine(val value: String, val override: String?, val fromPrayer: Boolean)

private fun slotLine(
    context: Context,
    settings: AlertAudioSettings,
    prayer: PrayerName?,
    slot: AlertSlot
): SlotLine {
    // no prayer means no override dimension: the daily reminders have a default and nothing above it
    val override = prayer?.let { settings.overrideSound(it, slot) }?.let { soundLabel(context, it) }
    if (override != null && prayer != null) {
        return SlotLine(prayer.arabic + ": " + override, override, true)
    }
    val value = when (slot) {
        // no iqama sound until the delay is a number, so the line shows the number that is missing
        AlertSlot.IQAMA -> settings.iqamaDelayMinutes?.let { minutesLabel(it) } ?: notSetLabel
        else -> soundLabel(context, settings.defaultSound(slot))
    }
    return SlotLine(value, null, false)
}

// ---------------------------------------------------------------- the prayer cards

@Composable
private fun PrayerCardsRow(
    selected: PrayerName,
    settings: AlertAudioSettings,
    adhanTimes: Map<PrayerName, String>,
    m: PrayerCardScale
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(m.dp(AlertLayout.CARD_HEIGHT)),
        horizontalArrangement = Arrangement.spacedBy(m.dp(AlertLayout.CARD_GAP))
    ) {
        PrayerName.entries.forEach { prayer ->
            PrayerCardTile(
                prayer = prayer,
                chosen = prayer == selected,
                time = adhanTimes[prayer],
                overridden = PRAYER_SLOTS.filter { settings.overrideSound(prayer, it) != null },
                modifier = Modifier.weight(1f),
                m = m
            )
        }
    }
}

@Composable
private fun PrayerCardTile(
    prayer: PrayerName,
    chosen: Boolean,
    time: String?,
    overridden: List<AlertSlot>,
    modifier: Modifier,
    m: PrayerCardScale
) {
    val colors = PrayerCardNightColors
    val shape = RoundedCornerShape(m.dp(AlertLayout.RADIUS))
    Box(
        modifier
            .fillMaxSize()
            .clip(shape)
            .background(if (chosen) colors.track else cardFill)
            .border(m.dp(AlertLayout.RULE), colors.border, shape)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(vertical = m.dp(24f)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BasicText(
                prayer.arabic,
                style = TextStyle(
                    color = if (chosen) colors.text else colors.muted,
                    fontSize = m.sp(AlertLayout.CARD_NAME),
                    fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal
                )
            )
            // a missing time is left out, never drawn as a dash
            time?.let {
                Spacer(Modifier.height(m.dp(12f)))
                BasicText(
                    it,
                    style = TextStyle(color = if (chosen) colors.text else colors.muted, fontSize = m.sp(AlertLayout.CARD_TIME))
                )
            }
            Spacer(Modifier.weight(1f))
            overridden.firstOrNull()?.let { slot ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        slotLabel(slot),
                        style = TextStyle(color = colors.accent, fontSize = m.sp(AlertLayout.CARD_MARK))
                    )
                    Spacer(Modifier.width(m.dp(10f)))
                    AlertGlyph(glyphFor(slot), colors.accent, AlertLayout.CARD_MARK_GLYPH, if (chosen) colors.track else cardFill, m)
                }
            }
        }
        if (chosen) {
            // chosen, not focused: a quiet mark, so the accent border means one thing on this screen
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = m.dp(10f))
                    .fillMaxWidth(0.78f)
                    .height(m.dp(AlertLayout.SELECT_BAR))
                    .clip(RoundedCornerShape(m.dp(3f)))
                    .background(colors.accent)
            )
        }
    }
}

// ---------------------------------------------------------------- the selected prayer's rows

@Composable
private fun SlotPanel(settings: AlertAudioSettings, prayer: PrayerName, focus: AlertFocus, m: PrayerCardScale) {
    val colors = PrayerCardNightColors
    val shape = RoundedCornerShape(m.dp(AlertLayout.RADIUS))
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(m.dp(AlertLayout.RULE), colors.border, shape)
    ) {
        PRAYER_SLOTS.forEachIndexed { index, slot ->
            if (index > 0) {
                Rule(m, horizontal = 24f)
            }
            SlotRow(
                slot = slot,
                prayer = prayer,
                settings = settings,
                focused = (focus as? AlertFocus.Row)?.slot == slot,
                m = m
            )
        }
    }
}

@Composable
private fun SlotRow(
    slot: AlertSlot,
    prayer: PrayerName,
    settings: AlertAudioSettings,
    focused: Boolean,
    m: PrayerCardScale
) {
    val colors = PrayerCardNightColors
    // nothing is written next to a row that still takes the default
    val context = LocalContext.current
    val value = slotLine(context, settings, prayer, slot).override
    // the iqama sound cannot be set before the delay is a number
    val enabled = settings.isEnabled(slot)
    val shape = RoundedCornerShape(m.dp(16f))
    Box(
        Modifier
            .fillMaxWidth()
            .height(m.dp(AlertLayout.ROW_HEIGHT))
            .padding(horizontal = m.dp(3f))
            .clip(shape)
            .then(
                if (focused) Modifier
                    .background(colors.track)
                    .border(m.dp(AlertLayout.FOCUS_BORDER), colors.accent, shape)
                else Modifier
            )
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = m.dp(34f)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlertGlyph(
                glyphFor(slot),
                if (focused) colors.accent else colors.muted,
                AlertLayout.ROW_GLYPH,
                if (focused) colors.track else cardFill,
                m
            )
            Spacer(Modifier.width(m.dp(26f)))
            BasicText(
                slotLabel(slot),
                style = TextStyle(
                    color = if (enabled) colors.text else colors.muted,
                    fontSize = m.sp(AlertLayout.ROW_LABEL)
                )
            )
            value?.let {
                Spacer(Modifier.width(m.dp(26f)))
                ValueChip(it, m)
            }
            Spacer(Modifier.weight(1f))
            AlertGlyph(
                AlertGlyphKind.CHEVRON_LEFT,
                if (focused) colors.accent else colors.muted,
                22f,
                if (focused) colors.track else cardFill,
                m
            )
        }
        if (focused) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(vertical = m.dp(22f))
                    .width(m.dp(6f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(m.dp(3f)))
                    .background(colors.accent)
            )
        }
    }
}

private fun slotLabel(slot: AlertSlot): String = when (slot) {
    AlertSlot.BEFORE_PRAYER -> "قبل الصلاة"
    AlertSlot.ADHAN -> "الأذان"
    AlertSlot.IQAMA -> "الإقامة"
    AlertSlot.MORNING_ADHKAR -> "أذكار الصباح"
    AlertSlot.EVENING_ADHKAR -> "أذكار المساء"
}

@Composable
private fun ValueChip(value: String, m: PrayerCardScale) {
    val colors = PrayerCardNightColors
    Box(
        Modifier
            .widthIn(max = m.dp(AlertLayout.CHIP_MAX_WIDTH))
            .clip(RoundedCornerShape(m.dp(10f)))
            .background(Color(0xFF1E262F))
            .border(m.dp(2f), colors.accent, RoundedCornerShape(m.dp(10f)))
            .padding(horizontal = m.dp(16f), vertical = m.dp(9f)),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            value,
            style = TextStyle(color = colors.accent, fontSize = m.sp(AlertLayout.ROW_VALUE)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ---------------------------------------------------------------- rules, hint bar, glyphs

@Composable
private fun Rule(m: PrayerCardScale, horizontal: Float = 0f) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = m.dp(horizontal))
            .height(m.dp(AlertLayout.RULE))
            .background(PrayerCardNightColors.border)
    )
}

@Composable
private fun VerticalRule(m: PrayerCardScale) {
    Box(
        Modifier
            .padding(vertical = m.dp(14f))
            .fillMaxHeight()
            .width(m.dp(AlertLayout.RULE))
            .background(PrayerCardNightColors.border)
    )
}

@Composable
private fun HintBar(m: PrayerCardScale) {
    val colors = PrayerCardNightColors
    Row(
        Modifier
            .fillMaxWidth()
            .height(m.dp(56f))
            .padding(bottom = m.dp(10f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KeyCap("OK", m)
        Spacer(Modifier.width(m.dp(12f)))
        BasicText("تغيير", style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.HINT)))
        Spacer(Modifier.weight(1f))
        BasicText("التنقل", style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.HINT)))
        Spacer(Modifier.width(m.dp(12f)))
        KeyCap("▲▼", m)
    }
}

@Composable
private fun KeyCap(label: String, m: PrayerCardScale) {
    val colors = PrayerCardNightColors
    Box(
        Modifier
            .clip(RoundedCornerShape(m.dp(10f)))
            .border(m.dp(2f), colors.accent, RoundedCornerShape(m.dp(10f)))
            .padding(horizontal = m.dp(12f), vertical = m.dp(6f)),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            label,
            style = TextStyle(color = colors.accent, fontSize = m.sp(AlertLayout.HINT), textAlign = TextAlign.Center)
        )
    }
}

private enum class AlertGlyphKind { CLOCK, BELL, MOON, SUN, CHEVRON_LEFT }

private fun glyphFor(slot: AlertSlot): AlertGlyphKind = when (slot) {
    AlertSlot.BEFORE_PRAYER -> AlertGlyphKind.CLOCK
    AlertSlot.ADHAN -> AlertGlyphKind.BELL
    AlertSlot.IQAMA -> AlertGlyphKind.MOON
    AlertSlot.MORNING_ADHKAR -> AlertGlyphKind.SUN
    AlertSlot.EVENING_ADHKAR -> AlertGlyphKind.MOON
}

/**
 * One flat, single-colour drawing per slot: a clock for the time before the prayer, a bell for
 * the adhan, a crescent for the iqama. [cutout] is the fill behind the glyph, used only by the
 * crescent to bite its second circle out.
 */
@Composable
private fun AlertGlyph(
    kind: AlertGlyphKind,
    tint: Color,
    box: Float,
    cutout: Color,
    m: PrayerCardScale,
    modifier: Modifier = Modifier
) {
    Canvas(modifier.size(m.dp(box))) {
        val u = size.minDimension / 24f
        val line = 2f * u
        when (kind) {
            AlertGlyphKind.CLOCK -> {
                drawCircle(tint, radius = 9.5f * u, center = center, style = Stroke(width = line))
                drawLine(tint, center, Offset(center.x, center.y - 5f * u), line, StrokeCap.Round)
                drawLine(tint, center, Offset(center.x + 4.5f * u, center.y), line, StrokeCap.Round)
            }
            AlertGlyphKind.BELL -> {
                val path = Path().apply {
                    moveTo(center.x - 7f * u, center.y + 5f * u)
                    lineTo(center.x - 6f * u, center.y - 1f * u)
                    quadraticBezierTo(center.x - 6f * u, center.y - 8f * u, center.x, center.y - 8f * u)
                    quadraticBezierTo(center.x + 6f * u, center.y - 8f * u, center.x + 6f * u, center.y - 1f * u)
                    lineTo(center.x + 7f * u, center.y + 5f * u)
                    close()
                }
                drawPath(
                    path,
                    tint,
                    style = Stroke(width = line, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawLine(
                    tint,
                    Offset(center.x - 8.5f * u, center.y + 6.5f * u),
                    Offset(center.x + 8.5f * u, center.y + 6.5f * u),
                    line,
                    StrokeCap.Round
                )
                drawCircle(tint, radius = 1.6f * u, center = Offset(center.x, center.y + 9.5f * u))
            }
            AlertGlyphKind.MOON -> {
                drawCircle(tint, radius = 8.5f * u, center = Offset(center.x - 1f * u, center.y))
                drawCircle(cutout, radius = 7.5f * u, center = Offset(center.x + 4.5f * u, center.y - 2.5f * u))
            }
            AlertGlyphKind.SUN -> {
                drawCircle(tint, radius = 5.5f * u, center = center, style = Stroke(width = line))
                for (step in 0 until 8) {
                    val angle = Math.toRadians((step * 45).toDouble())
                    val from = 8.5f * u
                    val to = 11f * u
                    drawLine(
                        tint,
                        Offset(center.x + (from * kotlin.math.cos(angle)).toFloat(), center.y + (from * kotlin.math.sin(angle)).toFloat()),
                        Offset(center.x + (to * kotlin.math.cos(angle)).toFloat(), center.y + (to * kotlin.math.sin(angle)).toFloat()),
                        line,
                        StrokeCap.Round
                    )
                }
            }
            AlertGlyphKind.CHEVRON_LEFT -> {
                drawLine(tint, Offset(center.x + 4f * u, center.y - 5f * u), Offset(center.x - 3f * u, center.y), line, StrokeCap.Round)
                drawLine(tint, Offset(center.x - 3f * u, center.y), Offset(center.x + 4f * u, center.y + 5f * u), line, StrokeCap.Round)
            }
        }
    }
}

// ---------------------------------------------------------------- the picker

/** What a chosen sound is called on the page: its own name, never an invented one. */
private fun soundLabel(context: Context, sound: AlertSound?): String = when (sound) {
    null, AlertSound.BuiltIn -> builtInLabel
    is AlertSound.Resource -> sound.name
    is AlertSound.File -> AlertAudioFiles.displayName(context, sound.uri) ?: fileLabel
}

/** What the picker is editing: no prayer means the default, a prayer means that prayer's override. */
private data class AlertEditor(val prayer: PrayerName?, val slot: AlertSlot) {
    fun title(): String {
        val slotName = slotLabel(slot)
        return if (prayer == null) "الافتراضي: $slotName" else "${prayer.arabic}: $slotName"
    }
}

/**
 * The sound picker, as a screen: a full background, one card per choice, one focus ring, and the
 * legend underneath. It is not a window over the settings page, and nothing here is a popup.
 *
 * The choices are the app's own sound, whatever the build carries, and a file the user brings from
 * the device; «إلغاء» is the last row, not a button.
 */
@Composable
private fun AlertPickerPage(
    title: String,
    library: List<AlertSound.Resource>,
    minutes: Int?,
    stepper: Boolean,
    fileError: String?,
    onMinutes: (Int?) -> Unit,
    onPick: (AlertSound?) -> Unit,
    onPickFile: () -> Unit,
    onDismiss: () -> Unit,
    m: PrayerCardScale
) {
    val colors = PrayerCardNightColors
    // the iqama's sound stays shut until its delay is a number
    val open = !stepper || minutes != null

    val options = ArrayList<PickerOption>()
    if (open) {
        // the built-in sound is always a choice, and choosing it is what clears the key
        options.add(PickerOption(builtInLabel) { onPick(null) })
        for (sound in library) options.add(PickerOption(sound.name) { onPick(sound) })
        options.add(PickerOption(fileLabel) { onPickFile() })
    }
    options.add(PickerOption("إلغاء") { onDismiss() })

    var focused by remember { mutableStateOf(0) }
    val current = focused.coerceIn(0, options.size - 1)
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) { requester.requestFocus() }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .focusRequester(requester)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.DirectionDown -> { focused = (current + 1).coerceAtMost(options.size - 1); true }
                    Key.DirectionUp -> { focused = (current - 1).coerceAtLeast(0); true }
                    Key.DirectionCenter, Key.Enter -> { options[current].action(); true }
                    Key.Back -> { onDismiss(); true }
                    else -> false
                }
            }
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = m.dp(AlertLayout.SIDE), vertical = m.dp(AlertLayout.TOP))
        ) {
            BasicText(
                "اختيار الصوت",
                style = TextStyle(
                    color = colors.text,
                    fontSize = m.sp(AlertLayout.TITLE),
                    fontWeight = FontWeight.Bold
                )
            )
            Spacer(Modifier.height(m.dp(10f)))
            BasicText(
                title,
                style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.CAPTION))
            )

            if (stepper) {
                Spacer(Modifier.height(m.dp(26f)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        "الإقامة بعد الأذان بـ",
                        style = TextStyle(color = colors.text, fontSize = m.sp(AlertLayout.ROW_LABEL))
                    )
                    Spacer(Modifier.width(m.dp(18f)))
                    // the field stays empty until the number is chosen: no placeholder number
                    Box(
                        Modifier
                            .size(width = m.dp(92f), height = m.dp(58f))
                            .border(m.dp(2f), colors.border, RoundedCornerShape(m.dp(10f))),
                        contentAlignment = Alignment.Center
                    ) {
                        minutes?.let {
                            BasicText(it.toString(), style = TextStyle(color = colors.text, fontSize = m.sp(26f)))
                        }
                    }
                    Spacer(Modifier.width(m.dp(10f)))
                    BasicText("دقيقة", style = TextStyle(color = colors.muted, fontSize = m.sp(22f)))
                    Spacer(Modifier.width(m.dp(24f)))
                    StepButton("−", m) { onMinutes(((minutes ?: 1) - 1).coerceAtLeast(1)) }
                    Spacer(Modifier.width(m.dp(10f)))
                    StepButton("+", m) { onMinutes(((minutes ?: 0) + 1).coerceAtMost(60)) }
                }
            }

            if (!open) {
                Spacer(Modifier.height(m.dp(20f)))
                BasicText(
                    "الصوت بيتحدد بعد ما تختار المدة",
                    style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.ROW_VALUE))
                )
            }

            if (open && library.isEmpty()) {
                Spacer(Modifier.height(m.dp(16f)))
                BasicText(
                    "مفيش أصوات جوه البرنامج لسه",
                    style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.ROW_VALUE))
                )
            }

            // the choices sit in the middle of the page, not stacked at the top of an empty screen
            Spacer(Modifier.weight(0.4f))
            options.forEachIndexed { index, option ->
                PickerCardRow(
                    label = option.label,
                    focused = index == current,
                    m = m,
                    onClick = option.action
                )
                Spacer(Modifier.height(m.dp(14f)))
            }
            fileError?.let {
                BasicText(it, style = TextStyle(color = colors.accent, fontSize = m.sp(AlertLayout.ROW_VALUE)))
            }

            Spacer(Modifier.weight(1f))
            PickerLegend(m)
        }
    }
}

private class PickerOption(val label: String, val action: () -> Unit)

@Composable
private fun PickerCardRow(
    label: String,
    focused: Boolean,
    m: PrayerCardScale,
    onClick: () -> Unit
) {
    val colors = PrayerCardNightColors
    val shape = RoundedCornerShape(m.dp(AlertLayout.RADIUS))
    Box(
        Modifier
            .fillMaxWidth()
            .height(m.dp(AlertLayout.PICKER_ROW_HEIGHT))
            .clip(shape)
            .background(if (focused) colors.track else cardFill)
            .border(
                m.dp(if (focused) AlertLayout.FOCUS_BORDER else AlertLayout.RULE),
                if (focused) colors.accent else colors.border,
                shape
            )
            .clickable { onClick() }
    ) {
        BasicText(
            label,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(start = m.dp(70f), end = m.dp(34f)),
            style = TextStyle(color = colors.text, fontSize = m.sp(AlertLayout.ROW_LABEL)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        AlertGlyph(
            AlertGlyphKind.CHEVRON_LEFT,
            if (focused) colors.accent else colors.muted,
            22f,
            if (focused) colors.track else cardFill,
            m,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = m.dp(34f))
        )
        if (focused) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(vertical = m.dp(20f))
                    .width(m.dp(6f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(m.dp(3f)))
                    .background(colors.accent)
            )
        }
    }
}

@Composable
private fun PickerLegend(m: PrayerCardScale) {
    val colors = PrayerCardNightColors
    Row(
        Modifier
            .fillMaxWidth()
            .height(m.dp(56f))
            .padding(bottom = m.dp(10f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        KeyCap("OK", m)
        Spacer(Modifier.width(m.dp(12f)))
        BasicText("اختار", style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.HINT)))
        Spacer(Modifier.width(m.dp(28f)))
        KeyCap("Back", m)
        Spacer(Modifier.width(m.dp(12f)))
        BasicText("رجوع", style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.HINT)))
        Spacer(Modifier.weight(1f))
        BasicText("التنقل", style = TextStyle(color = colors.muted, fontSize = m.sp(AlertLayout.HINT)))
        Spacer(Modifier.width(m.dp(12f)))
        KeyCap("▲▼", m)
    }
}

@Composable
private fun StepButton(label: String, m: PrayerCardScale, onClick: () -> Unit) {
    val colors = PrayerCardNightColors
    val shape = RoundedCornerShape(m.dp(10f))
    Box(
        Modifier
            .size(m.dp(48f))
            .clip(shape)
            .border(m.dp(2f), colors.accent, shape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        BasicText(label, style = TextStyle(color = colors.accent, fontSize = m.sp(22f)))
    }
}


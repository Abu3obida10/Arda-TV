package com.uobidah.madridlauncher.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * مشغل الأفلام — مرجعه `docs/measure/player/03-film-player.md` (1920×1080).
 *
 * كل الأرقام هنا مشتقّة من `PlayerProgress` (نسبة واحدة بتولّد المقبض والتعبئة
 * والتوقيتين)، عشان التلاتة يستحيل يختلفوا زي ما اختلفوا في الرندر.
 *
 * الرندر فيه عنصرين مش من التطبيق واتشالوا: «بيانات تجريبية» و«عرض تصميم مختبر».
 */
private object FilmColors {
    val Backdrop = Color(0xFF0A1019)
    // مفيش مساحة سوداء كبيرة: لو مفيش فريم، التدرّج ده بيملا الشاشة.
    val BackdropTop = Color(0xFF1B2742)
    val BackdropMid = Color(0xFF121C31)
    val BackdropBottom = Color(0xFF080D16)
    val Bar = Color(0xFF090F1C)
    val BarEdge = Color(0x33FFFFFF)
    val Track = Color(0xFF353B46)
    val Pill = Color(0xFF1C263F)
    val PillInk = Color(0xFFE9EEFA)
    val White = Color(0xFFFFFFFF)
    val Muted = Color(0xFFB7C1D7)
    val Gold = Color(0xFFF3C85F)
    /** نقطة «مباشر» الحمرا. */
    val LiveDot = Color(0xFFE23B3B)
    val GoldGradStart = Color(0xFFF8D982)
    val GoldGradEnd = Color(0xFFE0AA2F)
    val GoldBtnStart = Color(0xFFF8D985)
    val GoldBtnEnd = Color(0xFFE7AF37)
    val OnGold = Color(0xFF241A05)
    val BadgeBg = Color(0xFF1D2942)
    val BadgeInk = Color(0xFFEEF2FA)
    val QualityBg = Color(0xFFE6BC57)
    val QualityInk = Color(0xFF2A1E05)
    val BackBg = Color(0xFF1F2941)
    val Backcrumb = Color(0xFF7F8BA7)
}

data class FilmPlayerUiState(
    val title: String,
    val rating: String? = null,
    val genres: List<String> = emptyList(),
    val ageRating: String? = null,
    val quality: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val qualityLabel: String? = null,
    val audioLabel: String? = null,
    val subtitlesOn: Boolean = false,
    val muted: Boolean = false,
    /** The channel name, top right. Null on the film screen. */
    val channel: String? = null,
    /** True when this is a live stream: a red dot and «مباشر» sit beside the channel. */
    val isLive: Boolean = false,
    /** The small grey line under the title: round, commentator, whatever the source publishes. */
    val meta: String? = null,
    /** Top left, under «مشغل داخلي»: where the stream came from. */
    val source: String? = null,
    /** The label at the right end of the timeline: «الشوط الثاني», or the remaining time. */
    val rightLabelOverride: String? = null,
) {
    val fraction: Float get() = PlayerProgress.fraction(positionMs, durationMs)
    val elapsed: String get() = PlayerProgress.elapsed(positionMs)
    val total: String get() = PlayerProgress.timecode(durationMs)
    val remaining: String get() = PlayerProgress.remaining(positionMs, durationMs)
    /** Right end of the timeline: what the source calls the state, else the remaining time. */
    val rightLabel: String get() = rightLabelOverride?.takeIf { it.isNotBlank() } ?: remaining
}

@Composable
fun FilmPlayerScreen(
    state: FilmPlayerUiState,
    modifier: Modifier = Modifier,
    /**
     * The picture, when there is one. A live channel hands its SurfaceView in here;
     * the film render passes nothing and keeps its own backdrop. The gradient then
     * becomes a scrim over the video instead of a backdrop under it, which is the
     * difference between a player and a black rectangle.
     */
    video: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)? = null,
    /** The trail's last word: «أفلام» for the film player, «IPTV» for a live channel. */
    section: String = "أفلام",
    onBack: () -> Unit = {},
    onTogglePlay: () -> Unit = {},
    onSeek: (Float) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onSkip: (Int) -> Unit = {},
    onQuality: () -> Unit = {},
    onAudio: () -> Unit = {},
    onSubtitles: () -> Unit = {},
    onMenu: () -> Unit = {},
    onFullscreen: () -> Unit = {},
    onSpeed: (Float) -> Unit = {},
    onWindow: () -> Unit = {},
) {
    // الترتيب الفراغي هنا LTR عمدًا: خريطة الرندر بتحدد كل x، والقائمة على
    // اليمين والزراير على الشمال. النص نفسه بيفضل RTL لأن اتجاهه من محتواه.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Box(modifier.fillMaxSize()) {
        if (video == null) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(FilmColors.BackdropTop, FilmColors.BackdropMid, FilmColors.BackdropBottom),
                    ),
                ),
            )
        } else {
            video()
            // فوق الصورة، تحت الكلام: الشريط العلوي والزراير يفضلوا مقروئين على
            // أي لقطة، من غير ما يغطّوا الصورة نفسها.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color(0xB3000000),
                        0.28f to Color(0x00000000),
                        0.62f to Color(0x00000000),
                        1f to Color(0xD9000000),
                    ),
                ),
            )
        }

        // أعلى اليسار: «مشغل داخلي» والمصدر — سطر صغير واحد، زي الرندر.
        // المسار القديم «المشغل › أفلام» كان في وسط الشاشة فوق العنوان، وده اللي
        // خلّى كل حاجة تزحم فوق بعضها.
        Column(Modifier.align(Alignment.TopStart).padding(start = 44.dp, top = 38.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(FilmColors.LiveDot))
                Spacer(Modifier.width(10.dp))
                Text("مشغل داخلي", color = FilmColors.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            }
            state.source?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                // الرندر بيحط المصدر رمادي فاتح. على تلفزيون على بعد 3 متر،
                // 0.5 شفافية بيختفي — فالتفتيح 0.72 والخط 16sp.
                Text(Ltr(it), color = FilmColors.Muted.copy(alpha = 0.72f), fontSize = 16.sp)
            }
        }

        // أعلى اليمين: القناة، ثم «مباشر»، ثم زر الرجوع — صف واحد صغير.
        Row(
            Modifier.align(Alignment.TopEnd).padding(end = 44.dp, top = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            state.channel?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = FilmColors.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(14.dp))
            }
            if (state.isLive) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(FilmColors.LiveDot))
                Spacer(Modifier.width(8.dp))
                Text("مباشر", color = FilmColors.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(18.dp))
            }
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(FilmColors.BackBg).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { ChevronIcon(FilmColors.White) }
        }

        // العنوان تحت القناة، في الربع اليمين ومش بيعدّي نص الشاشة، وتحته سطر
        // رمادي صغير — زي الرندر. الشارات بتنزل تحته بدل ما تزحم العنوان.
        Column(
            Modifier.align(Alignment.TopEnd).padding(end = 44.dp, top = 96.dp).fillMaxWidth(0.62f),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                state.title,
                color = FilmColors.White,
                // 72sp: مقيس على رندره — الحبر عنده 59px والمقاس ده بيدي
                // 59px بنفس الخط (54sp كان بيطلع 44px).
                fontSize = 72.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.9).sp,
                textAlign = TextAlign.End,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            state.meta?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = FilmColors.Muted, fontSize = 17.sp, textAlign = TextAlign.End, maxLines = 1)
            }
            val chips = listOfNotNull(
                state.rating?.takeIf { it.isNotBlank() }?.let { "★ ${Digits.of(it)}" },
                state.genres.takeIf { it.isNotEmpty() }?.joinToString(" • "),
                state.ageRating?.let { Ltr(Digits.of(it)) },
                state.quality,
            )
            if (chips.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    chips.forEach { Badge(it, 19.sp) }
                }
            }
        }

        // الأسفل: تدرّج ناعم من تحت بدل الكارت الداكن، وفوقه الخط الذهبي الرفيع
        // وصف الأزرار — زي الرندر: الخط فوق، الأزرار تحته، والشوط على يمين الخط.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.35f to Color(0x99000000),
                        1f to Color(0xE6000000),
                    ),
                )
                .padding(start = 44.dp, end = 44.dp, top = 90.dp, bottom = 30.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state.elapsed, color = FilmColors.White, fontSize = 16.sp)
                Spacer(Modifier.width(18.dp))
                BoxWithConstraints(Modifier.weight(1f).height(10.dp), contentAlignment = Alignment.Center) {
                    val trackW = maxWidth
                    val knob = 18.dp
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth().height(3.dp)
                            .clip(RoundedCornerShape(2.dp)).background(FilmColors.Track),
                    )
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(PlayerProgress.playedWidthPx(trackW.value, state.fraction).dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(FilmColors.Gold),
                    )
                    Box(
                        Modifier
                            .align(Alignment.CenterEnd)
                            .offset(x = -(PlayerProgress.playedWidthPx(trackW.value, state.fraction).dp - knob / 2))
                            .size(knob)
                            .clip(CircleShape)
                            .background(FilmColors.GoldGradStart),
                    )
                }
                Spacer(Modifier.width(18.dp))
                // يمين الخط: اسم الحالة (الشوط الثاني في بث مباشر)، أو المتبقي.
                Text(
                    state.rightLabel,
                    color = FilmColors.Gold,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(20.dp))
            ButtonsRow(
                state = state,
                onTogglePlay = onTogglePlay,
                onToggleMute = onToggleMute,
                onSkip = onSkip,
                onQuality = onQuality,
                onAudio = onAudio,
                onSubtitles = onSubtitles,
                onMenu = onMenu,
                onFullscreen = onFullscreen,
                onSpeed = onSpeed,
                onWindow = onWindow,
            )
        }
    }
    }
}

/** عزل LTR لعلامة زي «١٩+» — من غير العزل الاتجاه بيقلبها لـ«+١٩». */
private fun Ltr(raw: String): String = "\u2066$raw\u2069"

@Composable
private fun ProgressRow(state: FilmPlayerUiState, onSeek: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // الشمال = المنقضي (x=92)، اليمين = الكلي (x=1778) زي الخريطة.
        Text(state.elapsed, color = Color(0xFFE9EDF8), fontSize = 17.sp, modifier = Modifier.width(120.dp))
        Spacer(Modifier.width(24.dp))
        BoxWithConstraints(Modifier.weight(1f).height(22.dp), contentAlignment = Alignment.Center) {
            val trackW = maxWidth
            val knob = 22.dp
            // التعبئة من اليمين: عرضها = النسبة × عرض المسار.
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp))
                    .background(FilmColors.Track),
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width(PlayerProgress.playedWidthPx(trackW.value, state.fraction).dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Brush.horizontalGradient(listOf(FilmColors.GoldGradEnd, FilmColors.GoldGradStart))),
            )
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = -(PlayerProgress.playedWidthPx(trackW.value, state.fraction).dp - knob / 2))
                    .size(knob)
                    .clip(CircleShape)
                    .background(FilmColors.GoldGradStart),
            )
        }
        Spacer(Modifier.width(24.dp))
        Text(
            state.total,
            color = FilmColors.White,
            fontSize = 19.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(80.dp),
        )
    }
}

@Composable
private fun ButtonsRow(
    state: FilmPlayerUiState,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onSkip: (Int) -> Unit,
    onQuality: () -> Unit,
    onAudio: () -> Unit,
    onSubtitles: () -> Unit,
    onMenu: () -> Unit,
    onFullscreen: () -> Unit,
    onSpeed: (Float) -> Unit,
    onWindow: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // RTL: زر التشغيل على اليمين.
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(FilmColors.GoldBtnStart, FilmColors.GoldBtnEnd)))
                .clickable { onTogglePlay() },
            contentAlignment = Alignment.Center,
        ) { PlayPauseIcon(state.isPlaying, FilmColors.OnGold) }

        Spacer(Modifier.width(17.dp))
        Pill(56.dp, onClick = onToggleMute) { SpeakerIcon(state.muted, FilmColors.PillInk) }
        Spacer(Modifier.width(14.dp))
        // البث المباشر مالوش «قدّم ١٠ ثواني»: الزرارين فيه سرعة التشغيل زي الرندر.
        if (state.isLive) {
            Pill(64.dp, onClick = { onSpeed(-0.25f) }) {
                Text("\u2066" + "1x−" + "\u2069", color = FilmColors.PillInk, fontSize = 17.sp)
            }
            Spacer(Modifier.width(14.dp))
            Pill(64.dp, onClick = { onSpeed(0.25f) }) {
                Text("\u2066" + "1x+" + "\u2069", color = FilmColors.PillInk, fontSize = 17.sp)
            }
        } else {
            Pill(64.dp, onClick = { onSkip(-10) }) { Text("${Digits.of(10)}−", color = FilmColors.PillInk, fontSize = 17.sp) }
            Spacer(Modifier.width(14.dp))
            Pill(64.dp, onClick = { onSkip(10) }) { Text("+${Digits.of(10)}", color = FilmColors.PillInk, fontSize = 17.sp) }
        }
        state.qualityLabel?.let {
            Spacer(Modifier.width(14.dp))
            Pill(132.dp, onClick = onQuality) {
                Text("الجودة ${Digits.of(it)}", color = FilmColors.Gold, fontSize = 17.sp)
            }
        }
        state.audioLabel?.let {
            Spacer(Modifier.width(14.dp))
            Pill(136.dp, onClick = onAudio) {
                Text("الصوت: $it", color = FilmColors.BadgeInk, fontSize = 17.sp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Pill(156.dp, onClick = onSubtitles) {
            Text(if (state.subtitlesOn) "الترجمة: شغالة" else "الترجمة: مطفية", color = FilmColors.BadgeInk, fontSize = 17.sp)
        }
        Spacer(Modifier.width(14.dp))
        Pill(112.dp, onClick = onWindow) {
            Text("نافذة", color = FilmColors.BadgeInk, fontSize = 17.sp)
        }

        Spacer(Modifier.weight(1f))

        CircleButton(onMenu) { MenuIcon(FilmColors.PillInk) }
        Spacer(Modifier.width(14.dp))
        CircleButton(onFullscreen) { FullscreenIcon(FilmColors.PillInk) }
    }
}

@Composable
private fun Pill(width: androidx.compose.ui.unit.Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .width(width)
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(FilmColors.Pill)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun CircleButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(FilmColors.Pill).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Badge(text: String, fontSize: androidx.compose.ui.unit.TextUnit) {
    Box(
        Modifier.height(56.dp).clip(RoundedCornerShape(28.dp)).background(FilmColors.BadgeBg)
            .padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = FilmColors.BadgeInk, fontSize = fontSize) }
}

/** شارة 4K: ذهبية، ونصها لاتيني فبتتقفل في عزل LTR. */
@Composable
private fun QualityBadge(label: String) {
    Box(
        Modifier.height(56.dp).clip(RoundedCornerShape(28.dp)).background(FilmColors.QualityBg)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Text(Ltr(label), color = FilmColors.QualityInk, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold) }
}

// ——— أيقونات مرسومة، مفيش مكتبة أيقونات في المشروع ———

@Composable
private fun ChevronIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(w * 0.35f, h * 0.2f)
            lineTo(w * 0.7f, h * 0.5f)
            lineTo(w * 0.35f, h * 0.8f)
        }
        drawPath(p, color, style = Stroke(width = w * 0.09f, cap = StrokeCap.Round))
    }
}

@Composable
private fun PlayPauseIcon(isPlaying: Boolean, color: Color) {
    Canvas(Modifier.size(28.dp)) {
        if (isPlaying) {
            val bw = size.width * 0.22f
            drawRect(color, topLeft = Offset(size.width * 0.2f, 0f), size = Size(bw, size.height))
            drawRect(color, topLeft = Offset(size.width * 0.58f, 0f), size = Size(bw, size.height))
        } else {
            val p = Path().apply {
                moveTo(size.width * 0.3f, size.height * 0.12f)
                lineTo(size.width * 0.78f, size.height * 0.5f)
                lineTo(size.width * 0.3f, size.height * 0.88f)
                close()
            }
            drawPath(p, color)
        }
    }
}

@Composable
private fun SpeakerIcon(muted: Boolean, color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val p = Path().apply {
            moveTo(size.width * 0.15f, size.height * 0.38f)
            lineTo(size.width * 0.36f, size.height * 0.38f)
            lineTo(size.width * 0.58f, size.height * 0.18f)
            lineTo(size.width * 0.58f, size.height * 0.82f)
            lineTo(size.width * 0.36f, size.height * 0.62f)
            lineTo(size.width * 0.15f, size.height * 0.62f)
            close()
        }
        drawPath(p, color)
        if (muted) {
            drawLine(color, Offset(size.width * 0.68f, size.height * 0.3f), Offset(size.width * 0.92f, size.height * 0.7f), strokeWidth = size.width * 0.07f)
            drawLine(color, Offset(size.width * 0.92f, size.height * 0.3f), Offset(size.width * 0.68f, size.height * 0.7f), strokeWidth = size.width * 0.07f)
        } else {
            drawArc(
                color, startAngle = -50f, sweepAngle = 100f, useCenter = false,
                topLeft = Offset(size.width * 0.5f, size.height * 0.28f),
                size = Size(size.width * 0.4f, size.height * 0.44f),
                style = Stroke(width = size.width * 0.07f, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun MenuIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val stroke = size.height * 0.09f
        for (i in 0..2) {
            val y = size.height * (0.25f + i * 0.25f)
            drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun FullscreenIcon(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val stroke = size.width * 0.08f
        val arm = size.width * 0.28f
        // أربع زوايا
        drawCorner(color, 0f, 0f, 1f, 1f, arm, stroke)
        drawCorner(color, size.width, 0f, -1f, 1f, arm, stroke)
        drawCorner(color, 0f, size.height, 1f, -1f, arm, stroke)
        drawCorner(color, size.width, size.height, -1f, -1f, arm, stroke)
    }
}

private fun DrawScope.drawCorner(
    color: Color, x: Float, y: Float, dx: Float, dy: Float, arm: Float, stroke: Float,
) {
    drawLine(color, Offset(x, y), Offset(x + arm * dx, y), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(color, Offset(x, y), Offset(x, y + arm * dy), strokeWidth = stroke, cap = StrokeCap.Round)
}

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
) {
    val fraction: Float get() = PlayerProgress.fraction(positionMs, durationMs)
    val elapsed: String get() = PlayerProgress.elapsed(positionMs)
    val total: String get() = PlayerProgress.timecode(durationMs)
    val remaining: String get() = PlayerProgress.remaining(positionMs, durationMs)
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

        // الشريط العلوي: رجوع يمين، ثم المسار «المشغل › أفلام».
        Row(
            Modifier.align(Alignment.TopEnd).padding(end = 96.dp, top = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // الخريطة: الدايرة على أقصى اليمين (x=1768)، والقايمة على شمالها.
            // فالترتيب من الشمال: أفلام › المشغل ← ثم الدايرة آخر عنصر.
            Text("أفلام", color = FilmColors.Backcrumb, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.width(10.dp))
            // الفاصل اتجاهه مقفول صريح: الحرف المحايد في سياق RTL بيتقلب لـ«‹».
            Text(
                Ltr("›"),
                color = Color(0xFFEEF2FA),
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "المشغل", color = FilmColors.White, fontSize = 27.sp, fontWeight = FontWeight.Normal,
            )
            Spacer(Modifier.width(24.dp))
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(FilmColors.BackBg).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { ChevronIcon(FilmColors.White) }
        }

        // المتبقي: فوق الشريط على الشمال.
        Column(Modifier.align(Alignment.BottomStart).padding(start = 90.dp, bottom = 271.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    state.remaining,
                    color = FilmColors.Gold,
                    fontSize = 29.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(14.dp))
                Text("متبقي", color = FilmColors.Muted, fontSize = 16.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
        }

        // العنوان + الشارات، فوق الشريط على اليمين.
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 94.dp, bottom = 246.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                state.title,
                color = FilmColors.White,
                // 71sp = حبر 76px زي الرندر (قيس على الصورة). والعائلة عندنا
                // أعرض من عائلة الرندر، فالتضييق بالتباعد مش بالتصغير بس.
                fontSize = 71.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.9).sp,
                textAlign = TextAlign.End,
            )
            Spacer(Modifier.height(17.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(15.dp), verticalAlignment = Alignment.CenterVertically) {
                // الترتيب من الشمال زي الخريطة: التقييم 1386، النوع 1501، السن 1660، 4K 1759.
                // تقييم فاضي = الشارة مش موجودة، مش «—» ولا صفر.
                state.rating?.takeIf { it.isNotBlank() }?.let { Badge("★ ${Digits.of(it)}", 22.sp) }
                if (state.genres.isNotEmpty()) Badge(state.genres.joinToString(" • "), 23.sp)
                state.ageRating?.let { Badge(Ltr(Digits.of(it)), 19.sp) }
                state.quality?.let { QualityBadge(it) }
            }
        }

        // شريط التحكم.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 56.dp, end = 57.dp, bottom = 52.dp)
                .fillMaxWidth()
                .height(158.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(FilmColors.Bar)
                .border(1.dp, FilmColors.BarEdge, RoundedCornerShape(24.dp))
                .padding(start = 36.dp, end = 35.dp, top = 33.dp, bottom = 18.dp),
        ) {
            ProgressRow(state, onSeek)
            Spacer(Modifier.height(14.dp))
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
        Pill(64.dp, onClick = { onSkip(-10) }) { Text("${Digits.of(10)}−", color = FilmColors.PillInk, fontSize = 17.sp) }
        Spacer(Modifier.width(14.dp))
        Pill(64.dp, onClick = { onSkip(10) }) { Text("+${Digits.of(10)}", color = FilmColors.PillInk, fontSize = 17.sp) }
        state.qualityLabel?.let {
            Spacer(Modifier.width(14.dp))
            Pill(132.dp, onClick = onQuality) {
                Text("الجودة ${Digits.of(it)}", color = FilmColors.BadgeInk, fontSize = 17.sp)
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
            Text(if (state.subtitlesOn) "الترجمة: شغالة" else "الترجمة: مطفي", color = FilmColors.BadgeInk, fontSize = 17.sp)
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

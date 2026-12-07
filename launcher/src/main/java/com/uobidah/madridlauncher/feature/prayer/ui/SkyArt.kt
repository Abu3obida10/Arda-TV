package com.uobidah.madridlauncher.feature.prayer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * The weather drawing: a flat picture of the sky, not an icon.
 *
 * Drawn with the canvas, so it holds at any television resolution and never pixelates. Two or
 * three colours from the card palette, no gradient, no shadow, no depth. The drawing box is
 * [BOX_WIDTH] by [BOX_HEIGHT] canvas units; the caller gives it that box and nothing inside it
 * depends on the text.
 *
 * [Sky.UNKNOWN] draws nothing at all.
 */
object SkyArt {
    const val BOX_WIDTH = 110f
    const val BOX_HEIGHT = 76f
}

@Composable
fun SkyDrawing(
    sky: Sky,
    colors: PrayerCardColors,
    scale: PrayerCardScale,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier
            .width(scale.dp(SkyArt.BOX_WIDTH))
            .height(scale.dp(SkyArt.BOX_HEIGHT))
    ) {
        drawSky(sky, colors)
    }
}

private fun DrawScope.drawSky(sky: Sky, colors: PrayerCardColors) {
    if (sky == Sky.UNKNOWN) return
    val u = size.height / SkyArt.BOX_HEIGHT
    val p: (Float, Float) -> Offset = { x, y -> Offset(x * u, y * u) }
    val sun = colors.accent
    val cloud = colors.text
    val ground = colors.background

    when (sky) {
        Sky.CLEAR_DAY -> {
            drawCircle(sun, radius = 20f * u, center = p(55f, 38f))
            for (step in 0 until 8) {
                val angle = Math.toRadians((step * 45).toDouble())
                val from = p(55f + 26f * kotlin.math.cos(angle).toFloat(), 38f + 26f * kotlin.math.sin(angle).toFloat())
                val to = p(55f + 35f * kotlin.math.cos(angle).toFloat(), 38f + 35f * kotlin.math.sin(angle).toFloat())
                drawLine(sun, from, to, strokeWidth = 4f * u, cap = StrokeCap.Round)
            }
        }
        Sky.CLEAR_NIGHT -> {
            val disc = Path().apply { addOval(Rect(center = p(55f, 38f), radius = 24f * u)) }
            val bite = Path().apply { addOval(Rect(center = p(68f, 30f), radius = 21f * u)) }
            drawPath(Path.combine(PathOperation.Difference, disc, bite), sun)
        }
        Sky.PARTLY_DAY, Sky.PARTLY_NIGHT -> {
            val centre = p(44f, 30f)
            if (sky == Sky.PARTLY_DAY) {
                drawCircle(sun, radius = 17f * u, center = centre)
            } else {
                val disc = Path().apply { addOval(Rect(center = centre, radius = 17f * u)) }
                val bite = Path().apply { addOval(Rect(center = p(53f, 24f), radius = 15f * u)) }
                drawPath(Path.combine(PathOperation.Difference, disc, bite), sun)
            }
            drawCloud(cloud, ground, p, u, offsetX = 16f, offsetY = 8f)
        }
        Sky.CLOUDY -> drawCloud(cloud, ground, p, u, offsetX = 0f, offsetY = 0f)
        Sky.FOG -> {
            drawCloud(cloud, ground, p, u, offsetX = 0f, offsetY = -8f)
            for (row in 0 until 3) {
                val y = 52f + row * 8f
                drawLine(colors.muted, p(18f, y), p(92f, y), strokeWidth = 4f * u, cap = StrokeCap.Round)
            }
        }
        Sky.RAIN -> {
            drawCloud(cloud, ground, p, u, offsetX = 0f, offsetY = -6f)
            for (drop in 0 until 4) {
                val x = 30f + drop * 15f
                drawLine(sun, p(x, 52f), p(x - 5f, 68f), strokeWidth = 4f * u, cap = StrokeCap.Round)
            }
        }
        Sky.SNOW -> {
            drawCloud(cloud, ground, p, u, offsetX = 0f, offsetY = -6f)
            for (drop in 0 until 4) {
                drawCircle(sun, radius = 3.5f * u, center = p(30f + drop * 15f, 60f))
            }
        }
        Sky.THUNDER -> {
            drawCloud(cloud, ground, p, u, offsetX = 0f, offsetY = -6f)
            val bolt = Path().apply {
                moveTo(56f * u, 46f * u)
                lineTo(44f * u, 66f * u)
                lineTo(54f * u, 66f * u)
                lineTo(48f * u, 76f * u)
                lineTo(68f * u, 56f * u)
                lineTo(57f * u, 56f * u)
                close()
            }
            drawPath(bolt, sun)
        }
        Sky.UNKNOWN -> Unit
    }
}

/** Three lobes and a base, one flat fill. The base is punched out of the card, never shaded. */
private fun DrawScope.drawCloud(
    cloud: Color,
    ground: Color,
    p: (Float, Float) -> Offset,
    u: Float,
    offsetX: Float,
    offsetY: Float
) {
    val shape = Path()
    shape.addOval(Rect(center = p(34f + offsetX, 34f + offsetY), radius = 15f * u))
    shape.addOval(Rect(center = p(55f + offsetX, 26f + offsetY), radius = 19f * u))
    shape.addOval(Rect(center = p(76f + offsetX, 34f + offsetY), radius = 14f * u))
    shape.addRoundRect(
        androidx.compose.ui.geometry.RoundRect(
            rect = Rect(
                offset = p(34f + offsetX, 32f + offsetY),
                size = Size(42f * u, 18f * u)
            ),
            cornerRadius = CornerRadius(9f * u, 9f * u)
        )
    )
    drawPath(shape, cloud)
    // A flat notch under the cloud keeps it off the text baseline without any shadow.
    drawRect(
        ground,
        topLeft = p(34f + offsetX, 48f + offsetY),
        size = Size(42f * u, 2f * u)
    )
}

/**
 * The prayer drawing: a mosque, flat, drawn to be read from three metres away.
 *
 * It gets its own column at the start of the card, [PRAYER_BOX_WIDTH] units wide and
 * [PRAYER_BOX_HEIGHT] tall, and it fills it: filled shapes, the same stroke weight as the sky,
 * dome and minarets and door all big enough to read as a drawing rather than an icon.
 * [PrayerArt.NONE] draws nothing.
 */
object PrayerArtBox {
    const val WIDTH = 160f
    const val HEIGHT = 100f
}

@Composable
fun PrayerDrawing(
    art: PrayerArt,
    colors: PrayerCardColors,
    scale: PrayerCardScale,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier
            .width(scale.dp(PrayerArtBox.WIDTH))
            .height(scale.dp(PrayerArtBox.HEIGHT))
    ) {
        if (art == PrayerArt.NONE) return@Canvas
        val u = size.height / PrayerArtBox.HEIGHT
        val p: (Float, Float) -> Offset = { x, y -> Offset(x * u, y * u) }
        val stone = colors.text
        val light = colors.accent
        val ground = colors.background

        // Two minarets with their balconies and caps, standing above the wall.
        drawRect(stone, topLeft = p(8f, 34f), size = Size(15f * u, 58f * u))
        drawRect(stone, topLeft = p(137f, 34f), size = Size(15f * u, 58f * u))
        drawCircle(light, radius = 7.5f * u, center = p(15.5f, 32f))
        drawCircle(light, radius = 7.5f * u, center = p(144.5f, 32f))
        drawRect(light, topLeft = p(4f, 44f), size = Size(23f * u, 5f * u))
        drawRect(light, topLeft = p(133f, 44f), size = Size(23f * u, 5f * u))

        // The wall, then the dome sitting on it, then the finial.
        drawRect(stone, topLeft = p(26f, 58f), size = Size(108f * u, 34f * u))
        drawArc(
            color = light,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = p(46f, 24f),
            size = Size(68f * u, 68f * u)
        )
        drawLine(light, p(80f, 24f), p(80f, 12f), strokeWidth = 3f * u, cap = StrokeCap.Round)
        drawCircle(light, radius = 4f * u, center = p(80f, 8f))

        // The door and two windows are punched out of the wall, so the card's ground shows.
        drawArc(
            color = ground,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = p(68f, 66f),
            size = Size(24f * u, 24f * u)
        )
        drawRect(ground, topLeft = p(68f, 78f), size = Size(24f * u, 14f * u))
        drawCircle(ground, radius = 4f * u, center = p(44f, 78f))
        drawCircle(ground, radius = 4f * u, center = p(116f, 78f))
    }
}

/**
 * The adhkar drawing: a lantern for the evening, a sun for the morning.
 *
 * Same family as the mosque and the sky: one flat silhouette in two or three colours from the
 * card palette, filled rather than drawn with thin lines, filling its own 160 x 100 column.
 */
@Composable
fun AdhkarDrawing(
    art: AdhkarArt,
    colors: PrayerCardColors,
    scale: PrayerCardScale,
    modifier: Modifier = Modifier
) {
    // The caller sizes this: it is drawn to the height it is given, so the drawing keeps the same
    // visual weight as the card grows. The nominal box is 160 x 100, width = 1.6 x height.
    Canvas(modifier) {
        if (art == AdhkarArt.NONE) return@Canvas
        val u = size.height / 100f
        val p: (Float, Float) -> Offset = { x, y -> Offset(x * u, y * u) }
        val stone = colors.text
        val light = colors.accent
        val ground = colors.background

        when (art) {
            AdhkarArt.LANTERN -> {
                drawCircle(light, radius = 5f * u, center = p(80f, 10f))
                drawRect(light, topLeft = p(58f, 16f), size = Size(44f * u, 8f * u))
                drawRect(stone, topLeft = p(52f, 24f), size = Size(56f * u, 48f * u))
                drawRect(light, topLeft = p(52f, 24f), size = Size(7f * u, 48f * u))
                drawRect(light, topLeft = p(101f, 24f), size = Size(7f * u, 48f * u))
                val flame = Path().apply {
                    moveTo(80f * u, 34f * u)
                    lineTo(90f * u, 50f * u)
                    lineTo(80f * u, 66f * u)
                    lineTo(70f * u, 50f * u)
                    close()
                }
                drawPath(flame, light)
                drawRect(light, topLeft = p(56f, 72f), size = Size(48f * u, 9f * u))
                drawRect(light, topLeft = p(68f, 81f), size = Size(24f * u, 8f * u))
                drawRect(ground, topLeft = p(74f, 84f), size = Size(12f * u, 3f * u))
            }
            AdhkarArt.SUN -> {
                // A thin horizon across the whole column, right up to the text column, and half a
                // sun coming up over it. The line is a dimmed accent so the sun stays the brightest
                // thing on the card; the rays are on the half that shows.
                drawLine(
                    color = light.copy(alpha = 0.45f),
                    start = p(0f, 80f),
                    end = p(160f, 80f),
                    strokeWidth = 2.5f * u,
                    cap = StrokeCap.Round
                )
                drawArc(
                    color = light,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = p(46f, 46f),
                    size = Size(68f * u, 68f * u)
                )
                for (step in 0 until 7) {
                    val angle = Math.toRadians((180 + step * 30).toDouble())
                    val from = p(80f + 40f * kotlin.math.cos(angle).toFloat(), 80f + 40f * kotlin.math.sin(angle).toFloat())
                    val to = p(80f + 52f * kotlin.math.cos(angle).toFloat(), 80f + 52f * kotlin.math.sin(angle).toFloat())
                    drawLine(light, from, to, strokeWidth = 5f * u, cap = StrokeCap.Round)
                }
            }
            AdhkarArt.NONE -> Unit
        }
    }
}

package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.components.Sym
import com.uobidah.madridlauncher.ui.components.SymIcon
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

data class WeatherDayUi(val label: String, val temp: String)

/**
 * The cloud is drawn as a vector path, not taken from the icon font: the
 * bundled Symbols subset has no cloud codepoint and a guessed one renders as
 * an empty box.
 */
private val CloudGlyph: androidx.compose.ui.graphics.vector.ImageVector by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder(
        name = "cloud",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = androidx.compose.ui.graphics.vector.addPathNodes(
            "M19.35,10.04A7.49,7.49 0 0,0 12,4C9.11,4 6.6,5.64 5.35,8.04" +
                "A5.994,5.994 0 0,0 0,14c0,3.31 2.69,6 6,6h13c2.76,0 5,-2.24 5,-5" +
                "0,-2.64 -2.05,-4.78 -4.65,-4.96z",
        ),
        fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color(0xFFCBD0D6)),
    ).build()
}

@Composable
fun WeatherPanel(
    city: String,
    temperature: String,
    humidity: String,
    wind: String,
    sunrise: String?,
    sunset: String?,
    days: List<WeatherDayUi>,
    modifier: Modifier = Modifier,
    /** Seconds since these values were fetched, or null when they are current. */
    staleSeconds: Long? = null,
    /**
     * True only when this screen has never had a reading at all. The card still
     * draws, with the city and one quiet line, so the slot keeps its footprint
     * instead of the row collapsing around a missing element.
     */
    empty: Boolean = false,
) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(NavyCard)) {
        // Two rows instead of one crowded band: the city and the current
        // reading on top, the five-day strip underneath at the 14px floor the
        // owner set, so the day labels and temperatures are no longer 10 and
        // 12px crammed into a single line.
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("الطقس - $city", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        // Quiet, small, and only when the values are old: he needs to
                        // know a reading is from yesterday when the network is gone.
                        staleSeconds?.let { age ->
                            Spacer(Modifier.width(10.dp))
                            Text(
                                ageLabel(age),
                                color = androidx.compose.ui.graphics.Color(0xFFE9B84C).copy(alpha = 0.75f),
                                fontSize = 15.sp,
                            )
                        }
                    }
                    // The reading line only exists when there is a reading. In the
                    // empty state it is not a dash and not a blank: the quiet line
                    // below says the card has nothing yet.
                    if (!empty) {
                        Text(
                            "الرطوبة " + com.uobidah.madridlauncher.data.ltr(humidity.trimStart('%'), "%") + " · رياح " + com.uobidah.madridlauncher.data.ltr(wind) + " كم/س",
                            color = TextSecondary,
                            fontSize = 15.sp,
                        )
                    }
                    // A half the feed did not give is left out, never drawn as a dash.
                    val sunLine = listOfNotNull(
                        sunrise?.let { "الشروق $it" },
                        sunset?.let { "الغروب $it" },
                    ).joinToString(" · ")
                    if (sunLine.isNotBlank()) {
                        Text(
                            sunLine,
                            color = TextSecondary,
                            fontSize = 15.sp,
                        )
                    }
                }
                androidx.compose.material3.Icon(
                    imageVector = CloudGlyph,
                    contentDescription = null,
                    tint = androidx.compose.ui.graphics.Color(0xFFCBD0D6),
                    modifier = Modifier.size(26.dp),
                )
                if (temperature.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(temperature, color = Gold, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (empty) {
                Text(
                    "لم تصل قراءة بعد",
                    color = TextSecondary,
                    fontSize = 15.sp,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                days.forEach { day ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(day.label, color = TextSecondary, fontSize = 15.sp)
                        Spacer(Modifier.height(2.dp))
                        SymIcon(Sym.NightsStay, color = TextSecondary, size = 18.sp)
                        Text(day.temp, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** «قبل 3 ساعات» style age, in Latin digits and with Arabic's own plural. */
private fun ageLabel(seconds: Long): String = when {
    seconds < 90 -> "الآن"
    seconds < 3600 -> ago(seconds / 60, "دقيقة", "دقيقتين", "دقائق")
    seconds < 86_400 -> ago(seconds / 3600, "ساعة", "ساعتين", "ساعات")
    else -> ago(seconds / 86_400, "يوم", "يومين", "أيام")
}

/** Arabic counts three ways: one, two, three-to-ten, and eleven up. */
private fun ago(n: Long, one: String, two: String, few: String): String = when {
    n == 1L -> "قبل $one"
    n == 2L -> "قبل $two"
    n in 3L..10L -> "قبل $n $few"
    else -> "قبل $n $one"
}

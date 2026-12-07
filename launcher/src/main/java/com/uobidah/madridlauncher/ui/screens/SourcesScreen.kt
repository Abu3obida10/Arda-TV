package com.uobidah.madridlauncher.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.NewsRepository
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

/**
 * المصادر: where every piece of data in this build comes from.
 *
 * Two rules hold on this page, and they are the reason it exists:
 *  - every line is true of the build that ships it, read from the code that
 *    fetches the data, not typed from memory;
 *  - a source that could not be verified says so. A page that lists only the
 *    sources that worked is a marketing page.
 *
 * Nothing else in the app carries a citation. This is the one place.
 */
private val LABEL_WIDTH = 300.dp
private val ROW_WIDTH = 1500.dp

private data class SourceRow(
    val item: String,
    val where: String,
    /** Shown instead of a source when the thing is not read at all, or not verified. */
    val caveat: String? = null,
)

@Composable
fun SourcesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val rows = ArrayList<SourceRow>(16)

    rows += SourceRow("النص القرآني", "مصحف المدينة (رواية حفص) — نص Tanzil العثماني، مضمَّن في التطبيق")
    rows += SourceRow("حصن المسلم", "د. سعيد بن علي بن وهف القحطاني — إصدار IslamHouse، مطبعة سفير")
    rows += SourceRow("الابتهالات", "archive.org — العناوين كما هي في الأصل، مضمَّنة في التطبيق")
    rows += SourceRow(
        "القراء والتلاوات",
        "mp3quran.net (api/v3/reciters) — 244 قارئاً كما يرجّعهم الموقع",
        caveat = "القائمة موجودة في الكود، والتشغيل لسه مش متوصّل",
    )
    rows += SourceRow("المباريات (المركز)", "match_center.json — madrid-live worker")
    rows += SourceRow("النتائج الحيّة", "live_ticks.json — madrid-live worker")
    rows += SourceRow("القنوات والترددات", "channels_frequencies.json — madrid-live worker")
    rows += SourceRow(
        "شعارات الفرق",
        "team_crests.json — ysscores و fotmob CDN، كل شعار بمصدره",
        caveat = "نادي مالوش معرّف عند المركز بيظهر «غير معرَّف» مش بشعار",
    )
    rows += SourceRow("أسماء اللاعبين", "player_names_ar.json — madrid-live worker")
    rows += SourceRow("مواعيد الصلاة", "prayer_times.json — مستودع Madrid-Releases")
    rows += SourceRow("الطقس", "open-meteo.com (api.open-meteo.com/v1/forecast)")
    rows += SourceRow(
        "الأخبار",
        if (!NewsRepository.reported) "لم تُبلّغ تغذية الأخبار عن مصادرها بعد"
        else if (NewsRepository.sources.isEmpty()) "التغذية لا تحمل قائمة مصادر"
        else NewsRepository.sources.joinToString(" · ") { it.name },
        caveat = if (NewsRepository.reported && NewsRepository.sources.isNotEmpty()) null
        else "مصدر الأخبار غير متحقَّق في هذا البناء",
    )
    rows += SourceRow(
        "التشكيلات والملعب",
        "لا يوجد",
        caveat = "التطبيق لا يقرأ ملف التشكيلات إطلاقاً — الشاشة لا تعرض تشكيلاً",
    )
    rows += SourceRow(
        "شعارات القنوات",
        "لا يوجد",
        caveat = "مفيش مصدر متحقَّق لشعارات القنوات لسه — القناة تظهر باسمها بس",
    )
    rows += SourceRow("تحديث البرنامج", "update.json — مستودع Madrid-Releases (فرع apk)")

    Column(
        modifier.fillMaxSize().background(com.uobidah.madridlauncher.ui.theme.BackdropBase)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 48.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("المصادر", color = TextPrimary, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            FocusableBox(
                modifier = Modifier.height(56.dp),
                shape = RoundedCornerShape(14.dp),
                background = NavyCard,
                onClick = onBack,
            ) {
                Box(Modifier.fillMaxHeight().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                    Text("رجوع", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "كل حاجة في التطبيق من مصدرها، والمصدر اللي مش متحقَّق مكتوب جنبه.",
            color = TextSecondary, fontSize = 18.sp,
        )
        Spacer(Modifier.height(18.dp))
        rows.forEach { row ->
            Row(
                Modifier.width(ROW_WIDTH).padding(bottom = 12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(row.item, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(LABEL_WIDTH))
                Spacer(Modifier.width(18.dp))
                Column {
                    Text(row.where, color = TextSecondary, fontSize = 19.sp)
                    row.caveat?.let {
                        Text(it, color = Gold, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

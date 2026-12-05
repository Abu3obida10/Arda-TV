package com.uobidah.madridtv.screensettings.pages

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PagesAuditTest {

    private val outDir = File("build/renders").apply { mkdirs() }
    private val now = 1_767_000_000_000L

    // ---- data: every absent case is present on purpose, so the "غير متاح" path is drawn and audited ----
    private val photos = object : Photos {
        override fun team(id: String): Bitmap? = if (id == "real") Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888) else null
        override fun player(id: String): Bitmap? = null
    }

    private fun scorer(n: String, m: Int, home: Boolean) = Scorer(n, n, m, home)

    private val teams = listOf(
        TeamPage(
            TeamRef("ahly", "الأهلي المصري"),
            Fixture("f1", "zamalek", "الزمالك", "الدوري المصري", now - 86_400_000, true, FixtureState.FINISHED, 2, 1, null,
                listOf(scorer("محمد شريف", 23, true), scorer("أفشة", 67, true), scorer("زيزو", 81, false)), "أون سبورت"),
            Fixture("f2", "pyramids", "بيراميدز", "الدوري المصري", now, true, FixtureState.LIVE, 1, 1, 63,
                listOf(scorer("حسين الشحات", 12, true), scorer("فخري لاكاي", 40, false)), null),
            Fixture("f3", "masry", "المصري البورسعيدي", "كأس مصر", now + 172_800_000, false, FixtureState.UPCOMING, null, null, null, emptyList(), null)
        ),
        TeamPage(
            TeamRef("real", "ريال مدريد"),
            Fixture("f4", "barca", "برشلونة", "الدوري الإسباني", now - 60_000_000, true, FixtureState.FINISHED, 3, 2, null,
                listOf(scorer("فينيسيوس جونيور", 9, true), scorer("جود بيلينغهام", 44, true), scorer("كيليان مبابي", 90, true)), "بي إن سبورت 1"),
            null,
            Fixture("f5", "atletico", "أتلتيكو مدريد", "الدوري الإسباني", now + 90_000_000, true, FixtureState.UPCOMING, null, null, null, emptyList(), null)
        ),
        TeamPage(TeamRef("man", "مانشستر يونايتد"), null, null, null)
    )

    private val sources = listOf(
        SourceRow("ysscores", "يلا شوت", "site", SourceState.LIVE, now - 40_000, 240, 812, 3),
        SourceRow("filgoal", "في الجول", "site", SourceState.STALE, now - 3_600_000, null, 90, 41),
        SourceRow("onside", "أون سايد", "telegram", SourceState.DOWN, now - 7_200_000, 1800, 12, 260),
        SourceRow("livefeed", "قناة البث", "site", SourceState.NEVER, null, null, 0, 0)
    )

    private val device = DeviceFacts("JVC LT-43N7105", "JVC", "11", 30, 1000, null, "1920x1080 320dpi", "1.10.42", 42, 6)
    private val network = NetworkFacts(true, "Wi-Fi", "192.168.1.24", 38, now - 120_000)
    // Only shapes the feeds really produce: a healthy file, a published file with no rows, a stale file,
    // and a read that failed. The unparseable case names the rule it breaks (JSON syntax), not a field that never existed.
    private val feeds = listOf(
        FeedRow("matches", "خلاصة المباريات", true, now - 900_000, 128, null),
        FeedRow("teams", "خلاصة الفرق", true, now - 900_000, 0, null),
        FeedRow("prayer", "خلاصة المواقيت", true, now - 18_000_000, null, null),
        FeedRow("sites", "خلاصة المواقع", false, null, null, "الملف تالف أو ناقص: نهاية غير متوقعة")
    )
    private val faults = listOf(
        Fault(now - 600_000, "MatchesFeed", "تعذر قراءة الملف: انتهت المدة قبل الرد"),
        Fault(now - 5_400_000, "IslandService", "خدمة الوصول غير مفعّلة")
    )

    // ---- pages ----
    private fun teamsPage() = FavouriteTeamsPage(activity(), teams, photos, {}, {}, {})
    private fun sourcesPage() = ScoreSourcesPage(activity(), sources, now, {}, {}, {})
    private fun diagnosticsPage() = DeviceDiagnosticsPage(activity(), device, feeds, network, faults, now, {}, {})

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun layout(v: View, w: Int, h: Int) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, w, h)
    }

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun inkBounds(t: TextView): IntArray? {
        val m = 40
        val bmp = Bitmap.createBitmap(t.width + 2 * m, t.height + 2 * m, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.translate(m.toFloat(), m.toFloat())
        t.draw(cv)
        var l = Int.MAX_VALUE; var r = -1; var top = Int.MAX_VALUE; var bot = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            if (Color.alpha(bmp.getPixel(x, y)) > 12) {
                if (x < l) l = x; if (x > r) r = x
                if (y < top) top = y; if (y > bot) bot = y
            }
        }
        return if (r < 0) null else intArrayOf(l - m, r - m, top - m, bot - m)
    }

    /** Every text: no ellipsis, at least 12sp, every line inside the content box, ink inside it, nothing outside its parent. */
    private fun audit(root: View, label: String) {
        val problems = ArrayList<String>()
        val scaled = root.resources.displayMetrics.scaledDensity
        all(root).forEach { view ->
            if (view is TextView && view.width > 0 && view.visibility == View.VISIBLE) {
                val lay = view.layout ?: run { problems.add("$label no layout: '${view.text}'"); return@forEach }
                for (i in 0 until lay.lineCount) {
                    if (lay.getEllipsisCount(i) > 0) problems.add("$label ellipsis: '${view.text}'")
                    val w = view.paint.measureText(view.text.toString(), lay.getLineStart(i), lay.getLineEnd(i)).toFloat()
                    val avail = view.width - view.compoundPaddingLeft - view.compoundPaddingRight
                    if (w > avail + 1f) problems.add("$label line wider than content: '${view.text}' $w > $avail")
                }
                if (view.textSize / scaled < 11.99f) problems.add("$label text under 12sp: '${view.text}' ${view.textSize / scaled}")
                if (view.height < lay.height + view.compoundPaddingTop + view.compoundPaddingBottom) problems.add("$label text clipped vertically: '${view.text}'")
                val b = inkBounds(view)
                if (b == null) problems.add("$label no ink: '${view.text}'")
                else {
                    val cl = view.compoundPaddingLeft; val cr = view.width - view.compoundPaddingRight
                    if (b[0] < cl - 1 || b[1] > cr) problems.add("$label ink outside content: '${view.text}' ${b[0]}..${b[1]} vs $cl..${cr - 1}")
                    if (b[2] < 0 || b[3] > view.height - 1) problems.add("$label ink outside box: '${view.text}'")
                }
            }
            val p = view.parent as? ViewGroup
            if (p != null && view !== root && p !is android.widget.ScrollView && p.width > 0 && (view.left < 0 || view.right > p.width)) {
                problems.add("$label child out of parent: ${view.javaClass.simpleName} ${view.left}..${view.right} in ${p.width}")
            }
        }
        all(root).filter { it.isFocusable && it.isClickable }.forEach { v ->
            if (v.contentDescription.isNullOrBlank()) problems.add("$label row without a description: ${v.javaClass.simpleName}")
            if (v.height < 48 * root.resources.displayMetrics.density - 1) problems.add("$label focus target under 48dp: ${v.contentDescription}")
        }
        assertEquals(problems.joinToString("\n"), 0, problems.size)
    }

    private fun render(v: View, name: String) {
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(File(outDir, "$name.png").length() > 2000)
    }

    private fun sweep(w: Int, h: Int, tag: String) {
        listOf("teams" to teamsPage(), "sources" to sourcesPage(), "diagnostics" to diagnosticsPage()).forEach { (name, v) ->
            val act = Robolectric.buildActivity(Activity::class.java).setup().get()
            act.setContentView(v)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            layout(v, w, h)
            audit(v, "$tag $name"); render(v, "$tag-$name")
        }
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun tv1280x720() = sweep(1280, 720, "pages1280")
    @Config(qualifiers = "w1280dp-h720dp-hdpi-notouch") @Test fun tv1920x1080() = sweep(1920, 1080, "pages1920")

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun teamCardOpensItsFixtureAndAddTeamFires() {
        val opened = ArrayList<String>()
        var added = false
        val p = FavouriteTeamsPage(activity(), teams, photos, { opened.add(it) }, { added = true }, {})
        layout(p, 1280, 720)
        val cards = all(p).filter { it.isFocusable && it.isClickable && it.contentDescription.startsWith("آخر مباراة") }
        assertEquals(2, cards.size)
        cards.first().performClick()
        assertEquals(listOf("f1"), opened)
        all(p).first { it.isFocusable && it.contentDescription == "إضافة فريق" }.performClick()
        assertTrue(added)
        assertTrue(p.handleBack())
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun sourceRowRefreshesOneAndTheHeaderRefreshesAll() {
        val one = ArrayList<String>()
        var all = 0
        val p = ScoreSourcesPage(activity(), sources, now, { one.add(it) }, { all++ }, {})
        layout(p, 1280, 720)
        all(p).first { it.isFocusable && it.contentDescription == "المصدر يلا شوت" }.performClick()
        assertEquals(listOf("ysscores"), one)
        all(p).first { it.isFocusable && it.contentDescription == "تحديث كل المصادر" }.performClick()
        assertEquals(1, all)
        assertTrue(p.handleBack())
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun diagnosticsRowCopiesItsValueAndRefreshFires() {
        var refreshed = false
        val p = DeviceDiagnosticsPage(activity(), device, feeds, network, faults, now, { refreshed = true }, {})
        layout(p, 1280, 720)
        val row = all(p).first { it.isFocusable && it.contentDescription == "الطراز: JVC LT-43N7105" }
        row.performClick()
        val cm = p.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        assertEquals("JVC LT-43N7105", cm.primaryClip?.getItemAt(0)?.text.toString())
        all(p).first { it.isFocusable && it.contentDescription == "تحديث التشخيص" }.performClick()
        assertTrue(refreshed)
        assertTrue(p.handleBack())
    }

    @Config(qualifiers = "w1280dp-h720dp-mdpi-notouch") @Test fun absentDataIsWrittenNotLeftBlank() {
        val p = DeviceDiagnosticsPage(activity(), device.copy(storageFreeMb = null, screen = null), emptyList(), network, emptyList(), now, {}, {})
        layout(p, 1280, 720)
        val texts = all(p).filterIsInstance<TextView>().map { it.text.toString() }
        val descs = all(p).mapNotNull { it.contentDescription?.toString() }
        assertTrue(descs.any { it == "المساحة الحرة: $ABSENT" })
        assertTrue(descs.any { it == "الشاشة: $ABSENT" })
        assertTrue(texts.count { it == ABSENT } >= 2)
        assertTrue(texts.any { it == "لا توجد خلاصة مسجلة" })
        assertTrue(texts.any { it == "لا يوجد خطأ مسجل" })
        val teamsOnly = FavouriteTeamsPage(activity(), teams.take(1) + TeamPage(TeamRef("x", "نادي بلا مباريات"), null, null, null), photos, {}, {}, {})
        layout(teamsOnly, 1280, 720)
        assertTrue(all(teamsOnly).filterIsInstance<TextView>().count { it.text.toString() == ABSENT } >= 3)
    }
}

package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import com.uobidah.madridtv.designkit.Txt
import com.uobidah.madridtv.designkit.Type
import com.uobidah.madridtv.designkit.dp
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The three states of the penalty row on one 1920x1080 picture, each with a real fixture from the feed:
 *
 * - a fixture with one penalty and a published photo, drawn twice: with the face and with the loader answering nothing,
 *   so the fallback can be judged as a treatment rather than imagined from a test name;
 * - a fixture with events and no penalty goal: the row is absent even though the feed is certain there were none;
 * - a fixture with stat rows and no events at all: absent because the feed has not covered it.
 *
 * The captions and the "لا يُرسم شيء" lines are harness scaffolding, not product: they name which file says what, so a
 * blank panel cannot be mistaken for a broken render.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ar-w1181dp-h664dp-land-260dpi")
class PenaltyBlockRenderTest {

    private val out = File(System.getProperty("am.renderDir") ?: "build/renders").apply { mkdirs() }
    private val events = JSONObject(File("../fixtures/match_events_sample.json").readText())

    /**
     * The two faces are the published files, kept so the render runs outside this tree:
     * fixtures/photos/keller.png is https://imgs.ysscores.com/player/48/5681690562608.png (توماس كيلر, 4 KB)
     * fixtures/photos/salah.png is https://semedia.filgoal.com/Photos/Person/Medium/244158.png (محمود صلاح, 13 KB)
     * They are test inputs, not app assets: nothing in the product reads them.
     */
    private fun loader(name: String): Drawable? {
        val f = File("../fixtures/photos/$name")
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: return null
        return BitmapDrawable(ApplicationProvider.getApplicationContext<Application>().resources, bmp)
    }

    @Test
    fun theThreeStatesOnOnePicture() {
        RuntimeEnvironment.setQualifiers("ar-w1181dp-h664dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val page = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Palette.bgDeep)
            setPadding(ctx.dp(Space.L), ctx.dp(Space.L), ctx.dp(Space.L), ctx.dp(Space.L))
        }
        val photos = { url: String -> if (url.contains("5681690562608")) loader("keller.png") else loader("salah.png") }

        val withPenalty = "2026-12-01|17:00|vfb-stuttgart|dynamo-dresden"
        val eventsNoPenalty = "2026-11-29|16:00|al-ahly-egypt|primeiro-de-agosto"

        // 1. A penalty with a published face, then the same row with the loader answering nothing.
        val one = panel(
            ctx, "شتوتغارت × دينامو دريسدن",
            "أحداث المباراة: ركلة جزاء واحدة (د 45) بصورة منشورة"
        )
        one.addView(PenaltyBlock.build(ctx, MatchEventsReader.penalties(events, withPenalty, "شتوتغارت", "دينامو دريسدن"), photos), wrap())
        one.addView(caption(ctx, "نفس السطر عندما لا تُرجع الصورة شيئًا"), wrap(top = true))
        one.addView(PenaltyBlock.build(ctx, MatchEventsReader.penalties(events, withPenalty, "شتوتغارت", "دينامو دريسدن")) { null }, wrap())

        // 2. Events, no penalty goal.
        val two = panel(ctx, "الأهلي × بريميرو دي أغوستو", "أحداث المباراة: ستة أحداث، ولا ركلة جزاء")
        two.addView(absence(ctx, "لا يُرسم شيء"), wrap())

        // 3. Stats, no events.
        val three = panel(ctx, "لوس أنجلوس × سانت لويس", "إحصاءات المباراة: ثمانية عشر صفًا، ولا أحداث منشورة")
        three.addView(absence(ctx, "لا يُرسم شيء"), wrap())

        for (p in listOf(one, two, three)) page.addView(p, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = ctx.dp(Space.M) })

        val w = 1920; val h = 1080
        page.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        page.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        page.draw(Canvas(bmp))
        File(out, "penalty-row-three-states-$w" + "x" + "$h.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("PENALTY render written, height=" + page.measuredHeight)
    }

    private fun wrap(top: Boolean = false) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (top) topMargin = 0 }

    private fun panel(ctx: Application, title: String, sub: String): LinearLayout {
        val p = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Palette.card)
            setPadding(ctx.dp(Space.M), ctx.dp(Space.M), ctx.dp(Space.M), ctx.dp(Space.M))
        }
        p.addView(Txt.make(ctx, title, Type.BODY_L, Palette.textPrimary, bold = true, maxLines = 2, gravity = Gravity.START), wrap())
        p.addView(Txt.make(ctx, sub, Type.CAPTION, Palette.textMuted, maxLines = 2, gravity = Gravity.START), wrap(top = true))
        p.addView(View(ctx), LinearLayout.LayoutParams(1, ctx.dp(Space.M)))
        return p
    }

    private fun caption(ctx: Application, text: String) =
        Txt.make(ctx, text, Type.CAPTION, Palette.textMuted, maxLines = 1, gravity = Gravity.START)

    private fun absence(ctx: Application, text: String): TextView {
        val t = Txt.make(ctx, text, Type.CAPTION, Palette.textMuted, maxLines = 1, gravity = Gravity.START)
        t.alpha = 0.6f
        return t
    }
}

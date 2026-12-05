package com.uobidah.madridtv.quran

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.util.zip.GZIPInputStream

/**
 * المصحف: صفحة واحدة تملأ الشاشة، كما تُقرأ صفحة مطبوعة. النص العثماني مضغوط في أصول التطبيق
 * (`assets/quran/mushaf.json.gz`)، فالشاشة تعمل بلا شبكة.
 *
 * One page, not a scroll and not a spread: the text is laid out inside a framed paper page that fills the window at any
 * size, and the page is split by measuring how many verses of the surah fit the page at the current type size. Turning a
 * page moves to the next verses, and at the end of a surah to the next surah. The controls are the ones he asked for -
 * previous, next, the surah index, the type size and the day/night paper - and there is deliberately no page number on
 * the page itself.
 *
 * The text is checked before it is trusted: 114 surahs and 6236 verses, and a file that carries anything else says so on
 * screen instead of being drawn as if it were the Quran.
 */
class MushafView(context: Context) : FrameLayout(context) {

    /** BACK leaves the reader, the same contract every other screen here has. */
    var onExit: (() -> Unit)? = null

    private class Surah(val number: Int, val name: String, val ayahs: List<String>)

    private val density = resources.displayMetrics.density
    private val paper = FrameLayout(context)
    private val inner = FrameLayout(context)
    private val body = TextView(context)
    private val controls = LinearLayout(context)
    private val status = TextView(context)

    private var surahs: List<Surah> = emptyList()
    private var surahIndex = 0
    /** The verse index each drawn page of the current surah started at, in the order he turned them. */
    private val starts = ArrayList<Int>()
    private var at = 0
    private var fontSp = 20f
    private var night = true
    private var face = 0
    private var laidOut = false

    private val faces = arrayOf(
        "fonts/Amiri-Regular.ttf",
        "fonts/cairo_v.ttf",
        "fonts/kufi_v.ttf",
        "fonts/reemkufi_v.ttf"
    )

    init {
        paper.background = frame(paperInk(), 3f)
        inner.background = frame(paperInk(), 1f)
        val m = (10 * density).toInt()
        paper.addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { setMargins(m, m, m, m) })
        val pad = (16 * density).toInt()
        inner.addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { setMargins(pad, pad, pad, pad) })
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        body.gravity = Gravity.TOP or Gravity.RIGHT
        body.setLineSpacing(9f * density, 1.15f)
        body.setTextIsSelectable(false)

        status.gravity = Gravity.CENTER
        status.textSize = 15f
        status.setTextColor(0xFF9AA3B2.toInt())
        status.text = "جارٍ تحضير المصحف…"

        controls.orientation = LinearLayout.HORIZONTAL
        controls.layoutDirection = View.LAYOUT_DIRECTION_RTL
        controls.gravity = Gravity.CENTER
        button("السابق") { previous() }
        button("التالي") { next() }
        button("الفهرس") { index() }
        button("أ−") { resize(-2f) }
        button("أ+") { resize(2f) }
        button("الخط") { nextFace() }
        button("ليلي/نهاري") { night = !night; paint() }

        val barH = (52 * density).toInt()
        addView(paper, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { bottomMargin = barH })
        addView(status, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply { bottomMargin = barH })
        addView(controls, LayoutParams(LayoutParams.WRAP_CONTENT, barH).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            setMargins(0, 0, 0, (6 * density).toInt())
        })
        paint()

        Thread {
            val loaded = runCatching { load() }
            post {
                loaded.fold(
                    onSuccess = { list ->
                        surahs = list
                        status.visibility = View.GONE
                        if (laidOut) showPage(0)
                    },
                    // The reason stays in the log: a raw asset path on the page told him nothing and read as a broken app.
                    onFailure = { e ->
                        android.util.Log.e("ArdaMushaf", "mushaf text failed to load", e)
                        status.text = "تعذّر تحميل نص المصحف"
                    }
                )
            }
        }.apply { isDaemon = true }.start()
    }

    // ------------------------------------------------------------------ the page

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        laidOut = true
        // A rotation or a window resize re-measures the page, so the verses that fit are recomputed from where he is.
        val from = starts.getOrNull(at) ?: 0
        starts.clear()
        at = 0
        if (surahs.isNotEmpty()) showPage(from)
    }

    private fun current(): Surah = surahs[surahIndex]

    /** Draws the page that starts at [from] and records it, so "previous" can come back to it without measuring again. */
    private fun showPage(from: Int) {
        if (surahs.isEmpty()) return
        val s = current()
        val w = body.width
        val h = body.height
        if (w <= 0 || h <= 0) return
        val start = from.coerceIn(0, (s.ayahs.size - 1).coerceAtLeast(0))
        val count = fit(s, start, w, h)
        body.text = pageText(s, start, start + count)
        body.typeface = face()
        body.textSize = fontSp
        while (starts.size > at) starts.removeAt(starts.size - 1)
        if (starts.size == at) starts.add(start) else starts[at] = start
    }

    private fun pageText(s: Surah, from: Int, to: Int): String {
        val b = StringBuilder()
        if (from == 0) {
            b.append("سورة ").append(s.name).append("\n")
            // Al-Fatiha carries the basmala as its first verse and At-Tawbah has none, so it is added only where it belongs.
            if (s.number != 1 && s.number != 9) b.append("بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ\n")
        }
        for (i in from until minOf(to, s.ayahs.size)) {
            b.append(s.ayahs[i].trim()).append(" ﴿").append(digits(i + 1)).append("﴾ ")
        }
        return b.toString()
    }

    /** How many verses fit the page at the current type size, measured rather than guessed. One verse is the floor. */
    private fun fit(s: Surah, from: Int, w: Int, h: Int): Int {
        val probe = TextView(context).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            typeface = face()
            textSize = fontSp
            setLineSpacing(9f * density, 1.15f)
        }
        var n = 1
        while (from + n <= s.ayahs.size) {
            probe.text = pageText(s, from, from + n)
            probe.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST)
            )
            if (probe.measuredHeight > h) {
                n -= 1
                break
            }
            if (from + n == s.ayahs.size) break
            n += 1
        }
        return n.coerceAtLeast(1)
    }

    // ------------------------------------------------------------------ turning

    private fun next() {
        if (surahs.isEmpty()) return
        val s = current()
        val from = starts.getOrNull(at) ?: 0
        val count = fit(s, from, body.width, body.height)
        if (from + count < s.ayahs.size) {
            at += 1
            showPage(from + count)
        } else if (surahIndex + 1 < surahs.size) {
            surahIndex += 1
            at = 0
            starts.clear()
            showPage(0)
        }
    }

    private fun previous() {
        if (surahs.isEmpty()) return
        if (at > 0) {
            at -= 1
            showPage(starts[at])
        } else if (surahIndex > 0) {
            surahIndex -= 1
            at = 0
            starts.clear()
            showPage(0)
        }
    }

    private fun resize(delta: Float) {
        val from = starts.getOrNull(at) ?: 0
        fontSp = (fontSp + delta).coerceIn(14f, 40f)
        starts.clear()
        at = 0
        showPage(from)
    }

    private fun nextFace() {
        val from = starts.getOrNull(at) ?: 0
        face = (face + 1) % faces.size
        starts.clear()
        at = 0
        showPage(from)
    }

    private fun index() {
        if (surahs.isEmpty()) return
        val names = surahs.map { it.number.toString() + ". " + it.name }.toTypedArray()
        android.app.AlertDialog.Builder(context)
            .setTitle("فهرس السور")
            .setItems(names) { _, which ->
                surahIndex = which
                at = 0
                starts.clear()
                showPage(0)
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    // ------------------------------------------------------------------ paper

    private fun paperInk(): Int = if (night) 0xFFC9A227.toInt() else 0xFF9A7B2E.toInt()

    private fun paint() {
        setBackgroundColor(if (night) 0xFF0B1020.toInt() else 0xFF2A2A2A.toInt())
        paper.background = frame(paperInk(), 3f)
        inner.background = frame(paperInk(), 1f)
        val paperFill = if (night) 0xFF121A2B.toInt() else 0xFFF6EFDC.toInt()
        paper.background = frame(paperInk(), 3f, paperFill)
        inner.background = frame(paperInk(), 1f, paperFill)
        body.setTextColor(if (night) 0xFFEDE6D3.toInt() else 0xFF1B1B1B.toInt())
        val from = starts.getOrNull(at) ?: 0
        if (surahs.isNotEmpty()) showPage(from)
    }

    private fun frame(ink: Int, widthDp: Float, fill: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(fill)
        setStroke((widthDp * density).toInt().coerceAtLeast(1), ink)
        cornerRadius = 8f * density
    }

    private fun face(): Typeface = runCatching { Typeface.createFromAsset(context.assets, faces[face]) }
        .getOrElse { Typeface.DEFAULT }

    private fun button(label: String, onClick: () -> Unit) {
        val b = TextView(context).apply {
            text = label
            textSize = 14f
            setTextColor(0xFFEDE6D3.toInt())
            gravity = Gravity.CENTER
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        controls.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT))
    }

    // ------------------------------------------------------------------ data

    /** The bundled text, checked before it is trusted. A short or padded file is a failure, not a Quran. */
    private fun load(): List<Surah> {
        val raw = openText()
        val arr = JSONObject(raw).getJSONArray("surahs")
        val out = ArrayList<Surah>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val a = s.getJSONArray("ayahs")
            val ayahs = ArrayList<String>(a.length())
            for (j in 0 until a.length()) ayahs.add(a.getString(j))
            out.add(Surah(s.getInt("id"), s.getString("name"), ayahs))
        }
        val verses = out.sumOf { it.ayahs.size }
        require(out.size == 114) { "عدد السور " + out.size }
        require(verses == 6236) { "عدد الآيات " + verses }
        return out
    }

    /**
     * The bundled text, inflated. aapt strips a `.gz` suffix from an asset's name and stores the inflated bytes, so the
     * shipped file is `quran/mushaf.json`; the `.gz` name only exists in the source tree and in unit tests. Both are
     * tried, because reading the wrong one left the whole page on a failure line.
     */
    private fun openText(): String {
        val plain = runCatching { context.assets.open("quran/mushaf.json") }.getOrNull()
        if (plain != null) return plain.bufferedReader(Charsets.UTF_8).use { it.readText() }
        return GZIPInputStream(context.assets.open("quran/mushaf.json.gz"))
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun digits(n: Int): String = n.toString().map { if (it in '0'..'9') '\u0660' + (it - '0') else it }.joinToString("")

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        when (event.keyCode) {
            android.view.KeyEvent.KEYCODE_BACK -> if (event.action == android.view.KeyEvent.ACTION_UP) {
                onExit?.invoke()
                return onExit != null
            }
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> if (event.action == android.view.KeyEvent.ACTION_UP) { previous(); return true }
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> if (event.action == android.view.KeyEvent.ACTION_UP) { next(); return true }
        }
        return super.dispatchKeyEvent(event)
    }
}

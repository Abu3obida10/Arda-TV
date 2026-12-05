package com.uobidah.madridtv.quran

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject

/**
 * المصحف: القراءة نفسها، لا مشغّل ولا قائمة اختيار. النص العثماني مضغوط في أصول التطبيق
 * (`assets/quran/mushaf.json`)، فالشاشة تعمل بلا شبكة، وتُمرَّر بإصبع واحد على الهاتف وبالريموت على التلفاز.
 *
 * The text is the Uthmani edition the app bundles, one surah after another, each verse closed by its number in
 * Arabic-Indic digits inside ornamental brackets. It is validated before it is shown: 114 surahs and 6236 verses, and a
 * file that does not carry both is reported on screen instead of drawn as if it were the Quran.
 */
class MushafView(context: Context) : FrameLayout(context) {

    /** BACK leaves the reader, the same contract every other screen here has. */
    var onExit: (() -> Unit)? = null

    private val scroll = ScrollView(context)
    private val column = LinearLayout(context)
    private val density = resources.displayMetrics.density

    init {
        setBackgroundColor(0xFF0A0F1E.toInt())
        column.orientation = LinearLayout.VERTICAL
        column.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val pad = (18 * density).toInt()
        column.setPadding(pad, pad, pad, pad)
        scroll.addView(column, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        heading("المصحف الشريف", 26f)
        note("النص العثماني · ١١٤ سورة · ٦٢٣٦ آية")
        Thread {
            val loaded = runCatching { load() }
            post {
                loaded.fold(
                    onSuccess = { surahs -> surahs.forEach { draw(it) } },
                    onFailure = { e -> note("تعذّر تحميل النص: " + (e.message ?: e.javaClass.simpleName)) }
                )
            }
        }.apply { isDaemon = true }.start()
    }

    private class Surah(val number: Int, val name: String, val ayahs: List<String>)

    /** The bundled text, checked before it is trusted. A short or padded file is a failure, not a Quran. */
    private fun load(): List<Surah> {
        // The text is stored gzipped: 1.38 MB of Arabic JSON is 270 KB compressed, and the reader pays a few
        // milliseconds once to unpack it instead of carrying a megabyte in every install.
        val raw = java.util.zip.GZIPInputStream(context.assets.open("quran/mushaf.json.gz"))
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(raw)
        val arr = root.getJSONArray("surahs")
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

    private fun draw(s: Surah) {
        heading("سورة " + s.name, 22f)
        val body = StringBuilder()
        s.ayahs.forEachIndexed { i, text ->
            body.append(text.trim()).append(" ﴿").append(digits(i + 1)).append("﴾ ")
        }
        val t = TextView(context).apply {
            text = body.toString()
            textSize = 19f
            setLineSpacing(10f * density, 1.25f)
            setTextColor(0xFFF3F0E6.toInt())
            gravity = Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, (4 * density).toInt(), 0, (16 * density).toInt())
        }
        column.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun heading(text: String, sizeSp: Float) {
        val t = TextView(context).apply {
            this.text = text
            textSize = sizeSp
            setTextColor(0xFFD8B45A.toInt())
            gravity = Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, (14 * density).toInt(), 0, (2 * density).toInt())
        }
        column.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun note(text: String) {
        val t = TextView(context).apply {
            this.text = text
            textSize = 13f
            setTextColor(0xFF9AA3B2.toInt())
            gravity = Gravity.RIGHT
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        column.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun digits(n: Int): String = n.toString().map { if (it in '0'..'9') '\u0660' + (it - '0') else it }.joinToString("")

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK && event.action == android.view.KeyEvent.ACTION_UP) {
            onExit?.invoke()
            return onExit != null
        }
        return super.dispatchKeyEvent(event)
    }
}

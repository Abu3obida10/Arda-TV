package com.uobidah.madridlauncher.feature.deen.data

import com.uobidah.madridlauncher.feature.deen.model.AdhkarBook
import com.uobidah.madridlauncher.feature.deen.model.AdhkarChapter
import com.uobidah.madridlauncher.feature.deen.model.AdhkarOccasion
import com.uobidah.madridlauncher.feature.deen.model.Dhikr
import com.uobidah.madridlauncher.feature.deen.model.DhikrRepeat
import com.uobidah.madridlauncher.feature.deen.model.RepeatScope
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Loads حصن المسلم from its asset. 240 KB, so it is parsed whole, once, off the main thread.
 * Nothing in here edits the text: every string is the asset's own.
 */
object AdhkarRepository {

    fun load(source: DeenAssetSource, path: String = DeenAssets.ADHKAR): AdhkarBook {
        val bytes = source.read(path)
        return parse(String(bytes, Charsets.UTF_8))
    }

    fun parse(json: String): AdhkarBook {
        try {
            val root = JSONObject(json)
            val meta = root.optJSONObject("meta")
            val occasions = ArrayList<AdhkarOccasion>()
            val occasionsArray = root.optJSONArray("occasions") ?: JSONArray()
            for (i in 0 until occasionsArray.length()) {
                val o = occasionsArray.optJSONObject(i) ?: continue
                val id = o.optString("id")
                if (id.isEmpty()) continue
                occasions.add(AdhkarOccasion(id = id, label = o.optString("label", id)))
            }
            val chapters = ArrayList<AdhkarChapter>()
            val chaptersArray = root.optJSONArray("chapters") ?: JSONArray()
            for (i in 0 until chaptersArray.length()) {
                val c = chaptersArray.optJSONObject(i) ?: continue
                val id = c.optString("id")
                if (id.isEmpty()) continue
                val title = c.optString("title")
                chapters.add(
                    AdhkarChapter(
                        id = id,
                        n = c.optInt("n", chapters.size + 1),
                        title = title,
                        titlePlain = c.optString("title_plain", title),
                        occasions = stringList(c.optJSONArray("occasion"))
                    )
                )
            }
            val items = ArrayList<Dhikr>()
            val itemsArray = root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until itemsArray.length()) {
                val d = itemsArray.optJSONObject(i) ?: continue
                val id = d.optString("id")
                if (id.isEmpty()) continue
                val repeatObject = d.optJSONObject("repeat")
                val repeat = if (repeatObject == null) {
                    DhikrRepeat.None
                } else {
                    DhikrRepeat(
                        count = if (repeatObject.isNull("count")) null else repeatObject.optInt("count"),
                        scope = RepeatScope.from(if (repeatObject.isNull("scope")) null else repeatObject.optString("scope")),
                        badge = repeatObject.optBoolean("badge", false),
                        inText = repeatObject.optBoolean("in_text", false),
                        label = if (repeatObject.isNull("label")) null else repeatObject.optString("label").takeIf { it.isNotEmpty() }
                    )
                }
                items.add(
                    Dhikr(
                        id = id,
                        n = d.optInt("n", items.size + 1),
                        chapterId = d.optString("chapter"),
                        text = d.optString("text"),
                        reference = d.optString("reference"),
                        repeat = repeat,
                        occasions = stringList(d.optJSONArray("occasion"))
                    )
                )
            }
            if (chapters.isEmpty() || items.isEmpty()) {
                throw DeenDataException("adhkar asset holds no chapters or no items")
            }
            return AdhkarBook(
                title = meta?.optString("title").orEmpty().ifEmpty { "حصن المسلم" },
                author = meta?.optString("author").orEmpty(),
                occasions = occasions,
                chapters = chapters,
                items = items
            )
        } catch (e: JSONException) {
            throw DeenDataException("adhkar asset is not valid JSON", e)
        }
    }

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val out = ArrayList<String>(array.length())
        for (i in 0 until array.length()) {
            val value = array.optString(i)
            if (value.isNotEmpty()) out.add(value)
        }
        return out
    }
}

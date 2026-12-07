package com.uobidah.madridlauncher.feature.deen.model

/** One chip on the occasion rail. */
data class AdhkarOccasion(val id: String, val label: String)

/** One chapter (باب) of the book. Titles are the edition's own wording. */
data class AdhkarChapter(
    val id: String,
    val n: Int,
    val title: String,
    val titlePlain: String,
    val occasions: List<String>
)

/** What the collection's count applies to. */
enum class RepeatScope(val raw: String) {
    DHIKR("dhikr"),
    PHRASE("phrase"),
    PART("part"),
    NONE("");

    companion object {
        fun from(raw: String?): RepeatScope = when (raw) {
            "dhikr" -> DHIKR
            "phrase" -> PHRASE
            "part" -> PART
            else -> NONE
        }
    }
}

/**
 * The count as the collection gives it. A count that is not in the asset does not exist: nothing
 * here is inferred, and [label] is the pre-composed Arabic badge, never built in Kotlin.
 */
data class DhikrRepeat(
    val count: Int?,
    val scope: RepeatScope,
    val badge: Boolean,
    val inText: Boolean,
    val label: String?
) {
    /** True only when the count is the whole dhikr's and the asset supplies a badge. */
    val showsBadge: Boolean get() = badge && scope == RepeatScope.DHIKR && !label.isNullOrBlank()

    companion object {
        val None = DhikrRepeat(null, RepeatScope.NONE, false, false, null)
    }
}

/** One dhikr, verbatim. */
data class Dhikr(
    val id: String,
    val n: Int,
    val chapterId: String,
    val text: String,
    val reference: String,
    val repeat: DhikrRepeat,
    val occasions: List<String>
)

/** The loaded book: 132 chapters, 267 adhkar, 21 occasion chips. */
class AdhkarBook(
    val title: String,
    val author: String,
    val occasions: List<AdhkarOccasion>,
    val chapters: List<AdhkarChapter>,
    val items: List<Dhikr>
) {
    private val byChapter: Map<String, List<Dhikr>> = items.groupBy { it.chapterId }
    private val byId: Map<String, AdhkarChapter> = chapters.associateBy { it.id }

    fun itemsOf(chapterId: String): List<Dhikr> = byChapter[chapterId].orEmpty()

    fun chapter(chapterId: String): AdhkarChapter? = byId[chapterId]

    /** Chapters in book order, filtered by occasion when one is selected. */
    fun chapters(occasionId: String?): List<AdhkarChapter> =
        if (occasionId == null) chapters else chapters.filter { occasionId in it.occasions }

    fun occasionLabel(occasionId: String): String =
        occasions.firstOrNull { it.id == occasionId }?.label ?: occasionId

    /** The chapter's own occasion label, for the chapter header. */
    fun chapterOccasionLabel(chapter: AdhkarChapter): String? =
        chapter.occasions.firstOrNull()?.let { occasionLabel(it) }
}

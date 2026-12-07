import com.uobidah.madridlauncher.feature.deen.data.AdhkarRepository
import com.uobidah.madridlauncher.feature.deen.data.DeenAssetSource
import com.uobidah.madridlauncher.feature.deen.data.QuranRepository
import java.io.File
import java.security.MessageDigest

private fun sha(text: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder()
    for (b in digest) sb.append(String.format("%02x", b))
    return sb.toString()
}

private class FileAssets(private val quran: String, private val adhkar: String) : DeenAssetSource {
    override fun read(path: String): ByteArray = when {
        path.endsWith("quran_hafs.json") -> File(quran).readBytes()
        path.endsWith("hisn_al_muslim.json") -> File(adhkar).readBytes()
        else -> throw IllegalArgumentException("unexpected asset $path")
    }
}

fun main(args: Array<String>) {
    val assets = FileAssets(args[0], args[1])
    val started = System.currentTimeMillis()
    val quran = QuranRepository.load(assets)
    val quranMillis = System.currentTimeMillis() - started

    println("quran.suras=${quran.suras.size}")
    println("quran.ayahCount=${quran.ayahCount}")
    println("quran.pageCount=${quran.pageCount}")
    println("quran.juz=${quran.juz.size}")
    println("quran.copyright=${quran.copyright}")
    println("quran.loadMillis=$quranMillis")

    val allAyahs = StringBuilder()
    for (sura in 1..114) {
        for (ayah in quran.ayahsOfSura(sura)) {
            if (allAyahs.isNotEmpty()) allAyahs.append('\u0001')
            allAyahs.append(ayah.text)
        }
    }
    println("quran.ayahDigest=${sha(allAyahs.toString())}")

    val pageRows = StringBuilder()
    for (n in 1..quran.pageCount) {
        val page = quran.page(n)
        if (pageRows.isNotEmpty()) pageRows.append('\u0001')
        val first = page.ayahs.firstOrNull()
        val last = page.ayahs.lastOrNull()
        pageRows.append("$n:${page.ayahs.size}:${first?.sura}:${first?.aya}:${last?.sura}:${last?.aya}")
    }
    println("quran.pageDigest=${sha(pageRows.toString())}")

    println("quran.page1.count=${quran.page(1).ayahs.size}")
    println("quran.page1.first=${quran.page(1).ayahs.first().text}")
    println("quran.page604.lastSura=${quran.page(604).ayahs.last().sura}:${quran.page(604).ayahs.last().aya}")
    for (s in listOf(1, 2, 3, 9, 112, 114)) println("quran.pageOfSura[$s]=${quran.pageOfSura(s)}")
    println("quran.ayah2_255=${sha(quran.ayah(2, 255)?.text ?: "MISSING")}")
    println("quran.ayah114_6=${sha(quran.ayah(114, 6)?.text ?: "MISSING")}")
    println("quran.ayah9_1=${sha(quran.ayah(9, 1)?.text ?: "MISSING")}")
    println("quran.ayahOutOfRange=${quran.ayah(2, 287) == null}")

    val adhkarStarted = System.currentTimeMillis()
    val book = AdhkarRepository.load(assets)
    println("adhkar.loadMillis=${System.currentTimeMillis() - adhkarStarted}")
    println("adhkar.chapters=${book.chapters.size}")
    println("adhkar.items=${book.items.size}")
    println("adhkar.occasions=${book.occasions.size}")
    println("adhkar.badges=${book.items.count { it.repeat.showsBadge }}")
    println("adhkar.itemsDigest=${sha(book.items.joinToString("\u0001") { it.text })}")
    println("adhkar.refDigest=${sha(book.items.joinToString("\u0001") { it.reference })}")
    println("adhkar.titleDigest=${sha(book.chapters.joinToString("\u0001") { it.title })}")
    println("adhkar.ch01.title=${book.chapter("ch-01")?.title}")
    println("adhkar.ch01.plain=${book.chapter("ch-01")?.titlePlain}")
    println("adhkar.ch27.items=${book.itemsOf("ch-27").size}")
    println("adhkar.ch132.items=${book.itemsOf("ch-132").size}")
    println("adhkar.morningEveningChapters=${book.chapters("morning_evening").size}")
    println("adhkar.prayerChapters=${book.chapters("prayer").size}")
    println("adhkar.sumOfChapterItems=${book.chapters.sumOf { book.itemsOf(it.id).size }}")
    println("adhkar.firstItem=${book.items.first().id}|${book.items.first().chapterId}|${book.items.first().text}")
    val badge = book.items.first { it.repeat.showsBadge }
    println("adhkar.firstBadge=${badge.id}|${badge.repeat.label}|${badge.repeat.scope.raw}|${badge.repeat.inText}")
    println("adhkar.scopes=" + book.items.groupingBy { it.repeat.scope.raw }.eachCount().toSortedMap())
}

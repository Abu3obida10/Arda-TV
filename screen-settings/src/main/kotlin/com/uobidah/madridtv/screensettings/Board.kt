package com.uobidah.madridtv.screensettings

sealed interface Entry {
    data class Switch(val key: SettingKey) : Entry
    data class Choose(val key: ChoiceKey) : Entry
    data class Open(val destination: Destination) : Entry
}

data class Part(val id: PartId, val entries: List<Entry>) {
    val titleAr: String get() = id.titleAr
}

data class Section(val id: SectionId, val parts: List<Part>) {
    val rows: List<Entry> get() = parts.flatMap { it.entries }
}

/** The board is derived from the key registries and the destination list, never typed twice. Choices lead each part, then switches, then pages. */
object Board {
    val sections: List<Section> = SectionId.values().map { s ->
        Section(s, PartId.values().filter { it.section == s }.map { p ->
            val choices = ChoiceKey.values().filter { it.part == p }.map { Entry.Choose(it) }
            val switches = SettingKey.values().filter { it.part == p }.map { Entry.Switch(it) }
            val opens = Destination.values().filter { it.part == p }.map { Entry.Open(it) }
            Part(p, choices + switches + opens)
        })
    }

    fun section(id: SectionId): Section = sections.first { it.id == id }
}

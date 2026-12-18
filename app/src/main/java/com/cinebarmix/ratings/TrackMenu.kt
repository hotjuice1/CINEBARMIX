package com.cinebarmix.ratings

internal enum class TrackKind(val caption: String) {
    VIDEO("Качество"), AUDIO("Звук"), TEXT("Субтитры")
}

internal data class TrackChoice(
    val kind: TrackKind,
    val label: String,
    val group: Int,
    val index: Int,
    val selected: Boolean
)

internal data class MenuEntry(val kind: TrackKind, val label: String, val choice: TrackChoice? = null)

internal fun trackMenu(tracks: List<TrackChoice>): List<MenuEntry> = buildList {
    for (kind in TrackKind.values()) {
        val choices = tracks.filter { it.kind == kind }
        if (choices.isEmpty()) continue
        val prefix = kind.caption + " · "
        add(MenuEntry(kind, prefix + if (kind == TrackKind.TEXT) "Выкл." else "Авто"))
        choices.forEachIndexed { i, track ->
            val suffix = if (choices.count { it.label == track.label } > 1) " №${i + 1}" else ""
            add(MenuEntry(kind, prefix + track.label + suffix + if (track.selected) "  ✓" else "", track))
        }
    }
}

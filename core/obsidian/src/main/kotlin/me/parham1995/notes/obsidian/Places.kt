package me.parham1995.notes.obsidian

/**
 * The pages a window shows instead of a note (`redesign.md` in notes-linux's
 * `docs/specs/`, section 3), by the id a `daftar://open?path=<id>` link
 * names them with (section 3.7). The Tasks views are places of their own
 * here, since a link may name one.
 */
enum class Place(
    val id: String,
    /** The place's name, as the notice of a place not built yet says it. */
    val title: String,
) {
    INBOX("inbox", "Inbox"),
    TODAY("today", "Today"),
    UPCOMING("upcoming", "Upcoming"),
    TASKS("tasks", "Tasks"),
    READY("ready", "Ready"),
    WAITING("waiting", "Waiting"),
    BOARD("board", "Board"),
    EPICS("epics", "Epics"),
    JOB_SEARCH("job-search", "Job Search"),
    REVIEW("review", "Review"),
    WEEKLY_REVIEW("weekly-review", "Weekly Review"),
    REVIEW_CARDS("review-cards", "Review Cards"),
    UPDATES("updates", "Updates"),
}

/** What a `daftar://open?path=<id>` link opens. */
sealed interface PlaceLink {
    /** The place, which this app has. */
    data class Open(
        val place: Place,
    ) : PlaceLink

    /** A place this app has not built yet: Today opens, with a notice naming [place]. */
    data class NotBuilt(
        val place: Place,
    ) : PlaceLink

    /** No app knows [id]: nothing opens, and the app says `No place is called “<id>”.` */
    data class Unknown(
        val id: String,
    ) : PlaceLink
}

object Places {
    /** The places Daftar for Android has in this release. */
    val ANDROID: Set<Place> =
        setOf(Place.TODAY, Place.UPCOMING, Place.TASKS, Place.READY, Place.WAITING, Place.BOARD, Place.EPICS)

    /** The old names a link may still use. */
    private val OLD = mapOf("jobs" to Place.JOB_SEARCH, "drill" to Place.REVIEW_CARDS)

    /** What a link to [id] opens in an app that has [built]. */
    fun link(
        id: String,
        built: Set<Place> = ANDROID,
    ): PlaceLink {
        val place = Place.entries.firstOrNull { it.id == id } ?: OLD[id] ?: return PlaceLink.Unknown(id)
        return if (place in built) PlaceLink.Open(place) else PlaceLink.NotBuilt(place)
    }
}

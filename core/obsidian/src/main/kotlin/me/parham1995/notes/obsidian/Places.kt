package me.parham1995.notes.obsidian

/**
 * The pages a window shows instead of a note (`redesign.md` in daftar-linux's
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
    TRACKERS("trackers", "Trackers"),
    DATES_AHEAD("dates-ahead", "Dates Ahead"),
    SHOPPING("shopping", "Shopping List"),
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
        setOf(
            Place.INBOX,
            Place.TODAY,
            Place.UPCOMING,
            Place.TASKS,
            Place.READY,
            Place.WAITING,
            Place.BOARD,
            Place.EPICS,
            Place.JOB_SEARCH,
            Place.TRACKERS,
            Place.DATES_AHEAD,
            Place.SHOPPING,
        )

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

/** The four groups of the drawer's places (section 3.1), in their order. */
enum class DrawerSection { NOW, WORK, AREAS, NOTES }

/** A section of the drawer and the ids of its rows, in order. */
data class DrawerGroup(
    val section: DrawerSection,
    val rows: List<String>,
)

/**
 * The drawer's places on the phone (`redesign.md`, sections 3.1 and 4.3):
 * Now (Inbox, Today, Upcoming, Trackers, Dates Ahead, Shopping List), Work
 * (Tasks, Epics; Job Search and Review when the phone has them, and Review
 * Late Tasks), the areas in their order and No area, then the
 * notes' parts the drawer had before (Bookmarks, Recent, the files). Rows
 * the vault's `[sidebar] hidden` names are left out, and a section whose
 * rows are all hidden is not drawn. The rows are fixed: none comes or goes
 * with what the vault's notes hold. Three are there only when the vault
 * offers them, by its settings: Trackers, Shopping List and, in one that can
 * be written, Review Late Tasks.
 */
object DrawerPlaces {
    const val AREA = "area:"
    const val NO_AREA = "area:none"
    const val BOOKMARKS = "bookmarks"
    const val RECENT = "recent"
    const val FILES = "files"

    /** The guided review: a row that opens it, and no place of its own. */
    const val REVIEW_LATE = "review-late"

    /**
     * The ids of the drawer's rows, by section, for the area ids [areas] in
     * their order. [offered] names those of Trackers, Shopping List and
     * [REVIEW_LATE] that the vault has.
     */
    fun groups(
        areas: List<String>,
        hidden: Set<String> = emptySet(),
        built: Set<Place> = Places.ANDROID,
        offered: Set<String> = emptySet(),
    ): List<DrawerGroup> {
        val now =
            listOf(Place.INBOX, Place.TODAY, Place.UPCOMING, Place.TRACKERS, Place.DATES_AHEAD, Place.SHOPPING)
                .filter { it in built && (it !in BY_SETTING || it.id in offered) }
                .map { it.id }
        val work =
            listOf(Place.TASKS, Place.EPICS, Place.JOB_SEARCH, Place.REVIEW).filter { it in built }.map { it.id } +
                listOf(REVIEW_LATE).filter { it in offered }
        // With no area there is no Areas section at all (section 2.5).
        val areaRows = if (areas.isEmpty()) emptyList() else areas.map { AREA + it } + NO_AREA
        return listOf(
            DrawerGroup(DrawerSection.NOW, now),
            DrawerGroup(DrawerSection.WORK, work),
            DrawerGroup(DrawerSection.AREAS, areaRows),
            DrawerGroup(DrawerSection.NOTES, listOf(BOOKMARKS, RECENT, FILES)),
        ).map { group -> group.copy(rows = group.rows.filter { it !in hidden }) }
            .filter { it.rows.isNotEmpty() }
    }

    /** The places the drawer has only when the vault's settings give them something to show. */
    private val BY_SETTING = setOf(Place.TRACKERS, Place.SHOPPING)

    /** The area id a row names, `none` for No area, or null for a row that is no area. */
    fun areaOf(row: String): String? = row.takeIf { it.startsWith(AREA) }?.removePrefix(AREA)
}

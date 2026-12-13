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
 * Now (Inbox, Today, Upcoming), Work (Tasks, Epics; Job Search and Review
 * when the phone has them), the areas in their order and No area, then the
 * notes' parts the drawer had before (Bookmarks, Recent, the files). Rows
 * the vault's `[sidebar] hidden` names are left out, and a section whose
 * rows are all hidden is not drawn. The rows are fixed: none comes or goes
 * with what the vault holds.
 */
object DrawerPlaces {
    const val AREA = "area:"
    const val NO_AREA = "area:none"
    const val BOOKMARKS = "bookmarks"
    const val RECENT = "recent"
    const val FILES = "files"

    /** The ids of the drawer's rows, by section, for the area ids [areas] in their order. */
    fun groups(
        areas: List<String>,
        hidden: Set<String> = emptySet(),
        built: Set<Place> = Places.ANDROID,
    ): List<DrawerGroup> {
        val now = listOf(Place.INBOX, Place.TODAY, Place.UPCOMING).filter { it in built }.map { it.id }
        val work = listOf(Place.TASKS, Place.EPICS, Place.JOB_SEARCH, Place.REVIEW).filter { it in built }.map { it.id }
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

    /** The area id a row names, `none` for No area, or null for a row that is no area. */
    fun areaOf(row: String): String? = row.takeIf { it.startsWith(AREA) }?.removePrefix(AREA)
}

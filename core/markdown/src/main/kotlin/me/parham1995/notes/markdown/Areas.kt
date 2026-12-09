package me.parham1995.notes.markdown

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

/**
 * The colours an area may take (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 2.1), each the app's own accent of that name. Any
 * other word is [GREY].
 */
enum class AreaColor {
    RED,
    ORANGE,
    YELLOW,
    GREEN,
    AQUA,
    BLUE,
    PURPLE,
    PINK,
    GREY,
    ;

    companion object {
        fun parse(word: String?): AreaColor =
            entries.firstOrNull { it.name.equals(word?.trim(), ignoreCase = true) } ?: GREY
    }
}

/** A stretch of one day, in minutes from midnight: [start] before [end], within 0 to 1440. */
data class DaySpan(
    val start: Int,
    val end: Int,
) {
    val minutes: Int get() = end - start

    companion object {
        /**
         * [spans] joined where they overlap or touch, in order of start:
         * `09:00-13:00` and `12:30-17:00` are `09:00-17:00`, and so are
         * `09:00-13:00` and `13:00-17:00`.
         */
        fun union(spans: List<DaySpan>): List<DaySpan> {
            val out = mutableListOf<DaySpan>()
            spans.sortedBy { it.start }.forEach { span ->
                val last = out.lastOrNull()
                if (last != null && span.start <= last.end) {
                    out[out.lastIndex] = DaySpan(last.start, maxOf(last.end, span.end))
                } else {
                    out += span
                }
            }
            return out
        }
    }
}

/**
 * One area of the vault, an `[areas.<id>]` table of its `.daftar.toml`
 * (section 2.1): a client, the job search, personal life. [tasks] are task
 * notes by vault path with `.md`, [folders] folders with no `/` at either
 * end, and [jobs] whether the job search's notes belong to it.
 *
 * The rest is `day-planning.md` in daftar-linux's `docs/specs/`: which
 * meetings are the area's ([calendars], [organizers], [titles], section
 * 1.1), the hours its work may happen in on its [days] (section 2.1), and
 * the calendar its planned tasks are blocked in (section 4.1).
 */
data class Area(
    val id: String,
    val name: String = id,
    val tasks: List<String> = emptyList(),
    val folders: List<String> = emptyList(),
    val jobs: Boolean = false,
    val icon: String? = null,
    val color: AreaColor = AreaColor.GREY,
    val order: Int = 0,
    /** Calendar names, as a week note writes them, trimmed. */
    val calendars: List<String> = emptyList(),
    /** Addresses and domains, trimmed. */
    val organizers: List<String> = emptyList(),
    /** Words a meeting's title contains, trimmed and not empty. */
    val titles: List<String> = emptyList(),
    /** The area's own hours, joined where they overlap or touch; none when it has none. */
    val hours: List<DaySpan> = emptyList(),
    /** The days [hours] hold. */
    val days: Set<DayOfWeek> = WORKDAYS,
    /** The calendar, by the name a week note gives it, that the area's blocks go to. */
    val blockCalendar: String? = null,
) {
    /** The area's hours on [date]: none on a day its [days] do not hold, and none when it has no hours. */
    fun hoursOn(date: LocalDate): List<DaySpan> = if (date.dayOfWeek in days) hours else emptyList()

    companion object {
        /** Monday to Friday: the days an area's hours hold when it does not say. */
        val WORKDAYS: Set<DayOfWeek> =
            setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    }
}

/**
 * The focus (section 6): one area, No area, or nothing. It is the app's
 * state, never written to the vault.
 */
sealed interface Focus {
    /** The tasks and notes of the area whose id is [id]. */
    data class On(
        val id: String,
    ) : Focus

    /** The tasks and notes no area claims. */
    data object NoArea : Focus

    companion object {
        /** How a focus is kept: the area's id, or `none` for No area. */
        fun said(focus: Focus?): String? =
            when (focus) {
                is On -> focus.id
                NoArea -> Areas.NONE
                null -> null
            }

        /**
         * A focus kept as [said], read against the vault's [areas]: an id the
         * vault no longer has is no focus, and so is any focus in a vault
         * with no area (section 2.5).
         */
        fun read(
            said: String?,
            areas: List<Area>,
        ): Focus? {
            if (said.isNullOrBlank() || areas.isEmpty()) return null
            if (said == Areas.NONE) return NoArea
            return areas.firstOrNull { it.id == said }?.let { On(it.id) }
        }
    }
}

/**
 * Which area a note belongs to (section 2.2), by paths alone and the notes
 * that are applications of the job search ([applications], the paths of
 * the notes with a non-empty `job_stage`). The first step that gives an
 * area wins: a task note, then the longest folder, then the job search,
 * else No area (null).
 */
class AreaMap(
    areas: List<Area>,
    applications: Collection<String> = emptyList(),
) {
    /** The areas in their order: by `order`, then by name, then by id. */
    val areas: List<Area> = Areas.ordered(areas)

    private val byTask: Map<String, Area> =
        LinkedHashMap<String, Area>().also { out ->
            this.areas.forEach { area ->
                area.tasks.forEach { path -> out.putIfAbsent(path.lowercase(Locale.ROOT), area) }
            }
        }

    private val folders: List<Pair<String, Area>> =
        this.areas
            .flatMap { area -> area.folders.map { it to area } }
            // The longest folder first; on a tie, the first area by order, which the stable sort keeps.
            .sortedByDescending { it.first.length }

    private val jobsArea: Area? = this.areas.firstOrNull { it.jobs }

    private val applications: Set<String> = applications.toHashSet()

    /** The folders of applications that are their folder's folder note: `Companies/Langfuse` for `Companies/Langfuse/Langfuse.md`. */
    private val applicationFolders: List<String> =
        applications.mapNotNull { path ->
            val folder = path.substringBeforeLast('/', "")
            val name = path.substringAfterLast('/').removeSuffix(".md")
            folder.takeIf { it.isNotEmpty() && it.substringAfterLast('/') == name }
        }

    private val cache = HashMap<String, Area?>()

    val isEmpty: Boolean get() = areas.isEmpty()

    /** The area with [id], or null. */
    fun area(id: String): Area? = areas.firstOrNull { it.id == id }

    /**
     * The area of the file at [path]; null is No area. A file that is not a
     * note ([note] false: a picture, a `.base`) takes the folder step only.
     */
    fun areaOf(
        path: String,
        note: Boolean = path.endsWith(".md", ignoreCase = true),
    ): Area? {
        if (areas.isEmpty()) return null
        if (!note) return inFolder(path)
        synchronized(cache) { if (cache.containsKey(path)) return cache[path] }
        val found =
            byTask[path.lowercase(Locale.ROOT)]
                ?: inFolder(path)
                ?: jobsArea?.takeIf { isApplication(path) }
        synchronized(cache) { cache[path] = found }
        return found
    }

    /** The id of [path]'s area, or [Areas.NONE]. */
    fun idOf(path: String): String = areaOf(path)?.id ?: Areas.NONE

    /** Whether the note at [path] is in what [focus] shows: everything when it is null. */
    fun shows(
        focus: Focus?,
        path: String,
    ): Boolean =
        when (focus) {
            null -> true
            Focus.NoArea -> areaOf(path) == null
            is Focus.On -> areaOf(path)?.id == focus.id
        }

    /** The name [focus] is said by: the area's, or `No area`. */
    fun nameOf(focus: Focus): String =
        when (focus) {
            Focus.NoArea -> Areas.NO_AREA
            is Focus.On -> area(focus.id)?.name ?: focus.id
        }

    private fun inFolder(path: String): Area? =
        folders.firstOrNull { (folder, _) -> path.startsWith("$folder/") }?.second

    private fun isApplication(path: String): Boolean =
        path in applications || applicationFolders.any { path.startsWith("$it/") }
}

object Areas {
    /** How No area is named where an area's id goes: `area:none`, `--area none`. */
    const val NONE = "none"

    /** How No area is named to a person. */
    const val NO_AREA = "No area"

    /** An area's id: `a–z`, `0–9`, `-` and `_`, starting with a letter or a digit. */
    val ID = Regex("[a-z0-9][a-z0-9_-]*")

    /** [areas] in their order: by `order`, then by name, case-insensitive, then by id. */
    fun ordered(areas: List<Area>): List<Area> =
        areas.sortedWith(
            compareBy<Area> { it.order }
                .thenBy { it.name.lowercase(Locale.ROOT) }
                .thenBy { it.id },
        )

    /** The area of [path] among [areas] (section 2.2); null is No area. */
    fun areaOf(
        path: String,
        areas: List<Area>,
        applications: Collection<String> = emptyList(),
    ): Area? = AreaMap(areas, applications).areaOf(path)
}

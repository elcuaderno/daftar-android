package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaColor
import me.parham1995.notes.markdown.Areas
import me.parham1995.notes.markdown.DaySpan
import me.parham1995.notes.markdown.TodayLayout
import java.time.DayOfWeek
import java.util.Locale

/**
 * The vault's areas, its `[areas.<id>]` tables (`redesign.md` in
 * daftar-linux's `docs/specs/`, section 2.1). They are read from the shared
 * section only, so every device has the same areas: an `areas` table under
 * `[linux]`, `[macos]` or `[android]` is ignored.
 */
object AreaConfig {
    const val SECTION = "areas"

    /** The key names an area's table may hold. */
    val KEYS =
        setOf(
            "name",
            "tasks",
            "folders",
            "jobs",
            "icon",
            "color",
            "order",
            "calendars",
            "organizers",
            "titles",
            "hours",
            "days",
            "block_calendar",
        )

    private const val ORDER_LIMIT = 1000L
    private const val HOUR = 60
    private const val DAY = 1440

    /** `HH:MM-HH:MM`, the end up to `24:00`. */
    private val RANGE = Regex("""([01]\d|2[0-3]):([0-5]\d)-(?:([01]\d|2[0-3]):([0-5]\d)|(24):(00))""")

    private val DAY_WORDS =
        mapOf(
            "mon" to DayOfWeek.MONDAY,
            "tue" to DayOfWeek.TUESDAY,
            "wed" to DayOfWeek.WEDNESDAY,
            "thu" to DayOfWeek.THURSDAY,
            "fri" to DayOfWeek.FRIDAY,
            "sat" to DayOfWeek.SATURDAY,
            "sun" to DayOfWeek.SUNDAY,
        )

    /**
     * An area's `hours` (`day-planning.md` §2.1): each `HH:MM-HH:MM` whose
     * start is before its end, within 00:00–24:00, joined where they overlap
     * or touch; a range that does not fit is left out.
     */
    fun hours(said: List<String>): List<DaySpan> =
        DaySpan.union(
            said.mapNotNull { text ->
                val g = RANGE.matchEntire(text.trim())?.groupValues ?: return@mapNotNull null
                val start = g[1].toInt() * HOUR + g[2].toInt()
                val end = if (g[5].isNotEmpty()) DAY else g[3].toInt() * HOUR + g[4].toInt()
                DaySpan(start, end).takeIf { start < end }
            },
        )

    /** An area's `days`: `mon` to `sun`, any case; an unknown word is left out, and a list left empty is Monday to Friday. */
    fun days(said: List<String>?): Set<DayOfWeek> =
        said
            ?.mapNotNull { DAY_WORDS[it.trim().lowercase(Locale.ROOT)] }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() } ?: Area.WORKDAYS

    /** The id and the key of `areas.<id>.<key>`, or null for another key. */
    fun keyOf(key: String): Pair<String, String>? {
        if (!key.startsWith("$SECTION.")) return null
        val inner = key.removePrefix("$SECTION.")
        val id = inner.substringBeforeLast('.', "")
        if (id.isEmpty()) return null
        return id to inner.substringAfterLast('.')
    }

    /** The areas of a `.daftar.toml`'s [text], in their order; none when it has none. */
    fun read(text: String?): List<Area> = of(DaftarToml.parse(text.orEmpty()))

    /**
     * The areas of a file's [values]: a bad id is ignored, a value of the
     * wrong type is the default, and an area that none of `tasks`,
     * `folders`, `jobs`, `calendars`, `organizers` and `titles` gives
     * anything is ignored.
     */
    fun of(values: Map<String, TomlValue>): List<Area> {
        val tables = LinkedHashMap<String, MutableMap<String, TomlValue>>()
        values.forEach { (key, value) ->
            val (id, name) = keyOf(key) ?: return@forEach
            if (!Areas.ID.matches(id)) return@forEach
            tables.getOrPut(id) { LinkedHashMap() }[name] = value
        }
        val areas =
            tables.mapNotNull { (id, table) ->
                val tasks =
                    (table["tasks"] as? TomlValue.Texts)
                        ?.value
                        .orEmpty()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                val folders =
                    (table["folders"] as? TomlValue.Texts)
                        ?.value
                        .orEmpty()
                        .map { it.trim().trim('/') }
                        .filter { it.isNotEmpty() }
                val jobs = (table["jobs"] as? TomlValue.Flag)?.value == true
                val calendars = table.texts("calendars")
                val organizers = table.texts("organizers")
                val titles = table.texts("titles")
                // `day-planning.md` §1.1: a meeting's keys give an area something too.
                if (listOf(tasks, folders, calendars, organizers, titles).all { it.isEmpty() } && !jobs) {
                    return@mapNotNull null
                }
                Area(
                    id = id,
                    name = (table["name"] as? TomlValue.Text)?.value?.trim()?.ifEmpty { null } ?: id,
                    tasks = tasks,
                    folders = folders,
                    jobs = jobs,
                    icon = (table["icon"] as? TomlValue.Text)?.value?.trim()?.ifEmpty { null },
                    color = AreaColor.parse((table["color"] as? TomlValue.Text)?.value),
                    order =
                        (table["order"] as? TomlValue.Whole)
                            ?.value
                            ?.takeIf { it in -ORDER_LIMIT..ORDER_LIMIT }
                            ?.toInt() ?: 0,
                    calendars = calendars,
                    organizers = organizers,
                    titles = titles,
                    hours = hours((table["hours"] as? TomlValue.Texts)?.value.orEmpty()),
                    days = days((table["days"] as? TomlValue.Texts)?.value),
                    blockCalendar =
                        (table["block_calendar"] as? TomlValue.Text)
                            ?.value
                            ?.trim()
                            ?.takeIf { it.isNotEmpty() && it.none(Char::isISOControl) },
                )
            }
        return Areas.ordered(areas)
    }

    /** A list of texts of [table], each trimmed, the empty ones left out. */
    private fun Map<String, TomlValue>.texts(key: String): List<String> =
        (this[key] as? TomlValue.Texts)
            ?.value
            .orEmpty()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}

/**
 * The `[sidebar]` table (section 2.6): the rows of the drawer a vault hides
 * (place ids, and areas as `area:<id>`), and whether Tags starts folded.
 */
data class SidebarConfig(
    val hidden: Set<String> = emptySet(),
    val tagsFolded: Boolean = true,
) {
    fun hides(id: String): Boolean = id in hidden

    companion object {
        const val HIDDEN = "sidebar.hidden"
        const val TAGS_FOLDED = "sidebar.tags_folded"

        /** The table of the resolved [settings]: the platform's when it has the key, else the shared section's. */
        fun of(settings: ResolvedSettings): SidebarConfig =
            SidebarConfig(
                hidden =
                    settings
                        .texts(HIDDEN)
                        .orEmpty()
                        .map { it.trim() }
                        .toSet(),
                tagsFolded = settings.flag(TAGS_FOLDED) ?: true,
            )
    }
}

/** `[today] layout` (section 2.7) of the resolved [settings]. */
object TodayConfig {
    const val LAYOUT = "today.layout"

    fun layout(settings: ResolvedSettings): TodayLayout = TodayLayout.parse(settings.text(LAYOUT))
}

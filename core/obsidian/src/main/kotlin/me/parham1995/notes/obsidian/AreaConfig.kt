package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaColor
import me.parham1995.notes.markdown.Areas
import me.parham1995.notes.markdown.TodayLayout

/**
 * The vault's areas, its `[areas.<id>]` tables (`redesign.md` in
 * daftar-linux's `docs/specs/`, section 2.1). They are read from the shared
 * section only, so every device has the same areas: an `areas` table under
 * `[linux]`, `[macos]` or `[android]` is ignored.
 */
object AreaConfig {
    const val SECTION = "areas"

    /** The key names an area's table may hold. */
    val KEYS = setOf("name", "tasks", "folders", "jobs", "icon", "color", "order")

    private const val ORDER_LIMIT = 1000L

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
     * wrong type is the default, and an area that none of `tasks`, `folders`
     * and `jobs` gives anything is ignored.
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
                if (tasks.isEmpty() && folders.isEmpty() && !jobs) return@mapNotNull null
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
                )
            }
        return Areas.ordered(areas)
    }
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

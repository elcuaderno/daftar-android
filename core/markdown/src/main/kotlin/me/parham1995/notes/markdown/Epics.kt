package me.parham1995.notes.markdown

import java.time.LocalDate
import java.util.Locale

/**
 * The `[work]` table of a vault's `.daftar.toml` (`work-items.md` in
 * daftar-linux's `docs/specs/`, section 1). Each key the vault leaves out, or
 * writes with a value that does not fit, is the default.
 */
data class WorkSettings(
    /** Where `daftar-cli tasks archive` moves closed work. */
    val archiveFolder: String = "Tasks/Archive",
    /** A closed tree older than this many days is archived. */
    val archiveAfterDays: Long = 90,
    /** The notes `daftar-cli tasks archive` reads: right in this folder. */
    val tasksFolder: String = "Tasks",
    /** An epic's statuses, in the board's order, in small letters; never empty. */
    val epicStatuses: List<String> = DEFAULT_STATUSES,
    /** The statuses that close an epic: only those of [epicStatuses]. */
    val epicClosed: List<String> = listOf("done", "dropped"),
    /** The audit warns of a reason or a waiting field longer than this. */
    val reasonMax: Long = 120,
) {
    /** An epic's status as written in its note: one of [epicStatuses], in any case, else the first of them. */
    fun epicStatus(written: String?): String {
        val wanted = written.orEmpty().trim().lowercase(Locale.ROOT)
        return epicStatuses.firstOrNull { it == wanted } ?: epicStatuses.first()
    }

    fun closes(status: String): Boolean = status in epicClosed

    companion object {
        private val DEFAULT_STATUSES = listOf("backlog", "planned", "active", "done", "dropped")

        /**
         * The settings from the keys' values, null where the vault says
         * nothing: folders trimmed of their slashes, the statuses in small
         * letters with each once, and the closed ones only those of the
         * statuses.
         */
        fun of(
            archiveFolder: String? = null,
            archiveAfterDays: Long? = null,
            tasksFolder: String? = null,
            epicStatuses: List<String>? = null,
            epicClosed: List<String>? = null,
            reasonMax: Long? = null,
        ): WorkSettings {
            val defaults = WorkSettings()

            fun folder(value: String?) = value?.trim()?.trim('/')?.ifEmpty { null }

            fun words(list: List<String>?) =
                list
                    ?.map { it.trim().lowercase(Locale.ROOT) }
                    ?.filter { it.isNotEmpty() }
                    ?.distinct()
            val statuses = words(epicStatuses)?.ifEmpty { null } ?: defaults.epicStatuses
            return WorkSettings(
                archiveFolder = folder(archiveFolder) ?: defaults.archiveFolder,
                archiveAfterDays = archiveAfterDays?.takeIf { it >= 0 } ?: defaults.archiveAfterDays,
                tasksFolder = folder(tasksFolder) ?: defaults.tasksFolder,
                epicStatuses = statuses,
                epicClosed = (words(epicClosed) ?: defaults.epicClosed).filter { it in statuses },
                reasonMax = reasonMax?.takeIf { it > 0 } ?: defaults.reasonMax,
            )
        }
    }
}

/**
 * A note whose front matter has `type: epic` (`work-items.md`, section 5.1).
 */
data class Epic(
    val path: String,
    /** The note's name. */
    val name: String,
    /** One of the settings' epic statuses. */
    val status: String,
    val target: LocalDate? = null,
    /** Its `id` property, shown on the card and not checked. */
    val id: String? = null,
    val closed: Boolean = false,
) {
    /** The context it lives in: its folder's name, "" at the vault's top. */
    val context: String get() = path.substringBeforeLast('/', "").substringAfterLast('/')
}

/** Reading an epic's front matter and moving its card. */
object Epics {
    /**
     * Whether [type], a note's `type` property, makes it an epic: `epic` in
     * any case, trimmed and its quotes taken off.
     */
    fun isEpic(type: String?): Boolean =
        type
            ?.trim()
            ?.trim('"', '\'')
            ?.trim()
            ?.equals("epic", ignoreCase = true) == true

    /**
     * The epic of the note at [path] named [name], from its [status],
     * [target] and [id] properties as written, read with [settings].
     */
    fun of(
        path: String,
        name: String,
        status: String?,
        target: String?,
        id: String?,
        settings: WorkSettings,
    ): Epic {
        val said = settings.epicStatus(status)
        return Epic(
            path = path,
            name = name,
            status = said,
            target = target?.trim()?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
            id = id?.trim()?.ifEmpty { null },
            closed = settings.closes(said),
        )
    }

    /**
     * [note] with its `status` set to [to], written as the properties form
     * writes it ([PropertySheet]): one line changes, keeping its key and its
     * quotes, or a `status` line is added at the end of the front matter.
     * Refused with a [PropertyFailure] when the status on disk, read with
     * [statuses] (the settings' epic statuses), is not [from], and when the
     * front matter is one the form cannot write back as it is
     * (`work-items.md`, section 5.4).
     */
    fun moved(
        note: String,
        from: String,
        to: String,
        statuses: List<String>,
    ): String {
        val settings = WorkSettings(epicStatuses = statuses.ifEmpty { WorkSettings().epicStatuses })
        val form = PropertySheet.read(note)
        val sheet = form.sheet ?: throw PropertyFailure((form as FrontMatterForm.Source).reason)
        val key = sheet.properties.firstOrNull { it.key.trim().equals(STATUS, ignoreCase = true) }?.key
        val written =
            when (val value = key?.let { sheet.value(it) }) {
                is PropertyValue.Text -> value.text
                is PropertyValue.Items -> value.items.firstOrNull()
                else -> null
            }
        val now = settings.epicStatus(written)
        if (now != from) throw PropertyFailure("The epic's status is $now now, not $from.")
        if (now == to) return note
        val edit =
            if (key != null) {
                PropertyEdit.Set(key, PropertyValue.Text(to))
            } else {
                PropertyEdit.Add(STATUS, PropertyValue.Text(to))
            }
        return PropertySheet.edit(note, edit)
    }

    private const val STATUS = "status"
}

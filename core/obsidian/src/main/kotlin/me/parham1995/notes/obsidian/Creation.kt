package me.parham1995.notes.obsidian

/**
 * The creation commands (`redesign.md` in daftar-linux's `docs/specs/`,
 * section 10): where a new note goes, what Today's Note is called, and which
 * of them a vault offers.
 */
object Creation {
    /** One item of the phone's creation menu, from the button upward (section 10.3). */
    enum class Item { CAPTURE, NEW_TASK, NEW_NOTE, TODAYS_NOTE }

    /**
     * The folder a new note goes in: the folder chosen in the tree, else the
     * open note's folder, else the vault's root (`""`).
     */
    fun folder(
        selected: String?,
        openNote: String?,
    ): String =
        selected?.trim('/')
            ?: openNote?.substringBeforeLast('/', "")
            ?: ""

    /** The template a new note in [folder] starts with: its folder's own `template`, else none. */
    fun template(
        folder: String,
        rules: FolderRules,
    ): String? = rules.forNote(if (folder.isEmpty()) "x.md" else "$folder/x.md").template

    /**
     * `go.periodic-note`'s title for the vault's [period], from the command
     * table: `Open Today's Note`, `Open This Week's Note`, and so on.
     */
    fun periodicTitle(
        period: Period,
        table: CommandTable = CommandTable.bundled,
    ): String {
        val command = checkNotNull(table.command("go.periodic-note"))
        return if (period ==
            Period.DAY
        ) {
            command.title
        } else {
            command.titlesByPeriod[period.name.lowercase()] ?: command.title
        }
    }

    /** The same in a creation menu: the noun alone, `Today's Note`. */
    fun periodicNoun(
        period: Period,
        table: CommandTable = CommandTable.bundled,
    ): String = periodicTitle(period, table).removePrefix("Open ")

    /**
     * What a vault offers to make. Where it can be written, all four; where
     * it cannot (read-only, or a credential that cannot push), only Today's
     * Note, and that only when the note is there to open.
     */
    fun offered(
        writable: Boolean,
        todaysNoteExists: Boolean,
    ): List<Item> =
        when {
            writable -> Item.entries
            todaysNoteExists -> listOf(Item.TODAYS_NOTE)
            else -> emptyList()
        }
}

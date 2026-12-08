package me.parham1995.notes.markdown

import java.util.Locale

/**
 * A task's ID, the Tasks plugin's `🆔`, and the `⛔` list of the IDs it
 * waits on (`work-items.md` in daftar-linux's `docs/specs/`, sections 3.2
 * and 3.3, which Daftar for Linux and the Mac follow too).
 */
object TaskIds {
    /** The characters a new ID is drawn from: no `0 1 i l o`, which read as one another. */
    const val ALPHABET = "23456789abcdefghjkmnpqrstuvwxyz"

    /** How many characters are drawn after a prefix, and with none. */
    private const val AFTER_PREFIX = 4
    private const val ALONE = 6

    private val ID = Regex("""[A-Za-z0-9_-]+""")

    /** Whether [text] is an ID: one or more of `A–Z a–z 0–9 - _`. */
    fun isId(text: String): Boolean = ID.matches(text)

    /** The IDs of a `⛔` value: commas between them, spaces around them ignored, an empty entry skipped. */
    fun list(value: String?): List<String> =
        value
            .orEmpty()
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    /**
     * The longest prefix a new ID takes: the ID, `-` and its characters stay
     * within the 32 a signifier's value is read up to, with room for the
     * longer draws of a crowded prefix (`work-items.md`, section 3.2).
     */
    const val PREFIX_MAX = 24

    /**
     * The prefix a note's `prefix` property gives its tasks' new IDs: lower
     * case, every character outside `a–z 0–9` removed, cut to [PREFIX_MAX]
     * characters; null when nothing is left.
     */
    fun prefix(written: String?): String? =
        written
            ?.lowercase(Locale.ROOT)
            ?.filter { it in 'a'..'z' || it in '0'..'9' }
            ?.take(PREFIX_MAX)
            ?.ifEmpty { null }

    /**
     * A new ID: `<prefix>-` and four characters of [ALPHABET], or six with no
     * [prefix], each drawn by [random] (given the bound, it answers an index
     * below it), and drawn again while [taken] says some task has it.
     */
    fun draw(
        prefix: String?,
        taken: (String) -> Boolean,
        random: (Int) -> Int,
    ): String {
        while (true) {
            val count = if (prefix == null) ALONE else AFTER_PREFIX
            val drawn = String(CharArray(count) { ALPHABET[random(ALPHABET.length)] })
            val id = if (prefix == null) drawn else "$prefix-$drawn"
            if (!taken(id)) return id
        }
    }
}

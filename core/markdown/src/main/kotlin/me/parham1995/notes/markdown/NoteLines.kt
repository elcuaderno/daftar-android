package me.parham1995.notes.markdown

/**
 * Which lines of a note are prose: neither the front matter nor fenced code,
 * whose text is never read for a day or an entry of a log (`dates-ahead.md`
 * §1 and `trackers.md` §2.1 in daftar-linux's `docs/specs/`), and where a list
 * item ends, for an edit that adds a line after one.
 */
object NoteLines {
    private val FENCE = Regex("""^\s*(?:>\s*)*(`{3,}|~{3,})(.*)$""")
    private const val RULE = "---"
    private const val END = "..."

    /** For each of [lines], whether it is prose. The marks of a fence are part of the fence. */
    fun prose(lines: List<String>): List<Boolean> {
        val out = MutableList(lines.size) { true }
        val body = bodyStart(lines)
        for (at in 0 until body) out[at] = false
        var fence: String? = null
        for (at in body until lines.size) {
            val open = fence
            val found = FENCE.find(lines[at])?.groupValues
            val marks = found?.get(1).orEmpty()
            val rest = found?.get(2).orEmpty()
            when {
                open != null -> {
                    out[at] = false
                    if (marks.startsWith(open) && rest.isBlank()) fence = null
                }
                // A line like ```` ```x``` ```` is a code span, not a fence.
                marks.isNotEmpty() && !(marks.first() == '`' && '`' in rest) -> {
                    out[at] = false
                    fence = marks
                }
            }
        }
        return out
    }

    /**
     * The last line of the list item on [at] of [lines], before [end]: what is
     * indented under it is its own, and the rest of a code block that starts
     * there. For an item under another, [indent] is how far it is indented
     * itself, and only what is further in is its own.
     */
    fun endOfItem(
        lines: List<String>,
        at: Int,
        end: Int,
        prose: List<Boolean> = prose(lines),
        indent: Int = 0,
    ): Int {
        var last = at
        for (next in at + 1 until end) {
            if (lines[next].isBlank()) continue
            val inCode = last > at && (last..next).none { prose[it] }
            if (lines[next].indexOfFirst { !it.isWhitespace() } <= indent && !inCode) break
            last = next
        }
        return last
    }

    /** The first line under the front matter; 0 when there is none, or it never closes. */
    fun bodyStart(lines: List<String>): Int {
        if (lines.firstOrNull()?.trimEnd() != RULE) return 0
        val end = (1 until lines.size).firstOrNull { lines[it].trimEnd() == RULE || lines[it].trimEnd() == END }
        return (end ?: return 0) + 1
    }
}

/** A line that would go in a code block of [note] with no end, where nothing reads it. */
class OpenCodeBlock(
    note: String,
) : IllegalStateException("A code block in $note is not closed")

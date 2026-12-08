package me.parham1995.notes.markdown

/**
 * One item of the inbox note (`redesign.md` in daftar-linux's `docs/specs/`,
 * section 3.4): its first [line] (from 0), its [lines] as the note has them
 * without a `\r`, the [heading] it is under, and its [text] on one line,
 * the first line without its list mark, which a list shows.
 */
data class InboxItem(
    val line: Int,
    val lines: List<String>,
    val heading: String?,
    val text: String,
) {
    /**
     * Its words as the Inbox page shows them on one line: every line
     * trimmed and without its list mark, `Call the bank about the card`
     * (`InboxItem::shown` in `inbox.rs`).
     */
    val shown: String
        get() =
            lines
                .map { line ->
                    val trimmed = line.trim()
                    BULLET.find(trimmed)?.let { trimmed.substring(it.range.last + 1).trim() } ?: trimmed
                }.filter { it.isNotEmpty() }
                .joinToString(" ")

    private companion object {
        /** A list mark at a trimmed line's start: `- `, `* `, `+ `, or digits and `. ` or `) `. */
        val BULLET = Regex("""^(?:[-*+] |\d+[.)] )""")
    }
}

/**
 * The capture inbox: `Scratchpad.md` at the vault's root, in dated
 * `## YYYY-MM-DD` sections. A port of `daftar-core`'s `Inbox::items`
 * (`inbox.rs`): an item is a list item with the lines indented under it, a
 * paragraph, or a fenced block; a paragraph that ends in `:` takes the list
 * right under it along, as it introduces it. Headings, rules, blank lines
 * and the front matter are not items. Nothing here writes the note: moving
 * an item is wave 3's.
 */
object Inbox {
    /** The inbox note when the settings name none (`scratchpad.note`). */
    const val NOTE = "Scratchpad.md"

    private val LIST_ITEM = Regex("""^(?:[-*+]|\d+[.)])(?:[ \t]|$)""")
    private val MARK = Regex("""^[ \t]*(?:[-*+]|\d+[.)])[ \t]+""")
    private val RULE = Regex("""^ {0,3}(?:(?:-[ \t]*){3,}|(?:\*[ \t]*){3,}|(?:_[ \t]*){3,})$""")

    /** The inbox's vault path from the `scratchpad.note` setting: the note it names, with `.md` added, or [NOTE]. */
    fun path(setting: String?): String {
        val named = setting.orEmpty().trim().trim('/')
        if (named.isEmpty()) return NOTE
        return if (named.lowercase().endsWith(".md")) named else "$named.md"
    }

    /** The items of [text], in the note's order. */
    fun items(text: String): List<InboxItem> {
        val lines = text.split('\n').map { it.removeSuffix("\r") }
        val items = mutableListOf<InboxItem>()
        var heading: String? = null
        var at = frontMatterEnd(lines)
        while (at < lines.size) {
            val line = lines[at]
            if (line.isBlank() || RULE.matches(line)) {
                at++
                continue
            }
            val title = headingText(line)
            if (title != null) {
                heading = title
                at++
                continue
            }
            val end = itemEnd(lines, at)
            val taken = lines.subList(at, end).toList()
            items += InboxItem(at, taken, heading, shown(taken))
            at = end
        }
        return items
    }

    /**
     * The items as the Inbox page lists them (section 3.4), by the heading
     * they are under: the last heading of the note first, and in the note's
     * order under each (`Inbox::grouped` in `inbox.rs`).
     */
    fun grouped(text: String): List<Pair<String?, List<InboxItem>>> {
        val groups = mutableListOf<Pair<String?, MutableList<InboxItem>>>()
        items(text).forEach { item ->
            val last = groups.lastOrNull()
            if (last != null &&
                last.first == item.heading
            ) {
                last.second += item
            } else {
                groups += item.heading to mutableListOf(item)
            }
        }
        return groups.reversed()
    }

    /** [grouped]'s items in one list, in the page's order. */
    fun listed(text: String): List<InboxItem> = grouped(text).flatMap { it.second }

    private fun frontMatterEnd(lines: List<String>): Int {
        if (lines.firstOrNull()?.trimEnd() != "---") return 0
        val close = lines.drop(1).indexOfFirst { it.trimEnd() == "---" || it.trimEnd() == "..." }
        return if (close < 0) 0 else close + 2
    }

    private fun headingText(line: String): String? {
        val trimmed = line.trimStart(' ')
        if (line.length - trimmed.length > 3) return null
        val marks = trimmed.takeWhile { it == '#' }.length
        val rest = trimmed.substring(marks)
        if (marks !in 1..6 || !(rest.isEmpty() || rest.startsWith(' ') || rest.startsWith('\t'))) return null
        return rest.trim().trimEnd('#').trimEnd()
    }

    private fun fence(line: String): String? {
        val trimmed = line.trimStart()
        return when {
            trimmed.startsWith("```") -> "```"
            trimmed.startsWith("~~~") -> "~~~"
            else -> null
        }
    }

    private fun indented(line: String): Boolean = (line.startsWith(' ') || line.startsWith('\t')) && line.isNotBlank()

    private fun breaksParagraph(line: String): Boolean =
        line.isBlank() ||
            headingText(line) != null ||
            RULE.matches(line) ||
            fence(line) != null ||
            LIST_ITEM.containsMatchIn(line)

    private fun itemEnd(
        lines: List<String>,
        at: Int,
    ): Int {
        val first = lines[at]
        fence(first)?.let { mark ->
            val close = (at + 1 until lines.size).firstOrNull { lines[it].trimStart().startsWith(mark) }
            return close?.plus(1) ?: lines.size
        }
        if (LIST_ITEM.containsMatchIn(first)) return listItemEnd(lines, at)
        var end = at + 1
        while (end < lines.size && !breaksParagraph(lines[end])) end++
        // "To do in the cluster:" with its list under it is one thing.
        if (lines[end - 1].trimEnd().endsWith(':')) {
            var next = end
            if (next < lines.size && lines[next].isBlank()) next++
            if (next < lines.size && LIST_ITEM.containsMatchIn(lines[next])) {
                end = next
                while (end < lines.size && LIST_ITEM.containsMatchIn(lines[end])) end = listItemEnd(lines, end)
            }
        }
        return end
    }

    /** The line after the list item on [at] with the lines indented under it, blank lines among them, but not those after it. */
    private fun listItemEnd(
        lines: List<String>,
        at: Int,
    ): Int {
        var end = at + 1
        var last = at
        while (end < lines.size) {
            val line = lines[end]
            if (indented(line)) {
                last = end
            } else if (line.isNotBlank()) {
                break
            }
            end++
        }
        return last + 1
    }

    private fun shown(lines: List<String>): String =
        lines
            .mapIndexed { at, line -> if (at == 0) MARK.replaceFirst(line, "") else line }
            .map { it.trim().replace('\t', ' ') }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
}

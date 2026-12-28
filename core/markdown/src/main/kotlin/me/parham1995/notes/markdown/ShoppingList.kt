package me.parham1995.notes.markdown

import java.util.Locale

/**
 * One note as a list for the shop: `shopping-list.md` in daftar-linux's
 * `docs/specs/`, which the Mac and `daftar-cli` follow too.
 */
object ShoppingList {
    /** The setting that names the note. Absent, there is no shopping list. */
    const val NOTE = "shopping.note"

    /** How many of what was bought before are offered. */
    private const val BEFORE = 20

    private val SPACES = Regex("\\s+")

    /** The tasks of [text], the note's, to buy: the open ones, in its order. */
    fun toBuy(
        text: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): List<ParsedTask> = tasks(text).filter { statuses.isOpen(it.status) }

    /** The tasks of [text] that are done: what was bought, each time of it. */
    fun bought(
        text: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): List<ParsedTask> = tasks(text).filter { statuses.of(it.status).type == StatusType.DONE }

    /**
     * What was bought and is not to buy now: the most often bought first,
     * then the last bought, then by its text, each as it was written the
     * last time.
     */
    fun boughtBefore(
        text: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): List<String> {
        val all = tasks(text)
        val wanted = all.filter { statuses.isOpen(it.status) }.mapTo(HashSet()) { folded(it.text) }
        return all
            .filter { statuses.of(it.status).type == StatusType.DONE && it.text.isNotBlank() }
            .groupBy { folded(it.text) }
            .filterKeys { it !in wanted }
            .values
            .map { times ->
                // A later line wins an equal day.
                val last = times.reduce { a, b -> if (b.done.orEmpty() >= a.done.orEmpty()) b else a }
                Bought(last.text, times.size, last.done.orEmpty())
            }.sortedWith(compareByDescending<Bought> { it.times }.thenByDescending { it.last }.thenBy { it.text })
            .take(BEFORE)
            .map { it.text }
    }

    private data class Bought(
        val text: String,
        val times: Int,
        val last: String,
    )

    /** Whether [item] is to buy already in [text]. */
    fun has(
        text: String,
        item: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): Boolean = folded(item).let { key -> toBuy(text, statuses).any { folded(it.text) == key } }

    /**
     * [text] with [item] to buy, given its created day [today] and no other
     * day: after the last task, with what is under it, of the first heading
     * that has tasks, or at the note's end when none has. Null when it is to
     * buy already, or blank; in a code block that is not closed it would be
     * no task, which throws [OpenCodeBlock], naming [note].
     */
    fun added(
        text: String,
        item: String,
        today: String,
        note: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): String? {
        val said = item.trim().replace(SPACES, " ")
        if (said.isEmpty() || has(text, said, statuses)) return null
        val line = TaskLine.written(TaskFields(text = said, created = today)) ?: return null
        val end = VaultEdits.lineEnding(text)
        val tasks = tasks(text)
        val first = tasks.firstOrNull()
        val written =
            if (first == null) {
                val kept = text.trimEnd()
                if (kept.isEmpty()) line + end else kept + end + end + line + end
            } else {
                val lines = text.lines().toMutableList()
                val next = Sections.headings(text).firstOrNull { it.line > first.line }?.line ?: lines.size
                val at = NoteLines.endOfItem(lines, tasks.last { it.line < next }.line, next) + 1
                lines.add(at, line)
                if (at == lines.size - 1) lines.add("")
                lines.joinToString(end)
            }
        return written.takeIf { tasks(it).size > tasks.size } ?: throw OpenCodeBlock(note)
    }

    private fun tasks(text: String): List<ParsedTask> = TaskExtractor.extract(MarkdownParser.parseNote(text))

    /** An item's text as two are compared: without case, and with the Arabic `ي` and `ك` as the Persian letters. */
    private fun folded(text: String): String =
        text
            .trim()
            .replace(SPACES, " ")
            .lowercase(Locale.ROOT)
            .replace('\u064A', '\u06CC')
            .replace('\u0643', '\u06A9')
}

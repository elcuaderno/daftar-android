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

    private val SPACES = Regex("[\\s\\p{Z}]+")

    /** The one part in round brackets at the end of a text, which two texts are compared without. */
    private val BRACKETS = Regex(" *\\([^()]*\\)$")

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
        val wanted = all.filter { statuses.isOpen(it.status) }.mapTo(HashSet()) { key(it.text) }
        return all
            .filter { statuses.of(it.status).type == StatusType.DONE && it.text.isNotBlank() }
            .groupBy { key(it.text) }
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

    /** The open task of [text] that is [item], as [key] compares two; null when it is not to buy. */
    fun find(
        text: String,
        item: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): ParsedTask? {
        val key = keyOf(item).ifEmpty { return null }
        return toBuy(text, statuses).find { key(it.text) == key }
    }

    /** Whether [item] is to buy already in [text]. */
    fun has(
        text: String,
        item: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): Boolean = find(text, item, statuses) != null

    /**
     * The sections of [text] an item may go in: its headings as the outline
     * shows them, each text once, in the note's order, without a first-level
     * heading that has no task of its own, which is the note's title.
     */
    fun sections(text: String): List<String> {
        val headings = Sections.headings(text)
        val held = tasks(text).mapNotNullTo(HashSet()) { headings.over(it)?.line }
        return headings
            .filter { it.level > 1 || it.line in held }
            .map(::nameOf)
            .filter { it.isNotEmpty() }
            .distinct()
    }

    /**
     * The section chosen at first: that of the item to buy created last, the
     * last of them in the note when days are equal, one with no created day
     * before any other. Null with nothing to buy, and when that item is above
     * every heading.
     */
    fun offered(
        text: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): String? {
        val last =
            toBuy(text, statuses).reduceOrNull { a, b -> if (b.created.orEmpty() >= a.created.orEmpty()) b else a }
        return last?.let { Sections.headings(text).over(it) }?.let(::nameOf)?.takeIf { it.isNotEmpty() }
    }

    /** What adding some items to a section finds: those to add, and those that are to buy already. */
    data class Look(
        val new: List<String> = emptyList(),
        /** To buy in the section already, or anywhere when none is chosen, each with its heading's text. */
        val here: List<Pair<String, String>> = emptyList(),
        /** To buy under another heading, each with that one's text, which is empty above every heading. */
        val elsewhere: List<Pair<String, String>> = emptyList(),
    )

    /** What [added] would find of [items] in [text], with [section] chosen or none. */
    fun look(
        text: String,
        items: List<String>,
        section: String?,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): Look {
        val headings = Sections.headings(text)
        val shop = shopOf(headings, section)
        val open = toBuy(text, statuses)
        val new = mutableListOf<String>()
        val here = mutableListOf<Pair<String, String>>()
        val elsewhere = mutableListOf<Pair<String, String>>()
        said(items).forEach { (key, item) ->
            val names = open.filter { key(it.text) == key }.map { headings.over(it)?.let(::nameOf).orEmpty() }
            when {
                names.isEmpty() -> new += item
                shop == null || shop.name in names -> here += item to (shop?.name ?: names.first())
                else -> elsewhere += item to names.first()
            }
        }
        return Look(new, here, elsewhere)
    }

    /** [added] for one item, where the note has it by itself: no section chosen. */
    fun added(
        text: String,
        item: String,
        today: String,
        note: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): String? = added(text, listOf(item), today, note, statuses = statuses)

    /**
     * [text] with [items] to buy, each given its created day [today] and no
     * other day, in the order given: after the last task, with what is under
     * it, of [section] ([inserted]), or with none chosen of the first heading
     * that has tasks, or at the note's end when none has. An item that is to
     * buy already is passed over, or with [move] brought to the [section] from
     * another heading ([moved]). Null when that leaves nothing to write; in a
     * code block that is not closed an item would be no task, which throws
     * [OpenCodeBlock], naming [note].
     */
    fun added(
        text: String,
        items: List<String>,
        today: String,
        note: String,
        section: String? = null,
        move: Boolean = false,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): String? {
        val shop = shopOf(Sections.headings(text), section)
        val wanted = toBuy(text, statuses).mapTo(HashSet()) { key(it.text) }
        val new = mutableListOf<String>()
        var written = text

        fun write() {
            if (new.isEmpty()) return
            val before = tasks(written).size
            written = inserted(written, new, shop, statuses)
            if (tasks(written).size != before + new.size) throw OpenCodeBlock(note)
            new.clear()
        }
        said(items).forEach { (key, item) ->
            if (key !in wanted) {
                TaskLine.written(TaskFields(text = item, created = today))?.let { new += it }
            } else if (move && shop != null) {
                // What was given before it goes before it.
                write()
                written = brought(written, key, shop, note, statuses)
            }
        }
        write()
        return written.takeIf { it != text }
    }

    /**
     * [text] with the open item on [line] -- reading [item] -- at the end of
     * [section], with its indented lines, every byte of its text and its days
     * as they were; one that was under another item loses its own
     * indentation, and its lines as much. The heading it leaves stays. Null
     * when it is in that section already. An item that is not there, or not
     * open, throws [TaskNotFound], and one that would land in a code block
     * that is not closed [OpenCodeBlock], naming [note].
     */
    fun moved(
        text: String,
        line: Int,
        item: String,
        section: String,
        note: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): String? {
        val lines = text.lines()
        val named =
            toBuy(text, statuses).filter {
                canLift(lines, it) && (it.text == item || TaskLine.indexedText(lines[it.line]) == item)
            }
        val task = named.find { it.line == line } ?: named.firstOrNull() ?: throw TaskNotFound(item)
        val headings = Sections.headings(text)
        val shop = shopOf(headings, section) ?: return null
        if (headings.over(task)?.let(::nameOf) == shop.name) return null
        return lifted(text, task, shop, note, statuses)
    }

    /** [text] with what is to buy as [key] in [shop]: as it is when it is there, or stands where it cannot be taken from. */
    private fun brought(
        text: String,
        key: String,
        shop: Shop,
        note: String,
        statuses: TaskStatuses,
    ): String {
        val lines = text.lines()
        val headings = Sections.headings(text)
        val named = toBuy(text, statuses).filter { key(it.text) == key }
        if (named.any { headings.over(it)?.let(::nameOf) == shop.name }) return text
        return named.find { canLift(lines, it) }?.let { lifted(text, it, shop, note, statuses) } ?: text
    }

    /** Whether [task] is a line of its own: one in a quote is part of the quote. */
    private fun canLift(
        lines: List<String>,
        task: ParsedTask,
    ): Boolean = lines.getOrNull(task.line)?.let(TaskLine::isTask) == true

    /** [text] with [task] and its lines taken out and written again in [shop]. */
    private fun lifted(
        text: String,
        task: ParsedTask,
        shop: Shop,
        note: String,
        statuses: TaskStatuses,
    ): String {
        val lines = text.lines().toMutableList()
        val at = task.line
        val indent = lines[at].indexOfFirst { !it.isWhitespace() }
        val next = Sections.headings(text).find { it.line > at }?.line ?: lines.size
        val own = lines.subList(at, NoteLines.endOfItem(lines, at, next, indent = indent) + 1)
        val block = own.map { it.drop(minOf(indent, it.length - it.trimStart().length)) }
        own.clear()
        if (at > 0 && at < lines.size && lines[at - 1].isBlank() && lines[at].isBlank()) lines.removeAt(at)
        val end = VaultEdits.lineEnding(text)
        val moved = inserted(lines.joinToString(end), block, shop, statuses).lines().dropLastWhile { it.isBlank() }
        val written = moved.joinToString(end) + end
        if (tasks(written).size != tasks(text).size) throw OpenCodeBlock(note)
        return written
    }

    /**
     * [text] with the lines [block] after the last task, with its lines, of
     * [shop]'s section: the first of its name with something to buy, else the
     * last of them. With no task in it they go after its last line, a blank
     * line on each side, and with no such heading under one made at the note's
     * end. With no [shop] the section is that of the note's first task, and
     * the note's end when it has none.
     */
    private fun inserted(
        text: String,
        block: List<String>,
        shop: Shop?,
        statuses: TaskStatuses,
    ): String {
        val end = VaultEdits.lineEnding(text)
        val headings = Sections.headings(text)
        val tasks = tasks(text)
        val from =
            if (shop == null) {
                tasks.firstOrNull()?.let { headings.over(it)?.line ?: ABOVE }
            } else {
                val named = headings.filter { nameOf(it) == shop.name }
                val open = tasks.filter { statuses.isOpen(it.status) }.map { headings.over(it)?.line }
                (named.find { it.line in open } ?: named.lastOrNull())?.line
            }
        if (from == null) {
            val opening = if (shop == null) emptyList() else listOf("## ${shop.written}", "")
            val above = text.trimEnd().let { if (it.isEmpty()) it else it + end + end }
            return above + (opening + block).joinToString(end) + end
        }
        val lines = text.lines().toMutableList()
        val next = headings.find { it.line > from }?.line ?: lines.size
        val last = tasks.lastOrNull { it.line in from + 1 until next }
        if (last != null) {
            val at = NoteLines.endOfItem(lines, last.line, next) + 1
            val isEnd = at == lines.size
            lines.addAll(at, block)
            if (isEnd) lines.add("")
        } else {
            val gap = lines.subList((from until next).last { lines[it].isNotBlank() } + 1, next)
            gap.clear()
            gap.addAll(listOf("") + block + "")
        }
        return lines.joinToString(end)
    }

    /** A section a person chose: how its heading is [written] when it is made, and the [name] it is found by. */
    private class Shop(
        val written: String,
        val name: String,
    )

    /**
     * [section] as one of [headings], or as the heading to make: one line,
     * without the `#`s a person typed in front. Null when it says nothing.
     */
    private fun shopOf(
        headings: List<Sections.Heading>,
        section: String?,
    ): Shop? {
        val said = section?.let(::spaced) ?: return null
        val chosen = Shop(said, nameOf(said))
        if (headings.any { nameOf(it) == chosen.name }) return chosen.takeIf { it.name.isNotEmpty() }
        val bare = said.trimStart('#').trim()
        return Shop(bare, nameOf(bare)).takeIf { it.name.isNotEmpty() }
    }

    private fun nameOf(heading: Sections.Heading): String = spaced(Sections.plain(heading.text))

    /** The name a heading made of [written] is read back with. */
    private fun nameOf(written: String): String =
        Sections
            .headings("## $written")
            .firstOrNull()
            ?.let(::nameOf)
            .orEmpty()

    /** The heading [task] is under. */
    private fun List<Sections.Heading>.over(task: ParsedTask): Sections.Heading? = lastOrNull { it.line < task.line }

    /** [items] by the key each is compared by, each once, as they are written: blank ones left out. */
    private fun said(items: List<String>): List<Pair<String, String>> =
        items.map { keyOf(it) to spaced(it) }.filter { it.first.isNotEmpty() }.distinctBy { it.first }

    private fun tasks(text: String): List<ParsedTask> = TaskExtractor.extract(MarkdownParser.parseNote(text))

    private fun spaced(text: String): String = text.replace(SPACES, " ").trim()

    /** [key] of an item that is not in the note yet, read as the note would read it. */
    private fun keyOf(item: String): String = key(TaskLine.indexedText("- [ ] ${spaced(item)}").orEmpty())

    /**
     * An item's text as two are compared: without case, with the Arabic `ي`
     * and `ك` as the Persian letters, a zero-width non-joiner as a space, runs
     * of white space as one, and without the part in round brackets it ends
     * with, unless it is nothing else.
     */
    internal fun key(text: String): String {
        val folded =
            spaced(text.replace('\u200C', ' '))
                .lowercase(Locale.ROOT)
                .replace('\u064A', '\u06CC')
                .replace('\u0643', '\u06A9')
        return folded.replace(BRACKETS, "").ifEmpty { folded }
    }

    /** Before the first line: what is above every heading. */
    private const val ABOVE = -1
}

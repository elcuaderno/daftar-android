package me.parham1995.notes.markdown

import java.time.LocalDate

/** What kind of day a field marks. */
enum class DateKind(
    /** The field's key, and the front matter's property. */
    val key: String,
) {
    /** A day that comes once: a passport's last. */
    EXPIRES("expires"),

    /** A day that comes back each year: a birthday. */
    YEARLY("yearly"),
}

/** One day a note marks: its kind, the day as written, its label, and the zero-based line it is on. */
data class DateField(
    val kind: DateKind,
    val day: LocalDate,
    val label: String,
    val line: Int,
    /** The heading it is under, to open the note at; empty for none. */
    val section: String = "",
)

/**
 * The days a note marks where they are written: `[expires:: 2030-02-10
 * Residence card]` and `[yearly:: 1990-05-04 Sara's birthday]`, and the front
 * matter's `expires` and `yearly`. `dates-ahead.md` in daftar-linux's
 * `docs/specs/`, section 1, which `daftar-cli` and the Mac follow too.
 *
 * The key and the brackets are read as [InlineFields] reads its own, but
 * every field of a line counts, on any line of a note.
 */
object DateFields {
    /** What stands for a character of a code span, and for one of a comment, while the fields are looked for. */
    private const val CODE = '\uFFFC'
    private const val COMMENT = '\uFFFB'
    private const val MARKER = "%%"

    private val OPENING = Regex("""\[(expires|yearly)[ \t]*::""", RegexOption.IGNORE_CASE)
    private val VALUE = Regex("""^([0-9]{4}-[0-9]{2}-[0-9]{2})(?:\s+(.*))?$""", RegexOption.DOT_MATCHES_ALL)
    private val HEADING = Regex("""^ {0,3}#{1,6}[ \t]+(.*?)[ \t]*#*[ \t]*$""")
    private val TICKS = Regex("`+")

    /**
     * Every day the note [text] called [title] marks, in the order written.
     *
     * A field with no label is called by the heading it is under and the
     * title, never by its line: a line of an identity note holds the number
     * beside the day, and a label is shown on a lock screen.
     */
    fun read(
        text: String,
        title: String,
    ): List<DateField> {
        val out = properties(text, title).toMutableList()
        if ("::" !in text) return out
        val lines = text.lines()
        val masked = masked(lines)
        var heading = ""
        masked.forEachIndexed { at, line ->
            val found = fields(line)
            HEADING
                .matchEntire(line)
                ?.groups
                ?.get(1)
                ?.let { heading = shown(lines[at], line, it.range, found) }
            found.forEach { field ->
                val (day, label) = value(lines[at].substring(field.value)) ?: return@forEach
                out += DateField(field.kind, day, label.ifEmpty { called(heading, title) }, at, heading)
            }
        }
        return out
    }

    /** What a field with no label is called: its heading and the title, or the title when they are one. */
    private fun called(
        heading: String,
        title: String,
    ): String = if (heading.isEmpty() || heading == title) title else "$heading · $title"

    /** The front matter's `expires` and `yearly`: a note about one thing, called by its title. */
    private fun properties(
        text: String,
        title: String,
    ): List<DateField> =
        FrontMatter.parse(text).mapNotNull { property ->
            val kind = DateKind.entries.firstOrNull { it.key.equals(property.key.trim(), ignoreCase = true) }
            val day = property.values.firstOrNull()?.let(::dayOf)
            if (kind == null || day == null) null else DateField(kind, day, title, 0)
        }

    /**
     * [inlines] with each field in them drawn as a mark ([MdInline.DateMark]).
     * An inline that is not text stands for one character, so a label may
     * hold a `[[wikilink]]`.
     */
    internal fun marked(inlines: List<MdInline>): List<MdInline> {
        if (inlines.none { it is MdInline.Text && "::" in it.text }) return inlines
        // Where each character of the scan came from: its inline, and its place in that one's text.
        val flat = StringBuilder()
        val from = mutableListOf<Pair<Int, Int>>()
        inlines.forEachIndexed { index, node ->
            if (node is MdInline.Text) {
                node.text.indices.forEach { from += index to it }
                flat.append(node.text)
            } else {
                from += index to 0
                flat.append(CODE)
            }
        }

        fun part(range: IntRange): List<MdInline> =
            range
                .groupBy { from[it].first }
                .map { (index, places) ->
                    val node = inlines[index]
                    if (node is MdInline.Text) {
                        MdInline.Text(node.text.substring(from[places.first()].second, from[places.last()].second + 1))
                    } else {
                        node
                    }
                }

        val out = mutableListOf<MdInline>()
        var cursor = 0
        fields(flat.toString()).forEach { field ->
            val (day, label) = value(InlineFields.source(part(field.value))) ?: return@forEach
            out += part(cursor until field.range.first)
            out += MdInline.DateMark(field.kind, day, label, InlineFields.source(part(field.range)))
            cursor = field.range.last + 1
        }
        if (cursor == 0) return inlines
        return out + part(cursor until flat.length)
    }

    private data class Found(
        val kind: DateKind,
        /** The field, brackets and all. */
        val range: IntRange,
        /** What is between the `::` and the closing bracket. */
        val value: IntRange,
    )

    /** Every field that closes in [line], in order. */
    private fun fields(line: String): List<Found> {
        val out = mutableListOf<Found>()
        var from = 0
        while (true) {
            val match = OPENING.find(line, from) ?: return out
            val close = InlineFields.closing(line, match.range.first)
            if (close == null) {
                from = match.range.last + 1
                continue
            }
            val kind = DateKind.entries.first { it.key.equals(match.groupValues[1], ignoreCase = true) }
            out += Found(kind, match.range.first..close, match.range.last + 1 until close)
            from = close + 1
        }
    }

    /** A field's day and its label, or null when it does not start with a real day. */
    private fun value(said: String): Pair<LocalDate, String>? {
        val (day, label) = VALUE.matchEntire(said.trim())?.destructured ?: return null
        return dayOf(day)?.let { it to label.trim() }
    }

    private fun dayOf(said: String): LocalDate? =
        said.trim().takeIf { VALUE.matches(it) }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** A heading's own words: with no field, comment or mark of emphasis in it. */
    private fun shown(
        line: String,
        masked: String,
        words: IntRange,
        fields: List<Found>,
    ): String {
        val kept = words.filter { at -> masked[at] != COMMENT && fields.none { at in it.range } }
        return Sections.plain(kept.map { line[it] }.joinToString("")).trim()
    }

    /**
     * [lines] with the front matter, the code and the comments covered, each
     * character by one that opens nothing, so a place in one is the same
     * place in the other.
     */
    private fun masked(lines: List<String>): List<String> {
        val prose = NoteLines.prose(lines)
        val out =
            lines.mapIndexedTo(mutableListOf()) { at, line ->
                if (prose[at]) withoutCode(line) else CODE.toString().repeat(line.length)
            }
        val markers =
            out.flatMapIndexed { at, line ->
                Regex.fromLiteral(MARKER).findAll(line).map { at to it.range.first }
            }
        // An odd marker is text, as the reader has it (CommentPostProcessor).
        markers.chunked(2).filter { it.size == 2 }.forEach { (open, close) ->
            for (at in open.first..close.first) {
                val start = if (at == open.first) open.second else 0
                val end = if (at == close.first) close.second + MARKER.length else out[at].length
                out[at] = out[at].replaceRange(start, end, COMMENT.toString().repeat(end - start))
            }
        }
        return out
    }

    /** [line] with its code spans covered: from a run of backticks to the next of the same length. */
    private fun withoutCode(line: String): String {
        if ('`' !in line) return line
        val out = StringBuilder(line)
        val runs = TICKS.findAll(line).map { it.range }.toList()
        var at = 0
        while (at < runs.size) {
            val close = (at + 1 until runs.size).firstOrNull { runs[it].count() == runs[at].count() }
            if (close == null) {
                at++
                continue
            }
            for (place in runs[at].first..runs[close].last) out[place] = CODE
            at = close + 1
        }
        return out.toString()
    }
}

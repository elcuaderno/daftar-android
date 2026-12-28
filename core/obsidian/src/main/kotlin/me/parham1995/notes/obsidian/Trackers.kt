package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.NoteLines
import me.parham1995.notes.markdown.OpenCodeBlock
import me.parham1995.notes.markdown.Sections
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

/** What a tracker logs for a day. */
enum class TrackerKind(
    val id: String,
) {
    /** The day's line is there, or not. */
    CHECK("check"),
    NUMBER("number"),
    TEXT("text"),
}

/** A day logged: the value as the note has it, empty for a check, a number with a `.`. */
data class TrackerEntry(
    val day: LocalDate,
    val value: String,
) {
    val number: Double? get() = value.toDoubleOrNull()
}

/** A day that was not logged, and why, as the person is told it. */
class TrackerFailure(
    message: String,
) : IllegalStateException(message)

/**
 * A log kept in a note, one line for a day: `trackers.md` in daftar-linux's
 * `docs/specs/`, which `daftar-cli` and the Mac follow too; change a rule
 * here and theirs have to follow. A section of the vault's `.daftar.toml`:
 *
 * ```toml
 * [trackers.weight]
 * note = "Diet/Weight.md"
 * kind = "number"
 * line = "- {date:D MMM YYYY}: {value} Kg"
 * ```
 *
 * The note is the only store: a day is written by [line], and read back by it.
 */
data class Tracker(
    /** The section's last name: `weight` of `[trackers.weight]`. */
    val id: String,
    /** The path of the note that keeps the log. */
    val note: String,
    val kind: TrackerKind,
    /** The template of a day's line: `{date:<moment.js format>}`, and `{value}` unless it is a check. */
    val line: String,
    val name: String = id,
    /** The heading the lines are under; null is the whole note. */
    val heading: String? = null,
    /** What a number is of: `Kg`. */
    val unit: String? = null,
    /** The values offered for a text. */
    val options: List<String> = emptyList(),
    /** The days it is asked for; null is every day. */
    val days: Set<DayOfWeek>? = null,
    val order: Long = 0,
) {
    private val shape: Shape = requireNotNull(Shape.of(line, kind)) { "not a tracker's line: $line" }

    /** Whether the tracker is asked for on [day]. A day it is not asked for can still be logged. */
    fun asksOn(day: LocalDate): Boolean = days == null || day.dayOfWeek in days

    /** What [text], the note's (null when there is none), has for [day]; null for no entry. */
    fun value(
        text: String?,
        day: LocalDate,
    ): String? = entries(text, day, 1).singleOrNull()?.value

    /** The entries of the [count] days that end on [last], oldest first. */
    fun entries(
        text: String?,
        last: LocalDate,
        count: Int,
    ): List<TrackerEntry> {
        val lines = text?.lines() ?: return emptyList()
        val section = section(text, lines) ?: return emptyList()
        return (count - 1 downTo 0).mapNotNull { back ->
            val day = last.minusDays(back.toLong())
            find(lines, section, day)?.let { TrackerEntry(day, it.value(lines)) }
        }
    }

    /**
     * [typed] as it is written: a number in the digits `0` to `9` with a
     * `.`, whatever keyboard it was typed on. Null when it is no value of
     * this tracker's.
     */
    fun cleaned(typed: String): String? {
        val said = typed.trim()
        return when (kind) {
            TrackerKind.CHECK -> ""
            TrackerKind.NUMBER -> said.map(::plain).joinToString("").takeIf { NUMBER.matches(it) }
            TrackerKind.TEXT ->
                said.takeIf { it.isNotEmpty() && oneLine(it) && !(shape.isRow && '|' in it) }
        }
    }

    /**
     * The edit that logs [typed] on [day], of the note as it is at the
     * write: the day's value replaced where it stands, or put on its line
     * that has none, else the template filled in after the section's last
     * item, or its table's last row. Null when the note says so already. A value that does not fit, and a note,
     * a heading or a table that is not there, throw a [TrackerFailure]: a log
     * the person did not ask for is never made. A line that would not be
     * read back, in a code block with no end, throws an [OpenCodeBlock].
     */
    fun logged(
        day: LocalDate,
        typed: String,
    ): (String?) -> String? =
        edit@{ current ->
            val value = cleaned(typed) ?: throw TrackerFailure(refusal(typed.trim()))
            val text = current ?: throw TrackerFailure("No note $note")
            val lines = text.lines().toMutableList()
            val section = section(text, lines) ?: throw TrackerFailure("No heading $heading in $note")
            val found = find(lines, section, day)
            val bare = if (found == null) ofDay(lines, section, day).firstOrNull() else null
            when {
                found != null -> {
                    val old = lines[found.line]
                    lines[found.line] = old.replaceRange(found.at.first, found.at.last + 1, value)
                    if (old == lines[found.line]) return@edit null
                }
                bare != null -> lines[bare.first] = given(lines[bare.first], bare.second, day, value)
                else -> insert(lines, section, shape.filled(day, value))
            }
            lines.joinToString(ending(text)).also { if (value(it, day) == null) throw OpenCodeBlock(note) }
        }

    /**
     * [raw], a line of [day] with no value, with [value]: in the cell at [at]
     * of a row, which gets the cells up to it when it is cut short, and any
     * other line as the template writes it.
     */
    private fun given(
        raw: String,
        at: IntRange,
        day: LocalDate,
        value: String,
    ): String {
        val said = raw.trimEnd()
        val end = raw.substring(said.length)
        return when {
            !shape.isRow -> raw.takeWhile { it.isWhitespace() } + shape.filled(day, value) + end
            at.first < said.length -> raw.substring(0, at.first).trimEnd() + " $value " + raw.substring(at.first)
            else -> {
                val missing = "  |".repeat(shape.valueCell - cells(said).size)
                said + (if (said.endsWith("|")) "" else " |") + missing + " $value |" + end
            }
        }
    }

    private fun refusal(typed: String): String =
        if (kind ==
            TrackerKind.NUMBER
        ) {
            "“$typed” is not a number of 0 or more"
        } else {
            "“$typed” does not fit on a line of $name"
        }

    /** Puts [added] where a new day goes in [section] of [lines]. */
    private fun insert(
        lines: MutableList<String>,
        section: Section,
        added: String,
    ) {
        val last =
            if (shape.isRow) {
                section.prose.lastOrNull { lines[it].trimStart().startsWith("|") }
                    ?: throw TrackerFailure(
                        "No table under ${heading ?: note.substringAfterLast('/').removeSuffix(".md")}",
                    )
            } else {
                lastItem(lines, section)
            }
        if (last != null) {
            lines.add(last + 1, added)
        } else {
            // The section's first line of its kind: at its end, after one blank line.
            var end = section.to
            while (end > section.from && lines[end - 1].isBlank()) end--
            while (end < lines.size && lines[end].isBlank()) lines.removeAt(end)
            lines.addAll(end, listOfNotNull("".takeIf { end > 0 }, added, "".takeIf { end < lines.size }))
        }
        if (lines.last().isNotEmpty()) lines.add("")
    }

    /** The last line of the last item of [section]'s last list, with what is indented under it. */
    private fun lastItem(
        lines: List<String>,
        section: Section,
    ): Int? =
        section.prose
            .lastOrNull { ITEM.containsMatchIn(lines[it]) }
            ?.let { NoteLines.endOfItem(lines, it, section.to) }

    /** The lines the log is in: from [from] up to [to], and those of them that are prose. */
    private class Section(
        val from: Int,
        val to: Int,
        val prose: List<Int>,
    )

    /** Null when the note has no such heading. */
    private fun section(
        text: String,
        lines: List<String>,
    ): Section? {
        val prose = NoteLines.prose(lines)
        val headings = Sections.headings(text)
        val at = if (heading == null) -1 else headings.indexOfFirst { it.text.trim() == heading }
        if (heading != null && at < 0) return null
        val from = if (at < 0) NoteLines.bodyStart(lines) else headings[at].line + 1
        val next = if (at < 0) null else headings.drop(at + 1).firstOrNull { it.level <= headings[at].level }
        val to = next?.line ?: lines.size
        return Section(from, to, (from until to).filter { prose[it] })
    }

    /** Where a day's value is: its line, and its place on it. */
    private class Found(
        val line: Int,
        val at: IntRange,
        val kind: TrackerKind,
    ) {
        fun value(lines: List<String>): String =
            lines[line].substring(at.first, at.last + 1).let {
                if (kind ==
                    TrackerKind.NUMBER
                ) {
                    it.replace(',', '.')
                } else {
                    it
                }
            }
    }

    /** The last line of [section] that is [day]'s and has an entry. */
    private fun find(
        lines: List<String>,
        section: Section,
        day: LocalDate,
    ): Found? =
        ofDay(lines, section, day).firstNotNullOfOrNull { (line, at) ->
            entry(lines[line], at)?.let { Found(line, it, kind) }
        }

    /** The lines of [section] that are [day]'s, the last first, each with its value's place, which may be empty. */
    private fun ofDay(
        lines: List<String>,
        section: Section,
        day: LocalDate,
    ): Sequence<Pair<Int, IntRange>> {
        val date = MomentFormat.format(shape.format, day)
        return section.prose.asReversed().asSequence().mapNotNull { line ->
            val at = if (shape.isRow) inRow(lines[line], date) else inLine(lines[line], date)
            at?.let { line to it }
        }
    }

    /** The part of [at], a value's place in [raw], that is the entry; null when it holds none. */
    private fun entry(
        raw: String,
        at: IntRange,
    ): IntRange? =
        when (kind) {
            TrackerKind.CHECK -> at
            TrackerKind.TEXT -> at.takeUnless { it.isEmpty() }
            TrackerKind.NUMBER -> NUMBER.find(raw.substring(at))?.range?.let { at.first + it.first..at.first + it.last }
        }

    private fun inRow(
        raw: String,
        date: String,
    ): IntRange? {
        val row = cells(raw)
        val dated = row.getOrNull(shape.dateCell) ?: return null
        if (raw.substring(dated) != date) return null
        // Empty at the row's end for a check, and for a row cut short of the value's cell.
        return row.getOrNull(shape.valueCell) ?: (raw.length until raw.length)
    }

    private fun inLine(
        raw: String,
        date: String,
    ): IntRange? {
        val start = raw.length - raw.trimStart().length
        val end = raw.trimEnd().length
        val head = (shape.before + date + shape.between).trim()
        if (!raw.startsWith(head, start)) return null
        var from = start + head.length
        if (kind ==
            TrackerKind.CHECK
        ) {
            return (end until end).takeUnless { raw.getOrNull(from)?.isLetterOrDigit() == true }
        }
        while (from < end && raw[from].isWhitespace()) from++
        val value = raw.substring(from, maxOf(from, end)).removeSuffix(shape.after.trim()).trimEnd()
        return from until from + value.length
    }

    /** A template cut at its date and its value. */
    private class Shape(
        val before: String,
        val format: String,
        /** The text between the date and the value; what follows the date in a check. */
        val between: String,
        val after: String,
        private val hasValue: Boolean,
        /** The date's and the value's places among a row's cells; -1 for none. */
        val dateCell: Int,
        val valueCell: Int,
        val isRow: Boolean,
    ) {
        fun filled(
            day: LocalDate,
            value: String,
        ): String = before + MomentFormat.format(format, day) + between + (if (hasValue) value else "") + after

        companion object {
            private const val DATE = "{date:"
            private const val VALUE = "{value}"

            /** Null for a template the lines of [kind] could not be read back by. */
            fun of(
                line: String,
                kind: TrackerKind,
            ): Shape? {
                val start = line.indexOf(DATE)
                val close = line.indexOf('}', maxOf(start, 0))
                if (start < 0 || close < 0) return null
                val format = line.substring(start + DATE.length, close)
                val rest = line.substring(close + 1)
                val before = line.substring(0, start)
                val pieces = rest.split(VALUE)
                val fits =
                    format.isNotBlank() &&
                        DATE !in rest &&
                        VALUE !in before &&
                        pieces.size == (if (kind == TrackerKind.CHECK) 1 else 2) &&
                        (kind == TrackerKind.CHECK || pieces.first().isNotBlank())
                if (!fits) return null
                val isRow = line.startsWith("|")
                val cells = if (isRow) cells(line).map { line.substring(it) } else emptyList()
                val dateCell = cells.indexOf(line.substring(start, close + 1))
                val valueCell = cells.indexOf(VALUE)
                if (isRow && (dateCell < 0 || (kind != TrackerKind.CHECK && valueCell < 0))) return null
                return Shape(
                    before = before,
                    format = format,
                    between = pieces.first(),
                    after = pieces.getOrElse(1) { "" },
                    hasValue = pieces.size > 1,
                    dateCell = dateCell,
                    valueCell = valueCell,
                    isRow = isRow,
                )
            }
        }
    }

    companion object {
        /** The settings' section every tracker is under. */
        const val SECTION = "trackers"

        private const val MOST_ORDER = 1000L

        private val NUMBER = Regex("""[0-9]+(?:[.,][0-9]+)?""")
        private val ITEM = Regex("""^\s*(?:[-*+]|[0-9]+[.)])\s""")

        /** Whether [key] is one a tracker names (`trackers.<id>.<key>`): the id and the key's name. */
        internal fun keyOf(key: String): Pair<String, String>? {
            if (!key.startsWith("$SECTION.")) return null
            val inner = key.removePrefix("$SECTION.")
            val id = inner.substringBeforeLast('.', "")
            return if (NotificationRule.isId(id)) id to inner.substringAfterLast('.') else null
        }

        /**
         * The trackers [settings] holds, by their `order`, then as the file
         * writes them. A section with a key missing, or one that does not
         * fit, is no tracker, and the others stand. [root] is the vault's
         * folder when it is known, for the in-vault check of `note`.
         */
        fun all(
            settings: ResolvedSettings,
            root: File? = null,
        ): List<Tracker> {
            val sections = LinkedHashMap<String, MutableMap<String, TomlValue>>()
            settings.values.forEach { (key, value) ->
                val (id, name) = keyOf(key) ?: return@forEach
                sections.getOrPut(id) { HashMap() }[name] = value
            }
            return sections.mapNotNull { (id, keys) -> tracker(id, keys, root) }.sortedBy { it.order }
        }

        private fun tracker(
            id: String,
            keys: Map<String, TomlValue>,
            root: File?,
        ): Tracker? {
            // A text that is there has to be one line; blank is as absent.
            val texts = TEXTS.associateWith { keys[it] }
            if (texts.values.any { it != null && (it !is TomlValue.Text || !oneLine(it.value)) }) return null

            fun text(key: String): String? = (texts[key] as? TomlValue.Text)?.value?.takeIf { it.isNotBlank() }
            val note = text("note")?.trim()?.takeIf { SettingsFromVault.inVault(it, root) } ?: return null
            val kind = TrackerKind.entries.firstOrNull { it.id == text("kind") } ?: return null
            val line = text("line")?.takeIf { Shape.of(it, kind) != null } ?: return null
            val options =
                if ("options" in keys) {
                    (keys["options"] as? TomlValue.Texts)?.value?.takeIf { it.all(::oneLine) } ?: return null
                } else {
                    emptyList()
                }
            val days = if ("days" in keys) NotificationRule.week(keys["days"]) ?: return null else null
            val order =
                if ("order" in keys) {
                    (keys["order"] as? TomlValue.Whole)?.value?.takeIf { it in -MOST_ORDER..MOST_ORDER } ?: return null
                } else {
                    0
                }
            return Tracker(
                id = id,
                note = note,
                kind = kind,
                line = line,
                name = text("name")?.trim() ?: id,
                heading = text("heading")?.trim(),
                unit = text("unit")?.trim(),
                options = options.map { it.trim() }.filter { it.isNotEmpty() },
                days = days,
                order = order,
            )
        }

        private val TEXTS = listOf("note", "kind", "line", "name", "heading", "unit")

        private fun oneLine(text: String): Boolean = text.none { it.isISOControl() }

        private fun ending(text: String): String = if (text.substringBefore('\n', "").endsWith('\r')) "\r\n" else "\n"

        /** Where each cell of [row] is, trimmed; none for a line that is no row. */
        private fun cells(row: String): List<IntRange> {
            if (!row.trimStart().startsWith("|")) return emptyList()
            val bars = row.indices.filter { row[it] == '|' && row.getOrNull(it - 1) != '\\' }.toMutableList()
            if (row.substring(bars.last() + 1).isNotBlank()) bars += row.length
            return bars.zipWithNext { open, close ->
                var from = open + 1
                var to = close
                while (from < to && row[from].isWhitespace()) from++
                while (to > from && row[to - 1].isWhitespace()) to--
                from until to
            }
        }

        /** A digit or a decimal point of any keyboard as the plain one. */
        private fun plain(c: Char): Char =
            when (c) {
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                ',', '\u066B' -> '.'
                else -> c
            }
    }
}

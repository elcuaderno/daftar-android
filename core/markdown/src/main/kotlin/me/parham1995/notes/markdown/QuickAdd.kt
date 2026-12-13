package me.parham1995.notes.markdown

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters

/**
 * A new task typed as one line, `Call Sara tomorrow p2 @hatchup every week`,
 * read into its text and the signifiers its words name (`quick-add.md` in
 * daftar-linux's `docs/specs/`). Every word read is a [Piece] the form shows
 * as a chip before the task is saved, so nothing is ever read silently; a
 * word that reads as nothing stays in the text.
 */
object QuickAdd {
    /** What a [Piece] sets. */
    enum class Kind { SCHEDULED, DUE, PRIORITY, RECURRING, AREA }

    /** The words at [start] until [end] of the line, read as [kind]: [value] is what is written. */
    data class Piece(
        val kind: Kind,
        val start: Int,
        val end: Int,
        val value: String,
    )

    /** The line read: the task's [text] with the [pieces] taken out, and what they set. */
    data class Read(
        val text: String,
        val pieces: List<Piece> = emptyList(),
    ) {
        val scheduled: LocalDate? get() = date(Kind.SCHEDULED)
        val due: LocalDate? get() = date(Kind.DUE)
        val priority: String? get() = of(Kind.PRIORITY)
        val recurring: String? get() = of(Kind.RECURRING)

        /** The id of the area an `@word` named. */
        val area: String? get() = of(Kind.AREA)

        private fun of(kind: Kind) = pieces.firstOrNull { it.kind == kind }?.value

        private fun date(kind: Kind) = of(kind)?.let(LocalDate::parse)
    }

    /** The priorities `p1` to `p5` name, highest first, as the Tasks plugin writes them. */
    val PRIORITIES = listOf("🔺", "⏫", "🔼", "🔽", "⏬")

    /**
     * Reads [line] on [today]. [areas] are the vault's areas: `@id` or `@name`
     * (case and spaces ignored) names one. A repeat rule with no date gets
     * the first day it repeats on as ⏳, since a rule needs a date to repeat
     * from. A piece starting at an offset in [kept] is not read, so its
     * words stay in the text: the chip the person turned off.
     */
    fun read(
        line: String,
        today: LocalDate,
        areas: List<Area> = emptyList(),
        kept: Set<Int> = emptySet(),
    ): Read {
        val words = WORD.findAll(line).map { Word(it.value, it.range.first, it.range.last + 1) }.toList()
        val pieces = mutableListOf<Piece>()
        var i = 0
        while (i < words.size) {
            val found = pieceAt(words, i, today, areas, pieces)?.takeUnless { it.first.start in kept }
            if (found == null) {
                i++
            } else {
                pieces += found.first
                i += found.second
            }
        }
        val withDate = withRepeatDate(pieces, today)
        return Read(textWithout(line, withDate), withDate.sortedBy { it.start })
    }

    /** The piece that starts at word [i], with how many words it takes; null when none does or its kind is taken. */
    private fun pieceAt(
        words: List<Word>,
        i: Int,
        today: LocalDate,
        areas: List<Area>,
        taken: List<Piece>,
    ): Pair<Piece, Int>? {
        fun has(kind: Kind) = taken.any { it.kind == kind }
        val word = words[i]
        val lower = word.text.lowercase()
        if (!has(Kind.PRIORITY)) {
            PRIORITY.matchEntire(lower)?.let { m ->
                return Piece(Kind.PRIORITY, word.start, word.end, PRIORITIES[m.groupValues[1].toInt() - 1]) to 1
            }
        }
        if (!has(Kind.AREA) && lower.startsWith("@") && lower.length > 1) {
            val name = squash(lower.drop(1))
            areas.firstOrNull { squash(it.id) == name || squash(it.name) == name }?.let {
                return Piece(Kind.AREA, word.start, word.end, it.id) to 1
            }
        }
        if (!has(Kind.RECURRING)) {
            repeatAt(words, i)?.let { (rule, n) ->
                return Piece(Kind.RECURRING, word.start, words[i + n - 1].end, rule) to n
            }
        }
        if ((lower == "due" || lower == "by") && !has(Kind.DUE)) {
            dateAt(words, i + 1, today)?.let { (day, n) ->
                return Piece(Kind.DUE, word.start, words[i + n].end, day.toString()) to n + 1
            }
        }
        if (!has(Kind.SCHEDULED)) {
            val on = if (lower == "on") 1 else 0
            dateAt(words, i + on, today)?.let { (day, n) ->
                return Piece(Kind.SCHEDULED, word.start, words[i + on + n - 1].end, day.toString()) to n + on
            }
        }
        return null
    }

    /** A day named by the words from [i], with how many words name it. */
    private fun dateAt(
        words: List<Word>,
        i: Int,
        today: LocalDate,
    ): Pair<LocalDate, Int>? {
        val w = words.getOrNull(i)?.text?.lowercase() ?: return null
        val next = words.getOrNull(i + 1)?.text?.lowercase()
        val third = words.getOrNull(i + 2)?.text?.lowercase()
        ISO.matchEntire(w)?.let { return runCatching { LocalDate.parse(w) }.getOrNull()?.let { it to 1 } }
        when (w) {
            "today", "tonight" -> return today to 1
            "tomorrow", "tmr", "tmrw" -> return today.plusDays(1) to 1
        }
        weekday(w)?.let { return onOrAfter(today, it) to 1 }
        if (w == "next") {
            if (next == "week") return today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) to 2
            weekday(next)?.let { return onOrAfter(today, it).plusWeeks(1) to 2 }
        }
        if (w == "in" && next != null && third != null) {
            val count = if (next == "a" || next == "an") 1 else next.toIntOrNull()
            val unit = unitOf(third)
            if (count != null && count > 0 && unit != null) return unit.add(today, count.toLong()) to 3
        }
        month(w)?.let { m ->
            next?.toIntOrNull()?.let { d -> dayOf(today, m, d)?.let { return it to 2 } }
        }
        w.toIntOrNull()?.let { d ->
            month(next)?.let { m -> dayOf(today, m, d)?.let { return it to 2 } }
        }
        return null
    }

    /** A repeat rule from word [i] (`every week`, `every 2 days`, `every monday`, `weekly`), with its word count. */
    private fun repeatAt(
        words: List<Word>,
        i: Int,
    ): Pair<String, Int>? {
        val w = words[i].text.lowercase()
        ADVERBS[w]?.let { return "every $it" to 1 }
        if (w != "every") return null
        val next = words.getOrNull(i + 1)?.text?.lowercase() ?: return null
        if (next == "weekday") return "every weekday" to 2
        unitOf(next)?.takeIf { !next.endsWith("s") }?.let { return "every ${it.word}" to 2 }
        weekday(next)?.let { return "every ${it.name.lowercase()}" to 2 }
        val count = next.toIntOrNull()?.takeIf { it > 1 } ?: return null
        val unit = unitOf(words.getOrNull(i + 2)?.text?.lowercase()) ?: return null
        return "every $count ${unit.word}s" to 3
    }

    /** A repeat rule's first day as ⏳ when the line named no date. */
    private fun withRepeatDate(
        pieces: List<Piece>,
        today: LocalDate,
    ): List<Piece> {
        val rule = pieces.firstOrNull { it.kind == Kind.RECURRING } ?: return pieces
        if (pieces.any { it.kind == Kind.SCHEDULED || it.kind == Kind.DUE }) return pieces
        val day = weekday(rule.value.removePrefix("every "))?.let { onOrAfter(today, it) } ?: today
        // At no place in the line: shown as a chip, taken out of nothing.
        return pieces + Piece(Kind.SCHEDULED, rule.end, rule.end, day.toString())
    }

    private fun textWithout(
        line: String,
        pieces: List<Piece>,
    ): String {
        val out = StringBuilder()
        var at = 0
        pieces.sortedBy { it.start }.forEach { p ->
            if (p.start >= at) {
                out.append(line, at, p.start)
                at = p.end
            }
        }
        out.append(line.substring(at))
        return out
            .toString()
            .split(SPACES)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    private fun onOrAfter(
        today: LocalDate,
        day: DayOfWeek,
    ) = today.with(TemporalAdjusters.nextOrSame(day))

    /** [month] [day] this year, or next year when it has passed; null for no such day. */
    private fun dayOf(
        today: LocalDate,
        month: Month,
        day: Int,
    ): LocalDate? {
        val first = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
        return if (first.isBefore(today)) runCatching { first.plusYears(1) }.getOrNull() else first
    }

    private fun squash(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    private fun weekday(word: String?): DayOfWeek? = word?.let { WEEKDAYS[it] }

    private fun month(word: String?): Month? = word?.let { MONTHS[it] }

    private enum class Unit(
        val word: String,
    ) {
        DAY("day"),
        WEEK("week"),
        MONTH("month"),
        YEAR("year"),
        ;

        fun add(
            day: LocalDate,
            n: Long,
        ): LocalDate =
            when (this) {
                DAY -> day.plusDays(n)
                WEEK -> day.plusWeeks(n)
                MONTH -> day.plusMonths(n)
                YEAR -> day.plusYears(n)
            }
    }

    private fun unitOf(word: String?): Unit? = Unit.entries.firstOrNull { word == it.word || word == it.word + "s" }

    private data class Word(
        val text: String,
        val start: Int,
        val end: Int,
    )

    private val WORD = Regex("""\S+""")
    private val SPACES = Regex("""\s+""")
    private val ISO = Regex("""\d{4}-\d{2}-\d{2}""")
    private val PRIORITY = Regex("""p([1-5])""")

    private val ADVERBS = mapOf("daily" to "day", "weekly" to "week", "monthly" to "month", "yearly" to "year")

    private val WEEKDAYS: Map<String, DayOfWeek> =
        DayOfWeek.entries
            .flatMap { day ->
                val name = day.name.lowercase()
                listOf(name to day, name.take(3) to day)
            }.toMap() +
            mapOf("tues" to DayOfWeek.TUESDAY, "thur" to DayOfWeek.THURSDAY, "thurs" to DayOfWeek.THURSDAY)

    private val MONTHS: Map<String, Month> =
        Month.entries
            .flatMap { m ->
                val name = m.name.lowercase()
                listOf(name to m, name.take(3) to m)
            }.toMap() + ("sept" to Month.SEPTEMBER)
}

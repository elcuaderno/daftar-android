package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/**
 * One task as it is actually written in the file.
 *
 * Everything else in the app works with a task as the index stored it -- text
 * with the markup and the trailing emoji taken off -- and none of that can be
 * written back. Ticking a task means editing the line that produced it, so this
 * is the piece that goes the other way: from a raw line to what the index would
 * have made of it, and from a raw line to the same line completed.
 */
object TaskLine {
    /**
     * `- [ ] `, `* [x] `, `1. [/] `, `- [>] ` -- marker, status, and the rest.
     *
     * Any single character is a status, as it is to the Tasks plugin and to
     * the parser: a line the note shows as a task has to be one this can tick.
     * A space or the line's end follows the box, as in Obsidian:
     * `- [x](https://example.com)` is a link in a list, not a task.
     */
    private val LINE = Regex("""^(\s*(?:[-*+]|\d+[.)])\s+)\[([^\]\n])](?:\s+|$)(.*)$""")

    fun isTask(raw: String): Boolean = LINE.matches(raw)

    fun isOpen(
        raw: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): Boolean =
        LINE
            .find(raw)
            ?.groupValues
            ?.get(2)
            ?.let { statuses.isOpen(it.single()) } ?: false

    /** The character between the brackets, or null when [raw] is not a task. */
    fun statusOf(raw: String): Char? =
        LINE
            .find(raw)
            ?.groupValues
            ?.get(2)
            ?.single()

    /** The task's reason ([InlineFields]), or null when it gives none. */
    fun reasonOf(raw: String): String? = fieldsOf(raw)?.reason

    /** The task's inline fields ([InlineFields]), or null when [raw] is not a task. */
    fun fieldsOf(raw: String): InlineFields.Split? {
        val parts = parts(raw) ?: return null
        return InlineFields.split(TaskMetadata.split(parts.rest).text)
    }

    /** What follows the task's `🆔`, an ID or not; null when it has no `🆔`. */
    fun idField(raw: String): String? = parts(raw)?.value(ID)

    /** Whether completing it would drop a repeat rule the app cannot re-create. */
    fun isRecurring(raw: String): Boolean =
        LINE
            .find(raw)
            ?.groupValues
            ?.get(3)
            ?.contains(RECUR) ?: false

    /**
     * The same line, ticked and dated, or null when it is not an open task or
     * is already done.
     *
     * The date goes on the end because that is where the Tasks plugin's
     * metadata lives and where every other completed line in this vault carries
     * it. A reason goes: it belonged to the status the task had.
     */
    fun complete(
        raw: String,
        today: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): String? {
        val match = LINE.find(raw) ?: return null
        val (prefix, state, whole) = match.destructured
        if (!statuses.isOpen(state.single())) return null
        // A block id stays the line's last word: that is what makes it one.
        val (body, id) = splitBlockId(whole)
        // The field, not the emoji: a ✅ in the sentence is the sentence's.
        if (Parts("", body, "").has(DONE)) return null
        return "$prefix[x] ${fieldsSetIn(body, LEAVE_STATUS).trimEnd()} $DONE $today$id"
    }

    /**
     * Completes a repeating task: the next occurrence, then the one just done.
     *
     * Two lines, because that is what completing a repeat means -- the work
     * comes back. The new one goes first, which is where the Tasks plugin puts
     * it, so the open task stays above the record of the finished one.
     *
     * Null when this is not an open repeating task. When its rule is not one
     * the app will act on, when it carries no date to move (a repeat with no
     * dates has no next occurrence to describe, and copying the line unchanged
     * would only duplicate it), or when a step runs off the end of the
     * calendar, the task is finished alone, with no next occurrence, as
     * `jalali-recurrence.md` in daftar-linux's `docs/specs/` has it.
     *
     * Every date on the line moves by the same number of days. The rule decides
     * how far the *leading* date travels -- due, else scheduled, else start --
     * and the others follow by exactly that, so a task scheduled three days
     * before it is due stays scheduled three days before it is due.
     */
    fun completeRecurring(
        raw: String,
        today: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): List<String>? {
        val match = LINE.find(raw) ?: return null
        val (prefix, state, whole) = match.destructured
        if (!statuses.isOpen(state.single())) return null
        // The block id names the line that was there, which is the one being
        // finished; the next occurrence is a new line and gets none, since
        // two lines cannot answer to one id. Neither keeps a reason or whom
        // it waited for: the next one has not been given any, and the
        // finished one changed status. Its epic stays on both.
        val (written, id) = splitBlockId(whole)
        val body = fieldsSetIn(written, LEAVE_STATUS)

        val split = TaskMetadata.split(body)
        val rule = split.meta.firstOrNull { it.emoji == RECUR }?.value ?: return null
        val now = today.toDateOrNull() ?: return null
        val alone = prefix + "[x] " + body.trimEnd() + " " + DONE + " " + today + id
        // The task's `🆔` and `⛔` go on with the work still to do, so links
        // point at it and the ID stays the vault's only one of it
        // (`work-items.md`, section 3.2); a task finished with no next
        // occurrence keeps them.
        val finished = listOf(BLOCKED, ID).fold(body) { text, emoji -> withoutField(text, emoji) ?: text }
        val done = prefix + "[x] " + finished.trimEnd() + " " + DONE + " " + today + id

        val recurrence = TaskRecurrence.parse(rule) ?: return listOf(alone)
        val dates = split.meta.mapNotNull { meta -> meta.date()?.let { meta.emoji to it } }.toMap()
        val leading = MOVED.firstNotNullOfOrNull { dates[it] } ?: return listOf(alone)

        val from = if (recurrence.whenDone) now else leading
        val nextDate = TaskRecurrence.next(from, recurrence, now) ?: return listOf(alone)
        val shift = ChronoUnit.DAYS.between(leading, nextDate)

        val moved =
            split.meta.map { meta ->
                val date = dates[meta.emoji]
                if (meta.emoji in MOVED && date != null) meta.copy(value = date.plusDays(shift).toString()) else meta
            }
        // The next one names its own days; the one done keeps its text.
        val text = moveNamedDays(split.text, MOVED.mapNotNull { dates[it] }, shift)
        val next = prefix + "[ ] " + rebuild(text, moved)
        return listOf(next, done)
    }

    /**
     * A task that names a planned day in its text, `Rent of 16 Dec 2026` or
     * `مورخ ۱۶ آذر ۱۴۰۵`, names the next occurrence's (`jalali-recurrence.md`
     * §2 in daftar-linux): each of [days], said in any of [dayForms], moves by
     * [shift] and keeps its form, in one pass, so a day moved is not moved
     * again. A form counts only as a whole word: `116 Dec 2026` stays.
     */
    internal fun moveNamedDays(
        text: String,
        days: List<LocalDate>,
        shift: Long,
    ): String {
        val moves = days.flatMap { dayForms(it).zip(dayForms(it.plusDays(shift))) }
        val word = { c: Char? -> c != null && c.isLetterOrDigit() }
        val out = StringBuilder()
        var at = 0
        while (at < text.length) {
            val found =
                moves.firstOrNull { (old, _) ->
                    text.startsWith(old, at) && !word(out.lastOrNull()) && !word(text.getOrNull(at + old.length))
                }
            if (found != null) {
                out.append(found.second)
                at += found.first.length
            } else {
                out.append(text[at])
                at++
            }
        }
        return out.toString()
    }

    /**
     * The ways a task's text names [day]: `16 Dec 2026`, `16 December 2026`
     * (each also with the day as `06`), `2026-12-16`, and its Jalali chip,
     * `۱۶ آذر ۱۴۰۵`. Each form of a day lines up with the same form of another.
     */
    internal fun dayForms(day: LocalDate): List<String> {
        val long = day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        val short = long.take(3)
        val padded = day.dayOfMonth.toString().padStart(2, '0')
        return listOf(
            "${day.dayOfMonth} $short ${day.year}",
            "$padded $short ${day.year}",
            "${day.dayOfMonth} $long ${day.year}",
            "$padded $long ${day.year}",
            day.toString(),
            Jalali.date(day),
        )
    }

    /**
     * The line after a tap on its box: an open task is done and dated
     * [today], with its next occurrence on the line above when it repeats; a
     * closed one is open again and loses its done or cancelled date. The
     * reason goes with the status it was given with. Null when [raw] is not
     * a task.
     *
     * It is [withStatus] to `x` or to a space, so a tap adds no rule of its
     * own (`task-reasons-and-statuses.md` in daftar-linux's `docs/specs/`,
     * section 3).
     */
    fun toggled(
        raw: String,
        today: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): List<String>? {
        val status = statusOf(raw) ?: return null
        return withStatus(raw, if (statuses.isOpen(status)) 'x' else ' ', today, statuses)
    }

    /**
     * The line with its status set to [status], as the board writes a task
     * dropped on another column or a picker sets it; null when nothing would
     * change or it is not a task.
     *
     * The closing dates follow the type of the status, not its character, so
     * `[r]` in a vault that calls it "In Review" is under way like `[/]`. To
     * a done-typed status from an open one is the tick, exactly as a tap
     * makes it -- [completeRecurring] for a repeat, which finishes one whose
     * rule the app does not work out with no next occurrence, else
     * [complete] -- with [status] put in for `x` afterwards. Otherwise the
     * status changes, and `✅` is kept when the task was already done-typed,
     * dated [today] when it becomes so, and taken off when it does not stay
     * so; `❌` likewise for cancelled. A block id stays last.
     *
     * A reason and whom the task waits for belong to the status they were
     * given with, so any change of status takes the old ones off, and puts
     * [reason] and [waiting] on when they are given; its epic stays. Asked
     * for the status the task already has, only a given [reason] or
     * [waiting] changes anything.
     */
    fun withStatus(
        raw: String,
        status: Char,
        today: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
        reason: String? = null,
        waiting: String? = null,
    ): List<String>? {
        val match = LINE.find(raw) ?: return null
        val current = match.groupValues[2].single()
        val given = mapOf(InlineFields.REASON to reason, InlineFields.WAITING to waiting)
        // `[X]` is done as `[x]` is; written by hand, it is not rewritten.
        if (current == status ||
            (status == 'x' && current == 'X')
        ) {
            val changes = given.filterValues { it != null }
            return changes.takeIf { it.isNotEmpty() }?.let { withFields(raw, it) }?.let(::listOf)
        }
        val was = statuses.of(current).type
        val becomes = statuses.of(status).type
        val at = match.groups[2]!!.range.first
        if (becomes == StatusType.DONE && !was.isClosed) {
            val ticked =
                (if (isRecurring(raw)) completeRecurring(raw, today, statuses) else null)
                    ?: complete(raw, today, statuses)?.let(::listOf)
                    ?: return null
            // The finished line is the last; the tick wrote `[x]` where the
            // status was, so the same place takes [status].
            val done = ticked.last().replaceRange(at, at + 1, status.toString())
            return ticked.dropLast(1) + (withFields(done, given) ?: done)
        }
        val parts = parts(raw) ?: return null
        val head = parts.head.replaceRange(at, at + 1, status.toString())
        var rest = fieldsSetIn(parts.rest, given)
        for ((emoji, type) in listOf(DONE to StatusType.DONE, CANCELLED to StatusType.CANCELLED)) {
            if (was == type && becomes == type) continue
            rest = withoutField(rest, emoji) ?: rest
            if (becomes == type) rest = rest.trimEnd() + " " + emoji + " " + today
        }
        return listOf(head + rest + parts.tail)
    }

    /**
     * The line with its reason set to [reason] -- written as
     * [InlineFields.written] says, one space after the text and before the
     * emoji -- or taken off when [reason] is blank; null when that is what it
     * already says, or it is not a task. The status and every date stay.
     */
    fun withReason(
        raw: String,
        reason: String?,
    ): String? = withFields(raw, mapOf(InlineFields.REASON to reason))

    /**
     * The line with the inline fields in [changes] set, each by its key
     * (`reason`, `waiting`, `epic`; a null or blank value takes it off), and
     * the others kept, all written after the text in their order; null when
     * that is what it already says, or it is not a task. The status and
     * every date stay.
     */
    fun withFields(
        raw: String,
        changes: Map<String, String?>,
    ): String? {
        val parts = parts(raw) ?: return null
        val line = parts.head + fieldsSetIn(parts.rest, changes) + parts.tail
        return line.takeIf { it != raw }
    }

    /**
     * [rest] -- a task's text and metadata, no block id -- with its inline
     * fields set by [changes] ([InlineFields.written]).
     */
    private fun fieldsSetIn(
        rest: String,
        changes: Map<String, String?>,
    ): String {
        val text = TaskMetadata.split(rest).text
        val signifiers = rest.substring(text.length)
        val written = InlineFields.written(text, changes)
        // A line with no field and none to add is left exactly as written.
        if (written == text) return rest
        return written.trimEnd() + signifiers
    }

    /**
     * The line with the `🆔` [id] among its signifiers, after the rule and
     * the `⛔` and before the dates; null when it has a `🆔` already -- an
     * ID, or something that is none and is never written over -- or is not
     * a task (`work-items.md`, section 3.2).
     */
    fun withId(
        raw: String,
        id: String,
    ): String? {
        require(TaskIds.isId(id)) { "not an ID: $id" }
        val parts = parts(raw) ?: return null
        if (parts.has(ID)) return null
        return parts.reordered(parts.meta + TaskMeta(ID, id))
    }

    /**
     * The line with [id] added to the end of its `⛔` list, or a new `⛔`
     * when it has none; null when the list holds it already, or it is not a
     * task (`work-items.md`, section 3.3).
     */
    fun withDependency(
        raw: String,
        id: String,
    ): String? {
        require(TaskIds.isId(id)) { "not an ID: $id" }
        val parts = parts(raw) ?: return null
        val written = parts.meta.firstOrNull { it.emoji == BLOCKED }
        if (written != null && id in TaskIds.list(written.value)) return null
        val meta =
            if (written == null) {
                parts.meta + TaskMeta(BLOCKED, id)
            } else {
                val value = written.value.trim().trimEnd(',')
                parts.meta.map {
                    if (it ===
                        written
                    ) {
                        it.copy(value = if (value.isEmpty()) id else "$value,$id")
                    } else {
                        it
                    }
                }
            }
        return parts.reordered(meta)
    }

    /**
     * The line with [id] taken out of its `⛔` list, and the `⛔` itself when
     * the list is then empty; null when the list does not hold it, or it is
     * not a task. The blocker keeps its ID.
     */
    fun withoutDependency(
        raw: String,
        id: String,
    ): String? {
        val parts = parts(raw) ?: return null
        val written = parts.meta.firstOrNull { it.emoji == BLOCKED } ?: return null
        val listed = TaskIds.list(written.value)
        if (id !in listed) return null
        val left = listed.filter { it != id }
        val meta =
            if (left.isEmpty()) {
                parts.meta.filter { it !== written }
            } else {
                parts.meta.map { if (it === written) it.copy(value = left.joinToString(",")) else it }
            }
        return parts.reordered(meta)
    }

    /** The task's text and metadata, and its trailing ` ^block-id` or nothing. */
    private fun splitBlockId(body: String): Pair<String, String> {
        val tail = BLOCK_TAIL.find(body)?.value.orEmpty()
        return body.substring(0, body.length - tail.length) to tail.trimEnd()
    }

    /**
     * Finds the line a stored task came from, or null when it is not there.
     *
     * By recorded line number first, and only then by searching, because two
     * tasks in one file can read identically -- "- [ ] follow up" is in this
     * vault more than once -- and the number is what tells them apart. The
     * number is still checked against what the index made of the line, because
     * a note can grow a paragraph above a task between one sync and the next.
     */
    fun locate(
        lines: List<String>,
        line: Int,
        text: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): Int? {
        val at = lines.getOrNull(line)
        if (at != null && indexedText(at) == text) return line
        return lines.indexOfFirst { isOpen(it, statuses) && indexedText(it) == text }.takeIf { it >= 0 }
    }

    /**
     * The line a change of status to [status], asked for on [day], is about.
     *
     * [locate] is not enough for it: a note keeps finished copies of a task,
     * a shopping list most of all, so when lines were added above, the
     * recorded line can hold an old one that says [status] already. So a
     * change that closes a task is of an open one, the nearest to [line], and
     * was made already only when none is left or when the recorded line was
     * closed on [day]. For one that opens a task, [day] is the day the task
     * was closed ([closedOn]): a recorded line closed on another one can be an
     * older copy, so the nearest that is under way is taken, then one closed on
     * [day], which is a tick taken back; then an open one, and a closed one last.
     */
    fun locateForStatus(
        lines: List<String>,
        line: Int,
        text: String,
        status: Char,
        day: String,
        statuses: TaskStatuses = TaskStatuses.DEFAULT,
    ): Int? {
        val type = statuses.of(status).type

        fun says(raw: String) = statusOf(raw).let { it == status || (status == 'x' && it == 'X') }

        fun closedThen(raw: String): Boolean {
            val dates = if (type.isClosed) listOfNotNull(CLOSED_BY[type]) else CLOSED_BY.values
            return dates.any { parts(raw)?.value(it) == day }
        }

        val at = lines.getOrNull(line)?.takeIf { indexedText(it) == text }
        val isIt = at != null && if (type.isClosed) !says(at) || closedThen(at) else closedOn(at) in setOf(null, day)
        if (isIt) return line
        val named = lines.indices.filter { indexedText(lines[it]) == text }.sortedBy { abs(it - line) }
        val wanted: List<(String) -> Boolean> =
            if (type.isClosed) {
                listOf({ isOpen(it, statuses) }, { raw -> statusOf(raw)?.let { statuses.of(it).type } == type })
            } else {
                listOf({ isOpen(it, statuses) && !says(it) }, ::closedThen, { isOpen(it, statuses) }, { true })
            }
        return wanted.firstNotNullOfOrNull { fits -> named.firstOrNull { fits(lines[it]) } }
    }

    /** The day [raw] was done or cancelled on, as written; null for an open task, and for one that does not say. */
    fun closedOn(raw: String): String? = parts(raw)?.run { CLOSED_BY.values.firstNotNullOfOrNull(::value) }

    /** A task moved to another day, and what it said before. */
    data class Rescheduled(
        val line: String,
        /** Which date led the move: `📅` or `⏳`. */
        val emoji: String,
        /**
         * What the leading field said before, as written, or null when there
         * was no such field and a scheduled date was added -- which is what
         * tells an undo whether to move the dates back or take it off again.
         * Moving the leading date back to this moves the others back by the
         * same number of days, so that undo is exact.
         */
        val previous: String?,
    )

    /**
     * Moves the task to [date], so that the day it is grouped under is [date].
     *
     * The date that moves to [date] is the one the index files the task by --
     * due, else scheduled ([ParsedTask.actionableOn]) -- because moving any
     * other would leave the task in the group it was just taken out of. The
     * task's other dates (due, scheduled, start) follow by the same number of
     * days, exactly as a repeat moves them, so a task scheduled three days
     * before it is due stays three days before it. Created and done dates are
     * history and stay put. With neither due nor scheduled on the line, a
     * scheduled date is added.
     *
     * Each date is changed where it stands. Nothing else on the line moves:
     * not a repeat rule, not a block id, whose place at the very end is what
     * makes it a block id. An added date goes after the other metadata and
     * before any block id, for the same reason.
     *
     * Null when the line is already filed under [date], or is not a task.
     */
    fun reschedule(
        raw: String,
        date: String,
    ): Rescheduled? {
        val parts = parts(raw) ?: return null
        val target = date.toDateOrNull() ?: return null
        val lead = FILED_BY.firstNotNullOfOrNull { emoji -> parts.find(emoji) }
        if (lead == null) {
            return Rescheduled(parts.head + parts.rest + " " + SCHEDULED + " " + date + parts.tail, SCHEDULED, null)
        }
        val (emoji, range) = lead
        val previous = parts.rest.substring(range.first, range.last + 1)
        if (previous == date) return null
        val from = previous.toDateOrNull()
        // A leading field that is not a date gives no distance to move the
        // others by, so it alone is set and they are left where they are.
        val shift = from?.let { ChronoUnit.DAYS.between(it, target) }
        val edits =
            MOVED
                .mapNotNull { other -> parts.find(other) }
                .mapNotNull { (other, at) ->
                    val value = parts.rest.substring(at.first, at.last + 1)
                    when {
                        other == emoji -> at to (if (at.isEmpty()) " $date" else date)
                        shift == null -> null
                        else -> value.toDateOrNull()?.let { at to it.plusDays(shift).toString() }
                    }
                }.sortedByDescending { (at, _) -> at.first }
        // Right to left, so each replacement leaves the earlier ranges valid.
        val rest = edits.fold(parts.rest) { text, (at, value) -> text.replaceRange(at.first, at.last + 1, value) }
        return Rescheduled(parts.head + rest + parts.tail, emoji, previous)
    }

    /**
     * Takes the scheduled date off the line, or null when it has none.
     *
     * The inverse of the one case of [reschedule] that adds rather than moves:
     * the added date went in as ` ⏳ date` at the end of the metadata, and this
     * takes exactly that back out.
     */
    fun unschedule(raw: String): String? {
        val parts = parts(raw) ?: return null
        val rest = withoutField(parts.rest, SCHEDULED) ?: return null
        return parts.head + rest + parts.tail
    }

    /**
     * Takes every date the task is filed by off the line -- due and
     * scheduled -- so that it has no day at all; null when it has neither.
     *
     * What the board's No Date column writes. [unschedule] is not enough
     * there: a task with a due date keeps its day without its scheduled one.
     * The start date and the history (created, done) stay.
     */
    fun undate(raw: String): String? {
        val parts = parts(raw) ?: return null
        var rest = parts.rest
        FILED_BY.forEach { emoji -> rest = withoutField(rest, emoji) ?: rest }
        if (rest == parts.rest) return null
        return parts.head + rest + parts.tail
    }

    /** The day that makes the task late, as written: its due day, else its scheduled one; null for neither. */
    fun lateDay(raw: String): String? = parts(raw)?.let { parts -> FILED_BY.firstNotNullOfOrNull { parts.value(it) } }

    /**
     * The line with the day that makes it late ([lateDay]) set to [date] and
     * nothing else changed, unlike [reschedule], which moves the task's other
     * days with it (`guided-review.md` in daftar-linux's `docs/specs/`,
     * section 2). Null when it says so already, or has no such day.
     */
    fun withLateDay(
        raw: String,
        date: String,
    ): String? {
        val parts = parts(raw) ?: return null
        val (_, at) = FILED_BY.firstNotNullOfOrNull { parts.find(it) } ?: return null
        val line = parts.head + parts.rest.replaceRange(at.first, at.last + 1, date) + parts.tail
        return line.takeIf { it != raw }
    }

    /**
     * The line with [priority] in place of any it has, or with none when
     * that is null; null when it says so already, or is not a task.
     */
    fun withPriority(
        raw: String,
        priority: String?,
    ): String? {
        val parts = parts(raw) ?: return null
        val (written, others) = parts.meta.partition { TaskMetadata.meaningOf(it.emoji) == "priority" }
        if (written.map { it.emoji } == listOfNotNull(priority)) return null
        return parts.reordered(others + listOfNotNull(priority?.let { TaskMeta(it, "") }))
    }

    /**
     * [rest] without its [emoji] field, the space before it and its value,
     * or null when it has no such field.
     */
    private fun withoutField(
        rest: String,
        emoji: String,
    ): String? {
        val (_, range) = Parts("", rest, "").find(emoji) ?: return null
        val symbol = rest.lastIndexOf(emoji, range.first)
        var start = symbol
        while (start > 0 && rest[start - 1].isWhitespace()) start--
        return rest.removeRange(start, maxOf(range.last + 1, symbol + emoji.length))
    }

    /**
     * A task line cut in three: everything up to the text, the text and its
     * metadata, and whatever follows the metadata -- a block id, trailing
     * space -- which no edit to a date should ever touch.
     */
    private class Parts(
        val head: String,
        val rest: String,
        val tail: String,
    ) {
        private val metadata = TaskMetadata.split(rest)

        /**
         * Where the value of the [emoji] field sits in [rest], or null when the
         * line has no such field. The metadata is a suffix, so the search
         * starts where the sentence ends: an emoji in the prose is prose.
         */
        fun has(emoji: String): Boolean = metadata.meta.any { it.emoji == emoji }

        /** The value of the [emoji] field as written, trimmed; null when there is none. */
        fun value(emoji: String): String? = find(emoji)?.let { (_, at) -> rest.substring(at.first, at.last + 1) }

        /** The signifiers, in the order written. */
        val meta: List<TaskMeta> get() = metadata.meta

        /**
         * The whole line with its text kept and [meta] written in the Tasks
         * plugin's order -- priority, the rule, `🏁`, `⛔`, `🆔`, then the
         * dates -- as Linux's and the Mac's `edited` write them
         * (`work-items.md`, section 3.2). Kinds of the same rank keep the
         * order they were written in.
         */
        fun reordered(meta: List<TaskMeta>): String {
            val ordered = meta.sortedBy { rank(it.emoji) }
            val signifiers = ordered.joinToString("") { " " + "${it.emoji} ${it.value}".trimEnd() }
            return head + metadata.text.trimEnd() + signifiers + tail
        }

        fun find(emoji: String): Pair<String, IntRange>? {
            if (metadata.meta.none { it.emoji == emoji }) return null
            var cursor = metadata.text.length
            metadata.meta.forEach { meta ->
                val at = rest.indexOf(meta.emoji, cursor)
                if (at < 0) return null
                cursor = TaskMetadata.pastSelector(rest, at + meta.emoji.length)
                if (meta.emoji == emoji) {
                    // The value is what follows the symbol, trimmed; an empty
                    // one is an empty range just after the symbol.
                    var begin = cursor
                    while (meta.value.isNotEmpty() && begin < rest.length && rest[begin].isWhitespace()) begin++
                    return emoji to (begin until begin + meta.value.length)
                }
            }
            return null
        }
    }

    private fun parts(raw: String): Parts? {
        val match = LINE.find(raw) ?: return null
        val body = match.groups[3] ?: return null
        val start = body.range.first
        val tail = BLOCK_TAIL.find(body.value)?.value.orEmpty()
        val rest = body.value.substring(0, body.value.length - tail.length)
        return Parts(raw.substring(0, start), rest, tail)
    }

    private fun rebuild(
        text: String,
        meta: List<TaskMeta>,
    ): String =
        (listOf(text.trimEnd()) + meta.map { "${it.emoji} ${it.value}".trimEnd() })
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    private fun TaskMeta.date(): LocalDate? = value.toDateOrNull()

    private fun String.toDateOrNull(): LocalDate? = runCatching { LocalDate.parse(trim()) }.getOrNull()

    /**
     * The line with [range] (`14:00-15:00`) and one space at the start of the
     * task's text, in place of any time it starts with; with [range] null,
     * the time it starts with and the space after it taken off
     * (`day-planning.md` in daftar-linux's `docs/specs/`, sections 3.5 and
     * 3.7). The box, the signifiers and the fields stay where they are. Null
     * when the line already says so, or is no task.
     */
    fun withTime(
        raw: String,
        range: String?,
    ): String? {
        val match = LINE.find(raw) ?: return null
        val body = match.groups[3] ?: return null
        val rest = TaskTime.without(body.value)
        val text = if (range == null) rest else "$range $rest".trimEnd()
        val line = raw.substring(0, body.range.first) + text
        return line.takeIf { it != raw }
    }

    /**
     * What the index would call this line, so a stored task can be matched back
     * to the line it came from.
     *
     * Parsed rather than pattern-matched: the stored text has had wikilinks
     * reduced to their alias, emphasis unwrapped and the emoji metadata
     * stripped, and re-deriving that with a regular expression would be the
     * renderer written a second time and wrong in a different way.
     */
    fun indexedText(raw: String): String? {
        if (!isTask(raw)) return null
        val note = MarkdownParser.parseNote(raw.trimStart())
        return TaskExtractor.extract(note).firstOrNull()?.text
    }

    /**
     * A new task's line from [fields]: `- [ ] text` and its signifiers in the
     * Tasks plugin's order (priority, repeat rule, then ➕ 🛫 ⏳ 📅). Null
     * when there is no text. A task is one line, so line breaks in the text
     * become spaces. The Mac's `TaskLine.written`, by the same name.
     */
    fun written(fields: TaskFields): String? {
        val text =
            fields.text
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        if (text.isEmpty()) return null
        val status = fields.status.takeUnless { it == '\n' || it == ']' } ?: ' '
        val parts = mutableListOf(text)
        fields.priority?.takeIf { it.isNotBlank() }?.let { parts += it }
        fields.recurring
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { parts += "$RECUR $it" }
        listOf("➕" to fields.created, "🛫" to fields.start, SCHEDULED to fields.scheduled, DUE to fields.due)
            .forEach { (emoji, value) -> value?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += "$emoji $it" } }
        return "- [$status] " + parts.joinToString(" ")
    }

    private const val DONE = "✅"
    private const val CANCELLED = "❌"
    private const val RECUR = "🔁"
    private const val ID = "🆔"
    private const val BLOCKED = "⛔"
    private const val SCHEDULED = "⏳"
    private const val DUE = "📅"

    /** What a status that closes a task dates it with. */
    private val CLOSED_BY = mapOf(StatusType.DONE to DONE, StatusType.CANCELLED to CANCELLED)

    /** The dates the index files a task by, in the order it prefers them. */
    private val FILED_BY = listOf(DUE, SCHEDULED)

    /** A trailing block id and whatever space surrounds it. */
    private val BLOCK_TAIL = Regex("""(\s+\^[A-Za-z0-9-]+)?\s*$""")

    /** The dates that describe when a task happens, and so travel with it. */
    private val MOVED = listOf("📅", "⏳", "🛫")

    /** Where the [emoji] signifier goes in [ORDER]; one it does not name goes last. */
    private fun rank(emoji: String): Int = ORDER.indexOf(TaskMetadata.meaningOf(emoji)).takeIf { it >= 0 } ?: ORDER.size

    /** The order the signifiers are written in, by what each means ([TaskMetadata.meaningOf]). */
    private val ORDER =
        listOf(
            "priority",
            "recurring",
            "onCompletion",
            "blocked",
            "id",
            "created",
            "start",
            "scheduled",
            "due",
            "cancelled",
            "done",
        )

    /** What a change of status takes off: the reason and whom it waited for, given with the old status. */
    private val LEAVE_STATUS = mapOf<String, String?>(InlineFields.REASON to null, InlineFields.WAITING to null)
}

/**
 * What a new task is written from ([TaskLine.written]): its text, status,
 * priority emoji (🔺 ⏫ 🔼 🔽 ⏬), repeat rule and dates as `YYYY-MM-DD`.
 * Null is a part left out. The Mac's `TaskFields`, less what Android does
 * not write.
 */
data class TaskFields(
    val text: String = "",
    val status: Char = ' ',
    val priority: String? = null,
    val recurring: String? = null,
    val created: String? = null,
    val start: String? = null,
    val scheduled: String? = null,
    val due: String? = null,
)

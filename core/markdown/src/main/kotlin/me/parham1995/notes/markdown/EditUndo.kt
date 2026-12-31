package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** An undo refused: the lines the edit wrote are not exactly where it wrote them. */
class TextMoved(
    message: String = "the lines the edit wrote are not there any more",
) : Exception(message)

/**
 * What an edit made outside an editor wrote, kept so it can be taken back
 * (`redesign.md` in daftar-linux's `docs/specs/`, section 13.2): the Mac's
 * `EditUndo`, ported by name. It holds the one run of lines the edit
 * changed, as they were ([before]) and as they became ([after]), each with
 * the `\r` it had, from [line] (from 0), so an undo writes back bytes the
 * file already had.
 */
data class EditUndo(
    val path: String,
    val line: Int,
    val before: List<String>,
    val after: List<String>,
    /** What the snackbar says: `Completed: Book the train`. */
    val said: String,
    /** What the edit is called: `Complete Task`. */
    val action: String,
) {
    /** What the person did, which the snackbar names. */
    sealed interface What {
        /** A tap on a task's box. */
        data object Tick : What

        /** A status menu or sheet. */
        data object Status : What

        /** Postpone, or Move to Today. */
        data object Postpone : What

        /** A card dropped on a day of the board: [day] the day, null for No date. */
        data class Move(
            val day: String?,
        ) : What

        /** The task form, saved. */
        data object Form : What

        /** A new task in the note titled [note]. */
        data class Added(
            val note: String,
        ) : What

        /** Sort Tasks in the note titled [note]. */
        data class Sorted(
            val note: String,
        ) : What

        /** A time put at the start of a task by Plan Day (`day-planning.md` §3.5). */
        data object Plan : What

        /** The time at the start of a task taken off (`day-planning.md` §3.7). */
        data object ClearTime : What

        /** A day logged for the tracker called [tracker] (`trackers.md` §2.2). */
        data class Logged(
            val tracker: String,
        ) : What

        /**
         * [items] items put on the shopping list titled [note], [first] the
         * first of them, in [section] when one was chosen (`shopping-list.md` §2).
         */
        data class ToBuy(
            val note: String,
            val items: Int,
            val first: String,
            val section: String?,
        ) : What

        /** [item] of the shopping list moved to [section]. */
        data class MovedToBuy(
            val item: String,
            val section: String,
        ) : What

        /** An epic's card moved to [status]: its note titled [epic]. */
        data class EpicMove(
            val epic: String,
            val status: String,
        ) : What
    }

    companion object {
        /** The longest a task's words are in a snackbar. */
        const val LONGEST = 48

        /**
         * The receipt of an edit that took [old] to [new]: the one run of
         * lines that differs, found from the lines the two share at the start
         * and at the end. Null when nothing changed.
         */
        fun receipt(
            path: String,
            old: String,
            new: String,
            what: What,
            statuses: TaskStatuses = TaskStatuses.DEFAULT,
            today: LocalDate = LocalDate.now(),
        ): EditUndo? {
            if (old == new) return null
            val was = old.split('\n')
            val now = new.split('\n')
            var start = 0
            while (start < was.size && start < now.size && was[start] == now[start]) start++
            var end = 0
            while (end < was.size - start &&
                end < now.size - start &&
                was[was.size - 1 - end] == now[now.size - 1 - end]
            ) {
                end++
            }
            // An edit that only took lines away wrote no line to know its place
            // by: the line above it, or else the one under it, is kept with it.
            if (start + end == now.size) {
                if (start > 0) start-- else end--
            }
            val before = was.subList(start, was.size - end).toList()
            val after = now.subList(start, now.size - end).toList()
            val (said, action) = label(what, before, after, statuses, today)
            return EditUndo(path, start, before, after, said, action)
        }

        /**
         * [text] with the edit of [undo] taken back: [after] at [line]
         * replaced by [before]. Throws [TextMoved] unless the lines there are
         * exactly [after] -- the moved-line guard: a line edited since, a
         * line added or taken away above it, or the task opened again by
         * hand all refuse. A change elsewhere in the note is kept.
         */
        fun reverted(
            text: String,
            undo: EditUndo,
        ): String = reverted(text, undo.line, undo.before, undo.after)

        /** [reverted] from the receipt's parts, as a queued undo holds them. */
        fun reverted(
            text: String,
            line: Int,
            before: List<String>,
            after: List<String>,
        ): String {
            val lines = text.split('\n').toMutableList()
            val end = line + after.size
            if (line < 0 || after.isEmpty() || end > lines.size || lines.subList(line, end) != after) throw TextMoved()
            repeat(after.size) { lines.removeAt(line) }
            lines.addAll(line, before)
            return lines.joinToString("\n")
        }

        /** What the snackbar says and what the edit is called, for an edit that took the lines [before] to [after]. */
        fun label(
            what: What,
            before: List<String>,
            after: List<String>,
            statuses: TaskStatuses = TaskStatuses.DEFAULT,
            today: LocalDate = LocalDate.now(),
        ): Pair<String, String> {
            when (what) {
                is What.Added -> return "Added the task to ${what.note}." to "Add Task"
                is What.Sorted -> return "Sorted the tasks of ${what.note}." to "Sort Tasks"
                is What.Logged -> return "Logged ${what.tracker}." to "Log"
                is What.ToBuy -> {
                    val items = if (what.items == 1) short(what.first) else "${what.items} items"
                    return "Added $items to ${what.section ?: what.note}." to "Add Items"
                }
                is What.MovedToBuy -> return "Moved ${short(what.item)} to ${what.section}." to "Move Item"
                is What.EpicMove -> return "Moved ${what.epic} to ${title(what.status)}." to "Move Epic"
                else -> Unit
            }
            val was = before.firstNotNullOfOrNull { parsed(it.removeSuffix("\r")) }
            val lines = after.mapNotNull { parsed(it.removeSuffix("\r")) }
            // A repeating task that was ticked left two lines: the one that changed status is the task.
            val now = lines.firstOrNull { it.status != was?.status } ?: lines.firstOrNull()
            val words = (now ?: was)?.let { short(it.text) }.orEmpty()

            fun said(verb: String) = if (words.isEmpty()) verb else "$verb: $words"
            if (was != null && now != null && was.status != now.status) {
                val status = statuses.of(now.status)
                return when (status.type) {
                    StatusType.DONE -> said("Completed") to "Complete Task"
                    StatusType.CANCELLED -> said("Cancelled") to "Cancel Task"
                    StatusType.TODO ->
                        if (!statuses.of(was.status).isOpen) {
                            said("Reopened") to "Reopen Task"
                        } else {
                            said(if (now.status == ' ') "To Do" else status.name) to "Change Status"
                        }
                    else -> said(status.name) to "Change Status"
                }
            }
            when (what) {
                What.Postpone -> {
                    val day = now?.let { it.due ?: it.scheduled ?: it.start }?.let(::dayOrNull)
                    return said(day?.let { "Postponed to ${relative(it, today)}" } ?: "Postponed") to "Postpone Task"
                }
                What.Plan -> return said("Planned") to "Plan Task"
                What.ClearTime -> return said("Cleared the time") to "Clear Time"
                is What.Move -> {
                    val day = what.day?.let(::dayOrNull) ?: return said("No date") to "Move Task"
                    return said("Moved to ${relative(day, today)}") to "Move Task"
                }
                else -> Unit
            }
            return said("Changed") to "Edit Task"
        }

        /** A task's words cut to [LONGEST] characters with `…`. */
        fun short(text: String): String {
            val trimmed = text.trim()
            if (trimmed.length <= LONGEST) return trimmed
            return trimmed.take(LONGEST - 1).trim() + "…"
        }

        /**
         * A day as a snackbar says it, relative to [today]: `today`,
         * `tomorrow`, `yesterday`, the weekday for two to six days ahead
         * (`Wed`), else the day and month (`4 Dec`), with the year when it
         * is not this year's.
         */
        fun relative(
            day: LocalDate,
            today: LocalDate,
        ): String {
            val days = ChronoUnit.DAYS.between(today, day)
            return when {
                days == 0L -> "today"
                days == 1L -> "tomorrow"
                days == -1L -> "yesterday"
                days in 2..6 -> WEEKDAYS[day.dayOfWeek.value - 1]
                days >= 7 ->
                    "${day.dayOfMonth} ${MONTHS[day.monthValue - 1]}" +
                        if (day.year == today.year) "" else " ${day.year}"
                else -> span(-days) + " ago"
            }
        }

        private fun span(days: Long): String =
            when {
                days < 14 -> count(days, "day")
                days < 70 -> count(days / 7, "week")
                else -> count(days / 30, "month")
            }

        private fun count(
            n: Long,
            noun: String,
        ) = if (n == 1L) "1 $noun" else "$n ${noun}s"

        private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
        private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

        private fun title(status: String): String =
            status.trim().replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

        private fun dayOrNull(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim()) }.getOrNull()

        /** The task on [line] as the index reads it, or null when it is no task. */
        private fun parsed(line: String): ParsedTask? {
            if (!TaskLine.isTask(line)) return null
            return TaskExtractor.extract(MarkdownParser.parseNote(line.trimStart())).firstOrNull()
        }
    }
}

/**
 * How long a snackbar stays (section 13.4): the Mac's `NoticeKind.seconds`,
 * long enough to read at an easy pace -- five seconds at least, eight for a
 * failure or one that offers Undo, twenty for one that offers a choice, and
 * never more than twenty.
 */
object NoticeTime {
    fun seconds(
        text: String,
        failure: Boolean = false,
        undo: Boolean = false,
        choice: Boolean = false,
    ): Double {
        val words = text.split(Regex("\\s+")).count { it.isNotEmpty() }
        var seconds = maxOf(5.0, 4 + words * 0.3)
        if (failure || undo) seconds = maxOf(seconds, 8.0)
        if (choice) seconds = 20.0
        return minOf(seconds, 20.0)
    }
}

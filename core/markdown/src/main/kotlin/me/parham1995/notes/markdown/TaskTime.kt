package me.parham1995.notes.markdown

import java.util.Locale

/**
 * A time at the start of a task's text, as the Obsidian Day Planner plugin
 * writes it: `09:30 Call Sara`, `14:00-15:30 Write the review`.
 *
 * [start] and [end] are minutes from midnight on the viewer's wall clock; a
 * task has no time zone. [text] is the rest of the text, trimmed, which is
 * what the timeline shows -- everywhere else the text is left as it is.
 *
 * `today-timeline.md` §1 in daftar-linux's `docs/specs/`, shared with Daftar
 * for Linux and the Mac.
 */
data class TaskTime(
    val start: Int,
    val end: Int,
    val text: String,
) {
    companion object {
        /** Without an end, or with one that is not after the start. */
        const val DEFAULT_MINUTES = 30

        private const val DAY = 1440
        private const val HOURS = 24
        private const val MINUTES = 60

        // ASCII digits only; the time, or the range, ends at a space or at the end.
        private val TIME = Regex("""^([0-9]{1,2}):([0-9]{2})(?: ?[-–] ?([0-9]{1,2}):([0-9]{2}))?(?= |$)""")

        /** The time [text] starts with, or null when it starts with none. */
        fun parse(text: String): TaskTime? {
            val match = TIME.find(text) ?: return null
            val g = match.groupValues
            val start = minutes(g[1], g[2]) ?: return null
            val end =
                if (g[3].isEmpty()) {
                    null
                } else {
                    // A range whose end is no time is no range, and what follows the start is no space.
                    minutes(g[3], g[4]) ?: return null
                }
            val until = end?.takeIf { it > start } ?: minOf(start + DEFAULT_MINUTES, DAY)
            return TaskTime(start, until, text.substring(match.range.last + 1).trim())
        }

        /**
         * `14:00-15:00`: the range a plan writes at the start of a task's
         * text (`day-planning.md` §3.5), always with its end, so the length
         * is kept. Both ends are minutes from midnight before 24:00.
         */
        fun range(
            start: Int,
            end: Int,
        ): String = "${clock(start)}-${clock(end)}"

        /**
         * [text] without the time it starts with and the one space after
         * it (Clear Time, `day-planning.md` §3.7); [text] itself when it
         * starts with no time.
         */
        fun without(text: String): String {
            if (parse(text) == null) return text
            val match = TIME.find(text) ?: return text
            return text.substring(match.range.last + 1).removePrefix(" ")
        }

        private fun clock(minute: Int): String = "%02d:%02d".format(Locale.ROOT, minute / MINUTES, minute % MINUTES)

        private fun minutes(
            hour: String,
            minute: String,
        ): Int? {
            val h = hour.toInt()
            val m = minute.toInt()
            return if (h < HOURS && m < MINUTES) h * MINUTES + m else null
        }
    }
}

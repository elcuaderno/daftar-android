package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The one line under a work page's title that says what its counts are
 * (`redesign.md` in daftar-linux's `docs/specs/`, section 12.3): parts joined
 * by ` · `, each a count and its noun, singular for 1. A part whose count is
 * 0 is left out, except the first, which is always there.
 *
 * [say] is the spec's English, which its table is tested against; the app
 * says each [Part] through a plural resource of its own, so the line reads
 * in the phone's language.
 */
object PageHeader {
    /** One part of a summary: what it counts, the count, and the text it names (a note, a day, a length). */
    data class Part(
        val kind: Kind,
        val count: Int = 0,
        val text: String = "",
    )

    enum class Kind {
        /** `Tuesday 1 December`, with the Jalali day after it in [Part.text] when that is on. */
        DATE,
        MEETINGS,
        OVERDUE,
        DUE,

        /** `free 3h 30m`: the length in [Part.text]. */
        FREE,
        TASKS_IN_7_DAYS,
        TASKS_TO_DO_NOW,
        IN_NOTES,
        TASKS_WAITING,
        ON_PEOPLE,
        OPEN,
        CLOSED_IN_14_DAYS,
        CLOSED,

        /** `in <note>`: the note in [Part.text]. */
        IN_NOTE,
        ITEMS,
    }

    /** The summary of a page, from the facts it shows. */
    sealed interface Page {
        /** Today: [date], with [jalali] the Persian date when `appearance.persian_calendar` is on, and [free] left from now. */
        data class Today(
            val date: LocalDate,
            val meetings: Int = 0,
            val overdue: Int = 0,
            val due: Int = 0,
            val free: String? = null,
            val jalali: String? = null,
        ) : Page

        data class Upcoming(
            val tasks: Int,
        ) : Page

        data class Ready(
            val tasks: Int,
            val notes: Int,
        ) : Page

        /** Waiting: [people] are the groups other than Someone. */
        data class Waiting(
            val tasks: Int,
            val people: Int,
        ) : Page

        /** The board: [closed] in the last 14 days, or every one with [allClosed]; [note] when one is chosen. */
        data class Board(
            val open: Int,
            val closed: Int = 0,
            val allClosed: Boolean = false,
            val note: String? = null,
        ) : Page

        data class Epics(
            val open: Int,
            val closed: Int = 0,
        ) : Page

        data class Inbox(
            val items: Int,
        ) : Page
    }

    /** The parts of [page]'s summary, the zero ones left out but the first. */
    fun summary(page: Page): List<Part> {
        val parts =
            when (page) {
                is Page.Today ->
                    listOf(
                        Part(Kind.DATE, text = page.date.format(LONG_DAY) + (page.jalali?.let { " ($it)" } ?: "")),
                        Part(Kind.MEETINGS, page.meetings),
                        Part(Kind.OVERDUE, page.overdue),
                        Part(Kind.DUE, page.due),
                    ) + listOfNotNull(page.free?.takeIf { it.isNotBlank() }?.let { Part(Kind.FREE, 1, it) })
                is Page.Upcoming -> listOf(Part(Kind.TASKS_IN_7_DAYS, page.tasks))
                is Page.Ready -> listOf(Part(Kind.TASKS_TO_DO_NOW, page.tasks), Part(Kind.IN_NOTES, page.notes))
                is Page.Waiting -> listOf(Part(Kind.TASKS_WAITING, page.tasks), Part(Kind.ON_PEOPLE, page.people))
                is Page.Board ->
                    listOfNotNull(
                        Part(Kind.OPEN, page.open),
                        Part(if (page.allClosed) Kind.CLOSED else Kind.CLOSED_IN_14_DAYS, page.closed),
                        page.note?.let { Part(Kind.IN_NOTE, 1, it) },
                    )
                is Page.Epics -> listOf(Part(Kind.OPEN, page.open), Part(Kind.CLOSED, page.closed))
                is Page.Inbox -> listOf(Part(Kind.ITEMS, page.items))
            }
        return parts.filterIndexed { i, part -> i == 0 || part.count > 0 }
    }

    /** The line, in the spec's English. */
    fun say(page: Page): String = summary(page).joinToString(" · ") { say(it) }

    /** One part, in the spec's English. */
    fun say(part: Part): String {
        val n = part.count

        fun noun(
            one: String,
            many: String,
        ) = if (n == 1) one else many
        return when (part.kind) {
            Kind.DATE -> part.text
            Kind.MEETINGS -> "$n ${noun("meeting", "meetings")}"
            Kind.OVERDUE -> "$n overdue"
            Kind.DUE -> "$n due"
            Kind.FREE -> "free ${part.text}"
            Kind.TASKS_IN_7_DAYS -> "$n ${noun("task", "tasks")} in 7 days"
            Kind.TASKS_TO_DO_NOW -> "$n ${noun("task", "tasks")} to do now"
            Kind.IN_NOTES -> "in $n ${noun("note", "notes")}"
            Kind.TASKS_WAITING -> "$n ${noun("task", "tasks")} waiting"
            Kind.ON_PEOPLE -> "on $n ${noun("person", "people")}"
            Kind.OPEN -> "$n open"
            Kind.CLOSED_IN_14_DAYS -> "$n closed in 14 days"
            Kind.CLOSED -> "$n closed"
            Kind.IN_NOTE -> "in ${part.text}"
            Kind.ITEMS -> "$n ${noun("item", "items")}"
        }
    }

    private val LONG_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)
}

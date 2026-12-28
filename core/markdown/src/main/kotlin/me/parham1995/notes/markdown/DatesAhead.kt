package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One of a vault's marked days, with the note it is in. */
data class MarkedDay(
    val path: String,
    val field: DateField,
)

/** A marked day as the list has it: when it is next, and how far that is. */
data class DateAhead(
    val path: String,
    /** The zero-based line of its field; 0 for a property. */
    val line: Int,
    val kind: DateKind,
    val label: String,
    /** The day itself, or a yearly one's next time. */
    val day: LocalDate,
    /** Whole days from today; below zero for one that expired. */
    val days: Long,
    /** The years since a yearly day's own; null for its first time, and for an `expires`. */
    val years: Int? = null,
    /** The heading its field is under; empty for none. */
    val section: String = "",
)

/** How far a day from today on is. */
sealed interface HowFar {
    /** In English, as an alert says it. */
    val said: String

    data object Today : HowFar {
        override val said = "today"
    }

    data object Tomorrow : HowFar {
        override val said = "tomorrow"
    }

    data class Days(
        val n: Long,
    ) : HowFar {
        override val said get() = "in $n days"
    }

    data class Months(
        val n: Long,
    ) : HowFar {
        override val said get() = if (n == 1L) "in 1 month" else "in $n months"
    }

    companion object {
        /** From this many days on, a day is so many months away. */
        private const val IN_MONTHS = 60L

        /** How far [day] is from [today]: in days, and from [IN_MONTHS] of them in whole months. */
        fun of(
            today: LocalDate,
            day: LocalDate,
        ): HowFar {
            val days = ChronoUnit.DAYS.between(today, day)
            return when {
                days <= 0L -> Today
                days == 1L -> Tomorrow
                days < IN_MONTHS -> Days(days)
                else -> Months(ChronoUnit.MONTHS.between(today, day))
            }
        }
    }
}

/**
 * A vault's marked days in the order they come (`dates-ahead.md` in
 * daftar-linux's `docs/specs/`, sections 2 and 3).
 */
data class DatesAhead(
    /** The `expires` days before today, the latest first. */
    val expired: List<DateAhead> = emptyList(),
    /** The days from today on, the soonest first. */
    val ahead: List<DateAhead> = emptyList(),
) {
    val isEmpty: Boolean get() = expired.isEmpty() && ahead.isEmpty()

    companion object {
        /** `ahead.months` when a vault says none, and the least and most it may say. */
        const val MONTHS = 12
        val MONTHS_RANGE = 1L..120L

        /** How near an `expires` day is when Today names it. */
        private const val SOON = 30L

        private val PLACE = compareBy<DateAhead> { it.label }.thenBy { it.path }.thenBy { it.line }

        /** The list of [marked] on [today]: what expired, and what comes in [months] months. */
        fun of(
            marked: List<MarkedDay>,
            today: LocalDate,
            months: Int = MONTHS,
        ): DatesAhead {
            val last = today.plusMonths(months.toLong())
            val all = next(marked, today)
            return DatesAhead(
                expired = all.filter { it.days < 0 }.sortedWith(compareByDescending<DateAhead> { it.day }.then(PLACE)),
                ahead = all.filter { it.days >= 0 && it.day <= last },
            )
        }

        /** Each of [marked] at its next time, the soonest first, however far: what a rule asks. */
        fun next(
            marked: List<MarkedDay>,
            today: LocalDate,
        ): List<DateAhead> =
            marked
                .map { next(it, today) }
                .sortedWith(compareBy<DateAhead> { it.day }.then(PLACE))

        private fun next(
            marked: MarkedDay,
            today: LocalDate,
        ): DateAhead {
            val field = marked.field
            val yearly = field.kind == DateKind.YEARLY
            val day = if (yearly) nextTime(field.day, today) else field.day
            return DateAhead(
                path = marked.path,
                line = field.line,
                kind = field.kind,
                label = field.label,
                day = day,
                days = ChronoUnit.DAYS.between(today, day),
                years = (day.year - field.day.year).takeIf { yearly && it > 0 },
                section = field.section,
            )
        }

        /** The next time [first] comes round, from [today] on; `withYear` puts 29 February on the 28th. */
        private fun nextTime(
            first: LocalDate,
            today: LocalDate,
        ): LocalDate {
            if (!first.isBefore(today)) return first
            val thisYear = first.withYear(today.year)
            return if (thisYear.isBefore(today)) first.withYear(today.year + 1) else thisYear
        }

        /** The days Today names: an `expires` within thirty days, a `yearly` today or tomorrow. */
        fun soon(ahead: List<DateAhead>): List<DateAhead> =
            ahead.filter { it.days in 0L..(if (it.kind == DateKind.EXPIRES) SOON else 1L) }
    }
}

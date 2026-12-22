package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A task's day as a list says it, against today: in words while it is near,
 * and as a date when it is far away. The words themselves are the app's, in
 * the phone's language; a task written in Persian has its own ([inPersian]).
 */
sealed interface RelativeDay {
    /** A due day that passed [days] days ago: the one a list colours as an error. */
    data class Late(
        val days: Int,
    ) : RelativeDay

    /** Any other day that passed: a scheduled day slips, and is not late. */
    data class Ago(
        val days: Int,
    ) : RelativeDay

    data object Today : RelativeDay

    data object Tomorrow : RelativeDay

    data class InDays(
        val days: Int,
    ) : RelativeDay

    /** Too far to count: a short date, with its year when that is not today's; [late] as [Late] is. */
    data class On(
        val day: LocalDate,
        val late: Boolean,
        val withYear: Boolean,
    ) : RelativeDay

    val isLate: Boolean get() = this is Late || (this is On && late)

    /**
     * The day as a task written in Persian says it, with Persian digits and a
     * far one as its Jalali day. The words are the app's `values-fa` ones.
     */
    fun inPersian(today: LocalDate): String =
        when (this) {
            is Late -> Jalali.persianDigits("$days روز تأخیر")
            is Ago -> Jalali.persianDigits("$days روز پیش")
            Today -> "امروز"
            Tomorrow -> "فردا"
            is InDays -> Jalali.persianDigits("$days روز دیگر")
            is On -> Jalali.shortDate(day, today)
        }

    companion object {
        /**
         * What [day] is on [today]. [due] is whether it is a due day (`📅`) of
         * a task still open, which is late once it has passed.
         */
        fun of(
            day: LocalDate,
            today: LocalDate,
            due: Boolean,
        ): RelativeDay {
            val days = ChronoUnit.DAYS.between(today, day)
            return when {
                days == 0L -> Today
                days == 1L -> Tomorrow
                days in 2..AHEAD -> InDays(days.toInt())
                days in -BEHIND..-1 -> if (due) Late(-days.toInt()) else Ago(-days.toInt())
                else -> On(day, late = due && days < 0, withYear = day.year != today.year)
            }
        }

        /** Upcoming's seven days are said in words. */
        private const val AHEAD = 7L

        /** A month of days is still a count a person has a feeling for. */
        private const val BEHIND = 30L
    }
}

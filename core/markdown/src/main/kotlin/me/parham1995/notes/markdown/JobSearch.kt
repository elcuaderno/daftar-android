package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * One application of the job search (`job-board.md` in daftar-linux's
 * `docs/specs/`, section 1): a note with a non-empty `job_stage`, its
 * stage in lower case, and the next booked event and step when it has one.
 */
data class JobApplication(
    val path: String,
    val stage: String,
    val next: String? = null,
    val nextStep: String? = null,
) {
    /** The company: the note's name. */
    val company: String get() = path.substringAfterLast('/').removeSuffix(".md")
}

/** A booked event of an application: when, and whether a time was given or only a day. */
data class JobEvent(
    val application: JobApplication,
    val at: ZonedDateTime,
    val hasTime: Boolean,
)

/** The next booked event from now on, and how many more are booked after it (section 2, Today). */
data class NextJobEvent(
    val event: JobEvent,
    val more: Int,
)

/**
 * The job search as Today and the place counts read it: a port of what
 * `job_search.rs` reads of `job_stage`, `job_next` and `job_next_step`, enough
 * for the next event and the count of going applications. The board itself
 * is the desktop's (wave 3 on the phone).
 */
class JobSearch(
    applications: List<JobApplication>,
    /** The waiting stages (`jobs.waiting`), in lower case. */
    waiting: List<String> = DEFAULT_WAITING,
    /** The closed stages (`jobs.closed`), in lower case. */
    closed: List<String> = DEFAULT_CLOSED,
) {
    val applications: List<JobApplication> = applications.filter { it.stage.isNotBlank() }

    private val waiting = waiting.map { it.trim().lowercase(Locale.ROOT) }.toSet()
    private val closed = closed.map { it.trim().lowercase(Locale.ROOT) }.toSet()

    val isEmpty: Boolean get() = applications.isEmpty()

    fun isGoing(application: JobApplication): Boolean = application.stage !in waiting && application.stage !in closed

    /** Whether [stage] ends an application (`jobs.closed`). */
    fun isClosed(stage: String): Boolean = stage in closed

    /** The closed stages, in the settings' order: the board's closed columns. */
    val closedStages: List<String> = closed.toList()

    /** The applications whose stage is going: neither waiting nor closed. */
    val going: Int get() = applications.count(::isGoing)

    /** The events booked from [now] on, soonest first. A day alone is ahead all that day. */
    fun upcoming(now: ZonedDateTime): List<JobEvent> {
        val here = now.withZoneSameInstant(ZONE)
        return applications
            .mapNotNull { application ->
                val next = application.next ?: return@mapNotNull null
                val (at, hasTime) = parseTime(next) ?: return@mapNotNull null
                val ahead = if (hasTime) !at.isBefore(here) else !at.toLocalDate().isBefore(here.toLocalDate())
                JobEvent(application, at, hasTime).takeIf { ahead }
            }.sortedWith(compareBy<JobEvent> { it.at }.thenBy { it.application.company.lowercase() })
    }

    /** The next booked event from [now] on, with no limit of days, and how many more are booked; null when none is. */
    fun next(now: ZonedDateTime): NextJobEvent? {
        val ahead = upcoming(now)
        return ahead.firstOrNull()?.let { NextJobEvent(it, ahead.size - 1) }
    }

    companion object {
        /** The job search's clock: a time in a note has no zone and is Madrid's. */
        val ZONE: ZoneId = ZoneId.of("Europe/Madrid")

        val DEFAULT_WAITING = listOf("applied")
        val DEFAULT_CLOSED = listOf("rejected", "withdrawn", "declined", "closed")

        private val TIME = Regex("""^(\d{4}-\d{2}-\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2}))?)?$""")

        /**
         * A `job_next` read as Madrid's clock: `YYYY-MM-DDTHH:MM`, with `:SS`
         * or a space instead of `T`, or a day alone; anything else is null.
         * The second is whether a time was given.
         */
        fun parseTime(text: String): Pair<ZonedDateTime, Boolean>? {
            val match = TIME.matchEntire(text.trim().trim('"', '\'')) ?: return null
            val day = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull() ?: return null
            if (match.groupValues[2].isEmpty()) return day.atStartOfDay(ZONE) to false
            val hour = match.groupValues[2].toInt()
            val minute = match.groupValues[3].toInt()
            val second = match.groupValues[4].ifEmpty { "0" }.toInt()
            if (hour > 23 || minute > 59 || second > 59) return null
            return ZonedDateTime.of(LocalDateTime.of(day, LocalTime.of(hour, minute, second)), ZONE) to true
        }
    }
}

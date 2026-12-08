package me.parham1995.notes.markdown

import java.time.LocalDate

/**
 * The Today count (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 3.2), which the Home tab's badge shows: the open tasks with `📅` before
 * today, plus those with `📅` today or, with no `📅`, `⏳` today. A task
 * whose `📅` is later is not counted though its `⏳` is today, since its
 * `📅` wins; a task with only a `⏳` in the past has slipped, and is not
 * counted either.
 */
object TodayCount {
    /** Whether an open task with [due] (`📅`) and [scheduled] (`⏳`) is counted on [today]. */
    fun counts(
        due: String?,
        scheduled: String?,
        today: LocalDate,
    ): Boolean {
        val dueOn = day(due)
        return if (dueOn != null) !dueOn.isAfter(today) else day(scheduled) == today
    }

    private fun day(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
}

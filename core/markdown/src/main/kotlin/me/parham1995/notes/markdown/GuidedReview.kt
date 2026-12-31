package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A task to decide on in the guided review: its late day, and for how many days it has been late. */
data class LateTask(
    val task: WorkTask,
    val day: LocalDate,
    val daysLate: Long,
) {
    /** Late for so long that it is more often one to drop than one to move: the card says so in the warning colour. */
    val isLongLate: Boolean get() = daysLate >= GuidedReview.LONG_LATE
}

/** What a review has done, for the line it ends with. */
data class ReviewTally(
    val moved: Int = 0,
    val done: Int = 0,
    val dropped: Int = 0,
    val someday: Int = 0,
) {
    val isEmpty: Boolean get() = this == ReviewTally()
}

/**
 * The late tasks one at a time, then the week ahead: `guided-review.md` in
 * daftar-linux's `docs/specs/`, which the Mac and `daftar-cli` follow too.
 * Nothing is stored: a task that was answered is not late any more.
 */
object GuidedReview {
    /** The most tasks of the week that may be priorities. */
    const val PRIORITIES = 3

    /** What a star gives. */
    const val PRIORITY = "⏫"

    const val LONG_LATE = 30L

    /** The days after today that [lightest] chooses from. */
    private const val WEEK = 6L

    /** How the review reads through the tasks: the oldest day first, then as the vault has them. */
    private val ORDER = compareBy<LateTask> { it.day }.thenBy { it.task.path }.thenBy { it.task.line }

    /**
     * The tasks of [work] to decide on: to do and not begun, waiting for no
     * one and with no reason, their day before [today], and not on the
     * [shopping] list's note. [shown] narrows them, by the focus.
     */
    fun late(
        work: WorkItems,
        today: LocalDate,
        shopping: String? = work.shopping,
        shown: (WorkTask) -> Boolean = { true },
    ): List<LateTask> =
        work.tasks.indices
            .filter { work.status(it).type == StatusType.TODO }
            .map { work.tasks[it] }
            .filter { it.waiting == null && it.reason == null && it.path != shopping && shown(it) }
            .mapNotNull { task ->
                WorkItems
                    .dayOf(task)
                    ?.takeIf { it.isBefore(today) }
                    ?.let { LateTask(task, it, ChronoUnit.DAYS.between(it, today)) }
            }.sortedWith(ORDER)

    /**
     * [late], from a list read earlier, as it is in [now], the list as it is
     * by its turn: the task of the same note, text and day nearest its line.
     * Null when it is not late any more, or not there.
     */
    fun again(
        late: LateTask,
        now: List<LateTask>,
    ): LateTask? =
        now
            .filter { it.task.path == late.task.path && it.task.text == late.task.text && it.day == late.day }
            .minByOrNull { abs(it.task.line - late.task.line) }

    /**
     * The lightest of the six days after [today]: the one that is the day of
     * the fewest open tasks of [work], less the shopping list's, the earliest
     * of those that are equal.
     */
    fun lightest(
        work: WorkItems,
        today: LocalDate,
    ): LocalDate {
        val held =
            work.tasks.indices
                .filter(work::isListed)
                .mapNotNull { WorkItems.dayOf(work.tasks[it]) }
                .groupingBy { it }
                .eachCount()
        return (1..WEEK).map(today::plusDays).minBy { held[it] ?: 0 }
    }

    /** The open tasks of the week ahead by their day: today's, then the seven days after it as Upcoming has them. */
    fun week(
        work: WorkItems,
        today: LocalDate,
    ): List<UpcomingDay> {
        // Upcoming starts tomorrow: yesterday's Upcoming starts today.
        val now = work.upcoming(today.minusDays(1)).filter { it.day == today }
        return now + work.upcoming(today)
    }

    /** Whether [task] is one of the week's priorities. */
    fun isPriority(task: WorkTask): Boolean = task.priority == PRIORITY || task.priority == "🔺"

    /** Whether one more of [week]'s tasks may be a priority. */
    fun mayChoose(week: List<WorkTask>): Boolean = week.count(::isPriority) < PRIORITIES
}

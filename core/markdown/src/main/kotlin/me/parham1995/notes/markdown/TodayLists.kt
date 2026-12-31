package me.parham1995.notes.markdown

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Why a task is in Do today, which is also the mark its row carries. */
enum class DoTodayKind { OVERDUE, DUE, IN_PROGRESS }

/** One row of Do today: the task (an index into [WorkItems.tasks]) and why it is there. */
data class DoTodayRow(
    val task: Int,
    val kind: DoTodayKind,
    /** How many days late an overdue task is (`3d late`); 0 otherwise. */
    val late: Int = 0,
)

/** One group of Waiting on Today: whom the tasks wait for, null for Someone, and the tasks, oldest `⏳` first. */
data class TodayWaitingGroup(
    val who: String?,
    val tasks: List<Int>,
)

/**
 * Today's task lists (`redesign.md` in daftar-linux's `docs/specs/`, sections
 * 7.2 and 7.3), a port of `TaskLists.groups`: [doToday] and the slipped and
 * waiting tasks, each task once.
 */
data class TodayLists(
    val doToday: List<DoTodayRow> = emptyList(),
    val slipped: List<Int> = emptyList(),
    val waiting: List<TodayWaitingGroup> = emptyList(),
) {
    val overdue: Int get() = doToday.count { it.kind == DoTodayKind.OVERDUE }
    val due: Int get() = doToday.count { it.kind == DoTodayKind.DUE }
    val inProgress: Int get() = doToday.count { it.kind == DoTodayKind.IN_PROGRESS }
    val waitingCount: Int get() = waiting.sumOf { it.tasks.size }

    /** Whether the Slipped and waiting card has anything to show. */
    val hasSlippedOrWaiting: Boolean get() = slipped.isNotEmpty() || waiting.isNotEmpty()

    /** The chips under Today's summary (section 7.4), each left out at 0: in progress, slipped, waiting. */
    fun chips(cardsDue: Int = 0): List<Pair<TodayChip, Int>> =
        listOf(
            TodayChip.IN_PROGRESS to inProgress,
            TodayChip.SLIPPED to slipped.size,
            TodayChip.WAITING to waitingCount,
            TodayChip.CARDS_DUE to cardsDue,
        ).filter { it.second > 0 }

    companion object {
        /**
         * The lists of [items] on [today], of the tasks [keep] keeps (the
         * focus; every task when it keeps all).
         */
        fun of(
            items: WorkItems,
            today: LocalDate,
            keep: (WorkTask) -> Boolean = { true },
        ): TodayLists {
            val tasks = items.tasks

            fun day(text: String?) = text?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
            val open =
                tasks.indices.filter { i ->
                    items.isListed(i) && items.status(i).type != StatusType.NON_TASK && keep(tasks[i])
                }
            val order =
                compareBy<Int>({ WorkItems.dayOf(tasks[it]) ?: LocalDate.MAX }, { TaskBoard.rank(tasks[it].priority) })
                    .thenBy { tasks[it].path }
                    .thenBy { tasks[it].line }

            val overdue = mutableListOf<Int>()
            val dueToday = mutableListOf<Int>()
            val started = mutableListOf<Int>()
            open.forEach { i ->
                val task = tasks[i]
                val due = day(task.due)
                when {
                    due != null && due.isBefore(today) -> overdue += i
                    (due ?: day(task.scheduled)) == today -> dueToday += i
                    items.status(i).type == StatusType.IN_PROGRESS -> started += i
                }
            }
            val doToday =
                overdue.sortedWith(order).map { i ->
                    DoTodayRow(i, DoTodayKind.OVERDUE, ChronoUnit.DAYS.between(day(tasks[i].due), today).toInt())
                } +
                    dueToday.sortedWith(order).map { DoTodayRow(it, DoTodayKind.DUE) } +
                    started.sortedWith(order).map { DoTodayRow(it, DoTodayKind.IN_PROGRESS) }
            val inDoToday = doToday.mapTo(HashSet()) { it.task }

            val rest = open.filter { it !in inDoToday }
            val slipped =
                rest
                    .filter { i ->
                        val task = tasks[i]
                        val type = items.status(i).type
                        type != StatusType.IN_PROGRESS &&
                            type != StatusType.ON_HOLD &&
                            task.waiting == null &&
                            task.reason == null &&
                            task.due == null &&
                            day(task.scheduled)?.isBefore(today) == true
                    }.sortedWith(order)
            val waiting =
                rest.filter { i ->
                    val task = tasks[i]
                    val waits =
                        items.status(i).type == StatusType.ON_HOLD || task.waiting != null || task.reason != null
                    val ahead = WorkItems.dayOf(task)?.isAfter(today) == true
                    waits && !ahead && i !in slipped
                }
            val groups =
                waiting
                    .groupBy { tasks[it].waiting?.let(WorkItems::waitingName)?.lowercase(Locale.ROOT) }
                    .entries
                    .sortedWith(compareBy({ it.key == null }, { it.key }))
                    .map { (_, members) ->
                        TodayWaitingGroup(
                            tasks[members.first()].waiting?.let(WorkItems::waitingName),
                            members.sortedWith(compareBy<Int> { tasks[it].scheduled ?: "9999" }.thenBy { it }),
                        )
                    }
            return TodayLists(doToday, slipped, groups)
        }
    }
}

/** A chip under Today's summary. */
enum class TodayChip { IN_PROGRESS, SLIPPED, WAITING, CARDS_DUE }

/** `today.layout` (section 2.7): the short page of section 7, or the full one. */
enum class TodayLayout {
    SHORT,
    FULL,
    ;

    companion object {
        /** `"full"` is [FULL]; any other value, or none, is [SHORT]. */
        fun parse(said: String?): TodayLayout = if (said == "full") FULL else SHORT
    }
}

/** A part of the Today page, in the spec's names. */
enum class TodaySection {
    TIMELINE,
    MEETINGS,
    DO_TODAY,
    CALM,
    JOBS,
    SLIPPED_WAITING,
    LINKS,

    // The full layout's own cards (macOS 0.32.2's order).
    OVERDUE,
    DUE_TODAY,
    IN_PROGRESS,
    SLIPPED,
    WAITING,
    UPCOMING,
    REVIEW,
    HOLIDAYS,
}

/** What the page has, which decides its parts. */
data class TodayFacts(
    val timeline: Boolean,
    /** Whether the vault has a `Calendar/` folder. */
    val calendar: Boolean,
    val lists: TodayLists,
    /** Whether the vault has applications (a note with `job_stage`). */
    val applications: Boolean,
    val upcoming: Boolean = false,
    val review: Boolean = false,
    val holidays: Boolean = false,
)

object TodayPage {
    /**
     * The parts of the page, in order (section 7.1): for [TodayLayout.SHORT]
     * the timeline (or the meetings list when there is no timeline and the
     * vault has a `Calendar/` folder), Do today or the calm card, the job
     * search when the vault has applications, Slipped and waiting when it
     * has any, and the links row. [TodayLayout.FULL] is each part its own card.
     */
    fun sections(
        facts: TodayFacts,
        layout: TodayLayout,
    ): List<TodaySection> {
        val lists = facts.lists
        val now =
            when {
                facts.timeline -> TodaySection.TIMELINE
                facts.calendar -> TodaySection.MEETINGS
                else -> null
            }
        return when (layout) {
            TodayLayout.SHORT ->
                listOfNotNull(
                    now,
                    if (lists.doToday.isEmpty()) TodaySection.CALM else TodaySection.DO_TODAY,
                    TodaySection.JOBS.takeIf { facts.applications },
                    TodaySection.SLIPPED_WAITING.takeIf { lists.hasSlippedOrWaiting },
                    TodaySection.LINKS,
                )
            TodayLayout.FULL ->
                listOfNotNull(
                    TodaySection.TIMELINE.takeIf { facts.timeline },
                    TodaySection.OVERDUE.takeIf { lists.overdue > 0 },
                    TodaySection.DUE_TODAY.takeIf { lists.due > 0 },
                    TodaySection.IN_PROGRESS.takeIf { lists.inProgress > 0 },
                    TodaySection.CALM.takeIf { lists.doToday.isEmpty() },
                    TodaySection.MEETINGS.takeIf { facts.calendar },
                    TodaySection.SLIPPED.takeIf { lists.slipped.isNotEmpty() },
                    TodaySection.WAITING.takeIf { lists.waiting.isNotEmpty() },
                    TodaySection.UPCOMING.takeIf { facts.upcoming },
                    TodaySection.JOBS.takeIf { facts.applications },
                    TodaySection.REVIEW.takeIf { facts.review },
                    TodaySection.HOLIDAYS.takeIf { facts.holidays },
                )
        }
    }
}

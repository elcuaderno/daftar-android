package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.Areas
import me.parham1995.notes.markdown.DaySpan
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.markdown.TaskTime
import me.parham1995.notes.markdown.TodayLists
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Which area a meeting belongs to (`day-planning.md` in daftar-linux's
 * `docs/specs/`, section 1.2). Worked out when a week note is read, from the
 * vault's settings, so a change to `[areas.*]` moves the meetings at once,
 * the past weeks too.
 */
object MeetingAreas {
    /**
     * The area of [meeting] among [areas], the first rule that gives one:
     * its title, then its organiser (an address before a domain, whatever
     * the order), then its calendars; null is No area. A busy-only meeting
     * matches by its calendars alone.
     */
    fun areaOf(
        meeting: WeekMeeting,
        areas: List<Area>,
    ): Area? {
        val ordered = Areas.ordered(areas)
        if (!meeting.busyOnly) {
            val title = meeting.title.lowercase(Locale.ROOT)
            ordered
                .firstOrNull { area -> area.titles.any { title.contains(it.trim().lowercase(Locale.ROOT)) } }
                ?.let { return it }
            byOrganizer(meeting.organizer, ordered)?.let { return it }
        }
        val calendars = meeting.calendars.map { it.trim().lowercase(Locale.ROOT) }.toSet()
        return ordered.firstOrNull { area -> area.calendars.any { it.trim().lowercase(Locale.ROOT) in calendars } }
    }

    /** An area that names the [organizer]'s address, else one that names its domain or a domain above it. */
    private fun byOrganizer(
        organizer: String?,
        ordered: List<Area>,
    ): Area? {
        // `Organizer: me`, a name, and no organiser match nothing.
        val address = organizer?.trim()?.lowercase(Locale.ROOT)?.takeIf { '@' in it } ?: return null
        val domain = address.substringAfterLast('@')

        fun said(area: Area) = area.organizers.map { it.trim().lowercase(Locale.ROOT) }
        return ordered.firstOrNull { area -> said(area).any { '@' in it && it == address } }
            ?: ordered.firstOrNull { area ->
                said(area).any { '@' !in it && it.isNotEmpty() && (domain == it || domain.endsWith(".$it")) }
            }
    }
}

/**
 * The working day of a date (`day-planning.md` §2.2): the union of the hours
 * of every area whose days hold it when some area has hours, else
 * `calendar.working_day`. Empty is no working day: no free time and no plan.
 */
object WorkingDay {
    private const val HOUR = 60

    fun of(
        date: LocalDate,
        areas: List<Area>,
        fallback: WorkingHours = WorkingHours(),
    ): List<DaySpan> {
        if (areas.none { it.hours.isNotEmpty() }) return listOf(span(fallback))
        return DaySpan.union(areas.flatMap { it.hoursOn(date) })
    }

    /**
     * Where the free time is counted with [focus] (section 2.2): the focused
     * area's hours when it has any, else the working day.
     */
    fun forFocus(
        date: LocalDate,
        areas: List<Area>,
        focus: Focus?,
        fallback: WorkingHours = WorkingHours(),
    ): List<DaySpan> {
        val area = (focus as? Focus.On)?.let { on -> areas.firstOrNull { it.id == on.id } }
        if (area != null && area.hours.isNotEmpty()) return area.hoursOn(date)
        return of(date, areas, fallback)
    }

    /** The first day after [date] that has a working day, within two weeks; the next day when none has. */
    fun next(
        date: LocalDate,
        areas: List<Area>,
        fallback: WorkingHours = WorkingHours(),
    ): LocalDate =
        (1L..LOOK_AHEAD)
            .map { date.plusDays(it) }
            .firstOrNull { of(it, areas, fallback).isNotEmpty() } ?: date.plusDays(1)

    fun span(hours: WorkingHours): DaySpan =
        DaySpan(hours.start.hour * HOUR + hours.start.minute, hours.end.hour * HOUR + hours.end.minute)

    private const val LOOK_AHEAD = 14L
}

/** One row of the day's budget: an area (null for No area), what it has booked, and of how much. */
data class BudgetRow(
    val area: Area?,
    /** Minutes of the area's meetings and timed tasks inside the day, overlaps counted once. */
    val booked: Int,
    /** Minutes of the area's hours on the day; null for an area with none, and for No area. */
    val of: Int?,
) {
    /** Booked over the hours, which is written in red. */
    val over: Boolean get() = of != null && booked > of
}

/** How much of each area's hours the day has booked (`day-planning.md` §2.3). */
object DayBudget {
    /**
     * A row for each area that has hours on the day or something booked on
     * it, in the areas' order, and No area last when it has something; with
     * a [focus], its row alone.
     */
    fun of(
        timeline: DayTimeline,
        areas: AreaMap,
        focus: Focus? = null,
    ): List<BudgetRow> {
        val booked =
            timeline.items
                .groupBy { it.area?.id }
                .mapValues { (_, items) -> DaySpan.union(items.map { DaySpan(it.start, it.end) }).sumOf { it.minutes } }
        val rows =
            areas.areas.mapNotNull { area ->
                val hours = area.hoursOn(timeline.date).sumOf { it.minutes }.takeIf { it > 0 }
                val minutes = booked[area.id] ?: 0
                if (hours == null && minutes == 0) null else BudgetRow(area, minutes, hours)
            } + listOfNotNull(booked[null]?.takeIf { it > 0 }?.let { BudgetRow(null, it, null) })
        return when (focus) {
            null -> rows
            Focus.NoArea -> rows.filter { it.area == null }
            is Focus.On -> rows.filter { it.area?.id == focus.id }
        }
    }
}

/** `[plan]` (`day-planning.md` §3.2), each a vault setting of the shared section. */
data class PlanSettings(
    /** The minutes a task takes when it has no length of its own. */
    val length: Int = DEFAULT_LENGTH,
    /** Minutes left free after each meeting. */
    val buffer: Int = DEFAULT_BUFFER,
    /** A planned start is a multiple of this many minutes past the hour. */
    val step: Int = DEFAULT_STEP,
) {
    companion object {
        const val LENGTH = "plan.length"
        const val BUFFER = "plan.buffer"
        const val STEP = "plan.step"

        private const val DEFAULT_LENGTH = 30
        private const val DEFAULT_BUFFER = 5
        private const val DEFAULT_STEP = 15

        val LENGTHS = 5L..480L
        val BUFFERS = 0L..60L
        val STEPS = setOf(5L, 10L, 15L, 20L, 30L)

        /** The lengths the phone's chip offers (section 3.5). */
        val CHOICES = listOf(15, 30, 45, 60, 90, 120)

        /** The plan's settings of the resolved [settings]; a value out of range was already left out there. */
        fun of(settings: ResolvedSettings): PlanSettings =
            PlanSettings(
                length = settings.whole(LENGTH)?.takeIf { it in LENGTHS }?.toInt() ?: DEFAULT_LENGTH,
                buffer = settings.whole(BUFFER)?.takeIf { it in BUFFERS }?.toInt() ?: DEFAULT_BUFFER,
                step = settings.whole(STEP)?.takeIf { it in STEPS }?.toInt() ?: DEFAULT_STEP,
            )
    }
}

/** A task the plan placed: from [start] to [end], in minutes from midnight. */
data class PlannedTask(
    val task: WorkTask,
    val area: Area?,
    val start: Int,
    val end: Int,
) {
    /** What is written at the start of the task's text: `14:00-15:00`. */
    val range: String get() = TaskTime.range(start, end)

    val minutes: Int get() = end - start
}

/** A day's plan: the tasks placed, in time order, and those that fit nowhere. */
data class DayPlan(
    val planned: List<PlannedTask> = emptyList(),
    val unfit: List<WorkTask> = emptyList(),
) {
    val isEmpty: Boolean get() = planned.isEmpty() && unfit.isEmpty()
}

/**
 * Plan Day (`day-planning.md` §3): places the day's tasks into its free
 * time, one by one in order, each at the earliest start that fits.
 */
object DayPlanner {
    private const val DAY = 1440
    private const val HOUR = 60

    /**
     * The tasks to plan on [day] (section 3.1), as indexes into
     * [WorkItems.tasks]: Today's Do today for the day and its slipped tasks
     * (a passed `⏳` with no `📅`, which the order counts as overdue), of
     * those [keep] keeps, without a task whose text has a time, one that
     * waits, is on hold or is blocked, and one that starts after the day.
     */
    fun candidates(
        items: WorkItems,
        day: LocalDate,
        keep: (WorkTask) -> Boolean = { true },
    ): List<Int> {
        val lists = TodayLists.of(items, day, keep)
        return (lists.doToday.map { it.task } + lists.slipped).filter { i ->
            val task = items.tasks[i]
            TaskTime.parse(task.text) == null &&
                items.status(i).type != StatusType.ON_HOLD &&
                task.waiting == null &&
                !items.isBlocked(i) &&
                task.start?.let(::dayOrNull)?.isAfter(day) != true
        }
    }

    /**
     * [tasks] in the order they are placed (section 3.3): priority, in
     * progress first, the overdue before the day's own and the oldest of
     * them first, a due date before a scheduled one, then the vault's order.
     */
    fun ordered(
        items: WorkItems,
        tasks: List<Int>,
        day: LocalDate,
    ): List<Int> =
        tasks.sortedWith(
            compareBy<Int> { TaskBoard.rank(items.tasks[it].priority) }
                .thenBy { if (items.status(it).type == StatusType.IN_PROGRESS) 0 else 1 }
                .thenBy { i ->
                    WorkItems.dayOf(items.tasks[i])?.takeIf { it.isBefore(day) }?.toEpochDay()
                        ?: Long.MAX_VALUE
                }.thenBy { if (items.tasks[it].due != null) 0 else 1 }
                .thenBy { items.tasks[it].path }
                .thenBy { items.tasks[it].line },
        )

    /**
     * The plan of [day] in [zone] (section 3.4). The free stretches are the
     * working day less every meeting of [meetings] (each followed by
     * [PlanSettings.buffer] minutes), every open task of the day that has a
     * time, and, when [day] is the day of [now], the time before now rounded
     * up to the step. A task goes in its area's hours when its area has
     * hours, else in the working day; [lengths] are the lengths the person
     * set, by [WorkTask.key]. A task is never placed to end at midnight,
     * where its range could not be written.
     */
    fun plan(
        day: LocalDate,
        items: WorkItems,
        meetings: List<WeekMeeting>,
        areas: AreaMap,
        zone: ZoneId,
        fallback: WorkingHours = WorkingHours(),
        settings: PlanSettings = PlanSettings(),
        now: Long? = null,
        keep: (WorkTask) -> Boolean = { true },
        lengths: Map<Long, Int> = emptyMap(),
    ): DayPlan {
        val working = WorkingDay.of(day, areas.areas, fallback)
        val order = ordered(items, candidates(items, day, keep), day)
        if (working.isEmpty() || order.isEmpty()) return DayPlan(unfit = order.map { items.tasks[it] })
        val date = day.toString()
        val timed =
            items.tasks.indices
                .filter { items.isListed(it) && WorkItems.dayOf(items.tasks[it])?.toString() == date }
                .map { TimelineTask(items.tasks[it].key, items.tasks[it].text, date, path = items.tasks[it].path) }
        val timeline = Timeline.build(day, meetings, timed, zone)
        val workEnd = working.maxOf { it.end }
        val taken =
            timeline.items
                .map { item ->
                    if (item.meeting != null) {
                        DaySpan(item.start, maxOf(item.end, minOf(item.end + settings.buffer, workEnd)))
                    } else {
                        DaySpan(item.start, item.end)
                    }
                }.toMutableList()
        now
            ?.let { Instant.ofEpochMilli(it).atZone(zone) }
            ?.takeIf { it.toLocalDate() == day }
            ?.let { at ->
                val minute = at.hour * HOUR + at.minute
                taken += DaySpan(0, (minute + settings.step - 1) / settings.step * settings.step)
            }

        val planned = mutableListOf<PlannedTask>()
        val unfit = mutableListOf<WorkTask>()
        order.forEach { i ->
            val task = items.tasks[i]
            val area = areas.areaOf(task.path)
            val allowed = area?.takeIf { it.hours.isNotEmpty() }?.hoursOn(day) ?: working
            val length = lengths[task.key] ?: settings.length
            val start =
                (0 until DAY step settings.step).firstOrNull { start ->
                    val end = start + length
                    end < DAY &&
                        allowed.any { it.start <= start && end <= it.end } &&
                        taken.none { it.start < end && start < it.end }
                }
            if (start == null) {
                unfit += task
            } else {
                taken += DaySpan(start, start + length)
                planned += PlannedTask(task, area, start, start + length)
            }
        }
        return DayPlan(planned.sortedBy { it.start }, unfit)
    }

    private fun dayOrNull(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
}

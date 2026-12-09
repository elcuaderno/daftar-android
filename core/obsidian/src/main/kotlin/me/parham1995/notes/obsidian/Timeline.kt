package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.DaySpan
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.TaskTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A task as the timeline needs it: the key it is handed back by, its text as
 * the task lists show it, its day (its due date, else its scheduled date, as
 * Today groups tasks) and whether its status's type is open.
 */
data class TimelineTask(
    val key: Long,
    val text: String,
    /** `2026-11-14`, or null for an undated task. */
    val day: String?,
    val open: Boolean = true,
    /** Its note's path in the vault, which gives its area. */
    val path: String = "",
)

/** One box on the timeline: a meeting or a task. */
data class TimelineItem(
    /** Minutes from the day's midnight on the wall clock, cut to the day. */
    val start: Int,
    val end: Int,
    /** What the box says: the meeting's title, or the task's text without its time. */
    val title: String,
    /** The meeting, or null for a task. */
    val meeting: WeekMeeting? = null,
    /** The task, or null for a meeting. */
    val task: TimelineTask? = null,
    /** The column it is drawn in, from 0. */
    val lane: Int = 0,
    /** How many columns its cluster uses. */
    val lanes: Int = 1,
    /** Ended by now. */
    val past: Boolean = false,
    /** Started by now and not yet ended. */
    val current: Boolean = false,
    /** A meeting's area (`day-planning.md` §1.2), or a task's note's; null is No area. */
    val area: Area? = null,
    /** A meeting of another area than the focus, drawn as past items are (`day-planning.md` §1.3). */
    val dimmed: Boolean = false,
)

/** A stretch of the working day that nothing takes, in minutes from midnight. */
data class FreeTime(
    val start: Int,
    val end: Int,
) {
    val minutes: Int get() = end - start
}

/** One day on one axis of hours: `today-timeline.md` §2–§4. */
data class DayTimeline(
    val date: LocalDate,
    /** By start, then the longer first, then meetings before tasks. */
    val items: List<TimelineItem>,
    /** The day's own all-day events, in their order in the note. */
    val allDay: List<WeekMeeting>,
    /** The first and last minute of the axis, each on the hour. */
    val axisStart: Int,
    val axisEnd: Int,
    val free: List<FreeTime>,
    /** The minute of the wall clock when the day is today; null on another day. */
    val now: Int?,
    /** The day's working day (`day-planning.md` §2.2); empty when it has none. */
    val working: List<DaySpan> = emptyList(),
)

/**
 * The day's meetings and timed tasks on one axis of hours, with the free
 * time between them and a line at now -- `today-timeline.md` in daftar-linux's
 * `docs/specs/`, shared with Daftar for Linux and the Mac.
 */
object Timeline {
    private const val DAY = 1440
    private const val HOUR = 60

    /** A gap shorter than this is not free time, as in the week notes. */
    const val MIN_FREE = 15

    /**
     * The timeline of [date] in [zone].
     *
     * [meetings] may come from any days: the ones dated [date] and the day
     * before are read, the rest left out. [now] is epoch millis, or null for
     * no clock at all.
     *
     * [areas] give each meeting and each task its area (`day-planning.md`
     * §1.2) and the working day its hours (§2.2), [hours] being the working
     * day when no area has hours. With a [focus], the free time is counted
     * in that area's hours when it has any, and the meetings of other areas
     * are dimmed.
     */
    fun build(
        date: LocalDate,
        meetings: List<WeekMeeting>,
        tasks: List<TimelineTask>,
        zone: ZoneId,
        now: Long? = null,
        hours: WorkingHours = WorkingHours(),
        areas: AreaMap = AreaMap(emptyList()),
        focus: Focus? = null,
    ): DayTimeline {
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd =
            date
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
                .toEpochMilli()
        val listed = meetings.filter { it.date == date || it.date == date.minusDays(1) }

        val timed =
            listed.mapNotNull { meeting ->
                val start = meeting.start ?: return@mapNotNull null
                val end = meeting.end ?: return@mapNotNull null
                if (end <= dayStart || start >= dayEnd) return@mapNotNull null
                val from = if (start <= dayStart) 0 else minuteOf(start, zone)
                val until = if (end >= dayEnd) DAY else minuteOf(end, zone)
                if (until <= from) return@mapNotNull null
                val area = MeetingAreas.areaOf(meeting, areas.areas)
                TimelineItem(from, until, meeting.title, meeting = meeting, area = area, dimmed = !shows(focus, area))
            }
        val day = date.toString()
        val planned =
            tasks
                .filter { it.open && it.day == day }
                .mapNotNull { task ->
                    TaskTime.parse(task.text)?.let {
                        TimelineItem(it.start, it.end, it.text, task = task, area = areas.areaOf(task.path))
                    }
                }

        val ordered =
            (timed + planned)
                .withIndex()
                .sortedWith(
                    compareBy<IndexedValue<TimelineItem>> { it.value.start }
                        .thenByDescending { it.value.end - it.value.start }
                        .thenBy { if (it.value.meeting != null) 0 else 1 }
                        .thenBy { it.index },
                ).map { it.value }

        val minute =
            now?.takeIf { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == date }?.let { minuteOf(it, zone) }
        val items =
            lanes(ordered).map { item ->
                if (minute == null) {
                    item
                } else {
                    item.copy(past = item.end <= minute, current = item.start <= minute && minute < item.end)
                }
            }

        val working = WorkingDay.of(date, areas.areas, hours)
        // A day with no working day is drawn over the default range all the same.
        val drawn = working.ifEmpty { listOf(WorkingDay.span(WorkingHours())) }
        val workStart = drawn.minOf { it.start }
        val workEnd = drawn.maxOf { it.end }
        val earliest = listOfNotNull(workStart, items.minOfOrNull { it.start }, minute).min()
        val latest = listOfNotNull(workEnd, items.maxOfOrNull { it.end }, minute).max()

        return DayTimeline(
            date = date,
            items = items,
            allDay = listed.filter { it.allDay && it.date == date },
            axisStart = (earliest / HOUR * HOUR).coerceIn(0, DAY),
            axisEnd = ((latest + HOUR - 1) / HOUR * HOUR).coerceIn(0, DAY),
            free = WorkingDay.forFocus(date, areas.areas, focus, hours).flatMap { free(items, it.start, it.end) },
            now = minute,
            working = working,
        )
    }

    /**
     * Whether [focus] shows a meeting of [area] (`day-planning.md` §1.3):
     * every one with no focus; with an area, its own and those with No area;
     * with No area, those alone.
     */
    fun shows(
        focus: Focus?,
        area: Area?,
    ): Boolean =
        when (focus) {
            null -> true
            Focus.NoArea -> area == null
            is Focus.On -> area == null || area.id == focus.id
        }

    /** A length as the free time is labelled: `45m`, `2h`, `1h 30m`. */
    fun duration(minutes: Int): String {
        val h = minutes / HOUR
        val m = minutes % HOUR
        return when {
            h == 0 -> "${m}m"
            m == 0 -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    /** The minute of the wall clock at [millis], from that day's midnight. */
    private fun minuteOf(
        millis: Long,
        zone: ZoneId,
    ): Int {
        val time = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
        return time.hour * HOUR + time.minute
    }

    /**
     * Side by side where they share time: a cluster is a run in which each
     * starts before the latest end so far, and each item takes the first lane
     * free by its start.
     */
    private fun lanes(ordered: List<TimelineItem>): List<TimelineItem> {
        val out = mutableListOf<TimelineItem>()
        val cluster = mutableListOf<TimelineItem>()
        val laneEnds = mutableListOf<Int>()
        var clusterEnd = Int.MIN_VALUE

        fun close() {
            cluster.forEach { out += it.copy(lanes = laneEnds.size) }
            cluster.clear()
            laneEnds.clear()
        }

        for (item in ordered) {
            if (cluster.isNotEmpty() && item.start >= clusterEnd) close()
            val lane = laneEnds.indexOfFirst { it <= item.start }.takeIf { it >= 0 } ?: laneEnds.size
            if (lane == laneEnds.size) laneEnds += item.end else laneEnds[lane] = item.end
            cluster += item.copy(lane = lane)
            clusterEnd = if (cluster.size == 1) item.end else maxOf(clusterEnd, item.end)
        }
        close()
        return out
    }

    /** The working day's stretches of [MIN_FREE] minutes or more that no item takes. */
    private fun free(
        items: List<TimelineItem>,
        workStart: Int,
        workEnd: Int,
    ): List<FreeTime> {
        val taken =
            items
                .filter { it.start < workEnd && it.end > workStart }
                .map { maxOf(it.start, workStart) to minOf(it.end, workEnd) }
                .sortedBy { it.first }
        val gaps = mutableListOf<FreeTime>()
        var from = workStart
        for ((start, end) in taken) {
            if (start > from) gaps += FreeTime(from, start)
            from = maxOf(from, end)
        }
        if (workEnd > from) gaps += FreeTime(from, workEnd)
        return gaps.filter { it.minutes >= MIN_FREE }
    }
}

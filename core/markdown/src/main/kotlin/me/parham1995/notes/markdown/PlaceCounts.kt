package me.parham1995.notes.markdown

import java.time.LocalDate

/**
 * The count each place's row shows (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 3.2); 0 draws nothing. [areas] is each area's open
 * tasks by id, [Areas.NONE] for No area.
 */
data class PlaceCounts(
    val inbox: Int = 0,
    val today: Int = 0,
    val upcoming: Int = 0,
    val tasks: Int = 0,
    val waiting: Int = 0,
    val jobSearch: Int = 0,
    val areas: Map<String, Int> = emptyMap(),
) {
    companion object {
        /**
         * The counts on [today]. [focus] narrows Today, Upcoming, Tasks and
         * Waiting to its area; Inbox, Job Search and the area rows do not
         * change. [inbox] is the inbox note's text, null when there is none.
         */
        fun of(
            items: WorkItems,
            map: AreaMap,
            today: LocalDate,
            focus: Focus? = null,
            inbox: String? = null,
            jobs: JobSearch? = null,
        ): PlaceCounts {
            val tasks = items.tasks

            fun shown(i: Int) = map.shows(focus, tasks[i].path)
            val open = tasks.indices.filter { items.isListed(it) && items.status(it).type != StatusType.NON_TASK }
            val byArea = open.groupingBy { map.idOf(tasks[it].path) }.eachCount()
            return PlaceCounts(
                inbox = inbox?.let { Inbox.items(it).size } ?: 0,
                today = open.count { shown(it) && TodayCount.counts(tasks[it].due, tasks[it].scheduled, today) },
                upcoming = items.upcoming(today).sumOf { day -> day.tasks.count(::shown) },
                tasks = items.ready(today).sumOf { group -> group.tasks.count(::shown) },
                waiting = items.waiting().sumOf { group -> group.tasks.count(::shown) },
                jobSearch = jobs?.going ?: 0,
                areas =
                    if (map.isEmpty) {
                        emptyMap()
                    } else {
                        map.areas.associate { it.id to (byArea[it.id] ?: 0) } +
                            (Areas.NONE to (byArea[Areas.NONE] ?: 0))
                    },
            )
        }
    }
}

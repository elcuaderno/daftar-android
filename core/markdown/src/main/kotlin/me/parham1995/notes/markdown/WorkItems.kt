package me.parham1995.notes.markdown

import java.time.LocalDate
import java.util.Locale

/**
 * One task as the work items read it: where it is, what its status is, and
 * the fields that tie it to others (`work-items.md` in daftar-linux's
 * `docs/specs/`, which Daftar for Linux and the Mac follow too).
 */
data class WorkTask(
    /** The note's path inside its vault. */
    val path: String,
    /** The zero-based line it is written on. */
    val line: Int,
    val text: String,
    val status: Char,
    /** The heading above it. */
    val section: String = "",
    /** Its `🆔`, when that is an ID. */
    val id: String? = null,
    /** The IDs of its `⛔`. */
    val dependsOn: List<String> = emptyList(),
    /** Its `[waiting:: …]`. */
    val waiting: String? = null,
    /** Its `[epic:: …]`, as written. */
    val epic: String? = null,
    /** The line of the task it is a sub-task of, or null. */
    val parentLine: Int? = null,
    /**
     * The link targets of the headings above it, nearest first, up through
     * the heading chain, of those whose text is one wikilink and nothing else.
     */
    val headingLinks: List<String> = emptyList(),
    val start: String? = null,
    val scheduled: String? = null,
    val due: String? = null,
    val priority: String? = null,
    /** Its `[reason:: …]`, which [text] is without; null for none. */
    val reason: String? = null,
    /** The caller's own key for the row, handed back as it was. */
    val key: Long = 0,
) {
    companion object {
        /** A task of the note at [path] as the parser read it. */
        fun of(
            path: String,
            task: ParsedTask,
            key: Long = 0,
        ): WorkTask =
            WorkTask(
                path = path,
                line = task.line,
                text = task.text,
                status = task.status,
                section = task.section,
                id = task.id,
                dependsOn = task.dependsOn,
                waiting = task.waiting,
                epic = task.epic,
                parentLine = task.parentLine,
                headingLinks = task.headingLinks,
                start = task.start,
                scheduled = task.scheduled,
                due = task.due,
                priority = task.priority,
                reason = task.reason,
                key = key,
            )
    }
}

/** One day of the Upcoming page: the day, and its tasks as indexes into [WorkItems.tasks], in order. */
data class UpcomingDay(
    val day: LocalDate,
    val tasks: List<Int>,
)

/** A note that may be an epic: its `type`, `status`, `target` and `id` properties as written. */
data class WorkNote(
    val path: String,
    /** The note's name. */
    val name: String,
    val type: String? = null,
    val status: String? = null,
    val target: String? = null,
    val id: String? = null,
    val aliases: List<String> = emptyList(),
)

/** An epic's tasks, counted (`work-items.md`, section 5.3). */
data class Progress(
    val done: Int = 0,
    val canceled: Int = 0,
    val open: Int = 0,
    val blocked: Int = 0,
    val waiting: Int = 0,
) {
    /** Done and open: the cancelled ones are out of it. */
    val total: Int get() = done + open

    /** Done of the total; null, not 0, when the total is 0. */
    val ratio: Float? get() = if (total > 0) done.toFloat() / total else null
}

/** An epic on the board, with its progress. */
data class EpicCard(
    val epic: Epic,
    val progress: Progress,
) {
    /** Its panel's parts in the reader, after "Epic": a part that is 0 or absent left out. */
    val summary: EpicSummary
        get() =
            EpicSummary(
                status = epic.status,
                done = progress.done,
                total = progress.total,
                blocked = progress.blocked,
                waiting = progress.waiting,
                target = epic.target,
            )
}

/**
 * `Epic · active · 2/5 done · 1 blocked · 1 waiting · target 2026-12-20`, as
 * parts, so the app can say each in the phone's language, a part that is 0
 * or absent left out.
 */
data class EpicSummary(
    val status: String,
    val done: Int,
    val total: Int,
    val blocked: Int,
    val waiting: Int,
    val target: LocalDate?,
)

data class EpicColumn(
    val status: String,
    val cards: List<EpicCard>,
)

/** The Epics board: a column for each open status in the settings' order, and the closed ones apart. */
data class EpicBoard(
    val columns: List<EpicColumn>,
    val closed: List<EpicColumn>,
)

/** The Ready list's tasks of one heading of one note, as indexes into [WorkItems.tasks]. */
data class ReadyGroup(
    val path: String,
    val heading: String,
    val tasks: List<Int>,
)

/** The Waiting list's tasks that wait on one person, team or company. */
data class WaitingGroup(
    /** The `waiting` value as shown; null is the group of those that name no one, "Someone". */
    val who: String?,
    val tasks: List<Int>,
)

/** What a blocked task's row says of what holds it: the first open blocker, cut, and how many more. */
data class BlockedMark(
    /** Index into [WorkItems.tasks] of the first open blocker. */
    val blocker: Int,
    /** Its text, cut at 40 characters with `…`. */
    val text: String,
    /** The other open blockers. */
    val more: Int,
)

/**
 * The vault's tasks with what they mean together: the epics and the tasks
 * that belong to each, the `⛔` dependencies that make one blocked and
 * another blocking, who each waits for, and the Ready and Waiting lists.
 * Worked out once from the vault's index, so a view and a query read the
 * same answer.
 *
 * [resolve] finds the path a wikilink's target goes to from the note at a
 * path, as every wikilink resolves.
 *
 * [shopping] is the shopping list's note, whose tasks are in none of the
 * lists and none of their counts (`shopping-list.md`, section 1). They are
 * still tasks: an ID, a `⛔` and an epic's progress read them.
 */
class WorkItems(
    tasks: List<WorkTask>,
    notes: List<WorkNote>,
    val statuses: TaskStatuses = TaskStatuses.DEFAULT,
    val settings: WorkSettings = WorkSettings(),
    private val resolve: (target: String, from: String) -> String? = { _, _ -> null },
    val shopping: String? = null,
) {
    /** Every task, in the vault's order: by path, then line. */
    val tasks: List<WorkTask> = tasks.sortedWith(compareBy<WorkTask> { it.path }.thenBy { it.line })

    /** The epics, by path. */
    val epics: Map<String, Epic> =
        notes
            .filter { Epics.isEpic(it.type) }
            .sortedBy { it.path }
            .associate { it.path to Epics.of(it.path, it.name, it.status, it.target, it.id, settings) }

    private val aliases: Map<String, List<String>> = notes.associate { it.path to it.aliases }

    private val at: Map<Pair<String, Int>, Int> = this.tasks.withIndex().associate { (i, t) -> (t.path to t.line) to i }

    private val byKey: Map<Long, Int> = this.tasks.withIndex().associate { (i, t) -> t.key to i }

    private val byId: Map<String, List<Int>> =
        this.tasks
            .withIndex()
            .filter { it.value.id != null }
            .groupBy({ it.value.id!! }, { it.index })

    private val parent: List<Int?> = this.tasks.map { task -> task.parentLine?.let { at[task.path to it] } }

    /** The epic each task's own `[epic:: …]` names, when it has one and that is an epic note. */
    private val fieldEpic: List<String?> = this.tasks.map { task -> task.epic?.let { epicNamed(it, task.path) } }

    private val epicOf: List<String?> =
        MutableList<String?>(this.tasks.size) { null }.also { out ->
            this.tasks.forEachIndexed { i, task ->
                out[i] = fieldEpic[i]
                    ?: parent[i]?.let { out[it] }
                    ?: task.headingLinks.firstNotNullOfOrNull { link ->
                        resolve(linkTarget(link), task.path)?.takeIf { it in epics }
                    }
                    ?: task.path.takeIf { it in epics }
            }
        }

    /** The IDs some open task waits on. */
    private val awaited: Set<String> =
        this.tasks.indices
            .filter { isOpen(it) }
            .flatMap { this.tasks[it].dependsOn }
            .toSet()

    fun status(i: Int): TaskStatus = statuses.of(tasks[i].status)

    fun isOpen(i: Int): Boolean = status(i).isOpen

    /** Whether [i] is an item of the shopping list. */
    fun isShopping(i: Int): Boolean = shopping != null && tasks[i].path == shopping

    /** Whether [i] is open and one of those the task lists are made from. */
    fun isListed(i: Int): Boolean = isOpen(i) && !isShopping(i)

    /** The task on [line] of [path]. */
    fun find(
        path: String,
        line: Int,
    ): Int? = at[path to line]

    /** The task the caller keyed [key] ([WorkTask.key]). */
    fun indexOf(key: Long): Int? = byKey[key]

    /** The tasks whose `🆔` is [id]. */
    fun withId(id: String): List<Int> = byId[id].orEmpty()

    /** The open tasks [i] waits on, in the vault's order; none when it is closed. */
    fun blockers(i: Int): List<Int> {
        if (!isOpen(i)) return emptyList()
        return tasks[i]
            .dependsOn
            .flatMap { withId(it) }
            .filter { isOpen(it) }
            .distinct()
            .sorted()
    }

    /** Open, and waiting on an open task. */
    fun isBlocked(i: Int): Boolean = blockers(i).isNotEmpty()

    /** Open, and an open task waits on it. */
    fun isBlocking(i: Int): Boolean = isOpen(i) && tasks[i].id?.let { it in awaited } == true

    /** What [i]'s row says of what holds it, or null when nothing does (`work-items.md`, section 4.1). */
    fun blockedMark(i: Int): BlockedMark? {
        val blockers = blockers(i)
        val first = blockers.firstOrNull() ?: return null
        return BlockedMark(first, cut(tasks[first].text), blockers.size - 1)
    }

    /** The epic [i] belongs to. */
    fun epic(i: Int): Epic? = epicOf[i]?.let { epics[it] }

    /** The task [i] is a sub-task of. */
    fun parent(i: Int): Int? = parent[i]

    /**
     * Each epic's tasks, by its path, worked out once: the board counts
     * every epic's, and a filter over every task for each epic is epics
     * times tasks.
     */
    private val tasksOfEpic: Map<String, List<Int>> by lazy {
        tasks.indices.filter { epicOf[it] != null }.groupBy { epicOf[it]!! }
    }

    /** The tasks of the epic at [path], in the vault's order. */
    fun epicTasks(path: String): List<Int> = tasksOfEpic[path].orEmpty()

    /** The epic at [path]'s tasks, counted. */
    fun progress(path: String): Progress {
        var done = 0
        var canceled = 0
        var open = 0
        var blocked = 0
        var waiting = 0
        epicTasks(path).forEach { i ->
            val status = status(i)
            when {
                status.category == TaskCategory.COMPLETED -> done++
                status.category == TaskCategory.CANCELED -> canceled++
                status.isOpen -> {
                    open++
                    if (isBlocked(i)) blocked++
                    if (status.type == StatusType.ON_HOLD) waiting++
                }
            }
        }
        return Progress(done, canceled, open, blocked, waiting)
    }

    /** The epic at [path] as a card, or null when it is no epic. */
    fun card(path: String): EpicCard? = epics[path]?.let { EpicCard(it, progress(it.path)) }

    /**
     * The epics as a board: a column for each status in the settings'
     * order, the closed ones apart. In a column the soonest target first,
     * those with none after, then by name as Finder orders names (`Phase 9`
     * before `Phase 10`), then by path.
     */
    fun board(): EpicBoard {
        val order =
            compareBy<EpicCard>({ it.epic.target == null }, { it.epic.target })
                .thenBy(Sections.NATURAL) { it.epic.name }
                .thenBy { it.epic.path }
        val columns =
            settings.epicStatuses.map { status ->
                EpicColumn(
                    status,
                    epics.values
                        .filter { it.status == status }
                        .map { EpicCard(it, progress(it.path)) }
                        .sortedWith(order),
                )
            }
        return EpicBoard(
            columns = columns.filterNot { settings.closes(it.status) },
            closed = columns.filter { settings.closes(it.status) },
        )
    }

    /**
     * The tasks to do now: open, not on hold, not blocked, and with no start
     * or scheduled day after [today] (`work-items.md`, section 6). By note,
     * then heading in the order they come in it; in a heading by due day
     * (none last), priority, then line.
     */
    fun ready(today: LocalDate): List<ReadyGroup> {
        fun due(day: String?) =
            day?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }?.isAfter(today) != true
        val picked =
            tasks.indices.filter { i ->
                val task = tasks[i]
                isListed(i) &&
                    status(i).type != StatusType.ON_HOLD &&
                    !isBlocked(i) &&
                    due(task.start) &&
                    due(task.scheduled)
            }
        val groups =
            picked
                .groupBy { tasks[it].path to tasks[it].section }
                .map { (key, members) ->
                    ReadyGroup(
                        key.first,
                        key.second,
                        members.sortedWith(
                            compareBy<Int>({ tasks[it].due ?: NO_DAY }, { TaskBoard.rank(tasks[it].priority) })
                                .thenBy { tasks[it].line },
                        ),
                    )
                }
        return groups.sortedWith(compareBy<ReadyGroup> { it.path }.thenBy { g -> g.tasks.minOf { tasks[it].line } })
    }

    /**
     * What comes in the next seven days (`redesign.md` in daftar-linux's
     * `docs/specs/`, section 5): the open tasks whose day -- the `📅`, else
     * the `⏳` -- is from tomorrow to the seventh day after [today], both
     * included. One group a day that has a task, in date order; in a day,
     * the tasks due that day before those only scheduled for it, then
     * priority, then the note's path, then the line. A repeating task is
     * only the occurrence written in its note.
     */
    fun upcoming(today: LocalDate): List<UpcomingDay> {
        val last = today.plusDays(AHEAD_DAYS)
        val byDay =
            tasks.indices
                .filter(::isListed)
                .mapNotNull { i -> dayOf(tasks[i])?.takeIf { it.isAfter(today) && !it.isAfter(last) }?.let { it to i } }
                .groupBy({ it.first }, { it.second })
        return byDay.keys.sorted().map { day ->
            UpcomingDay(
                day,
                byDay.getValue(day).sortedWith(
                    compareBy<Int>({ tasks[it].due == null }, { TaskBoard.rank(tasks[it].priority) })
                        .thenBy { tasks[it].path }
                        .thenBy { tasks[it].line },
                ),
            )
        }
    }

    /**
     * The earliest day after [today] that an open task not on hold starts or
     * is scheduled on (`🛫` or `⏳`): what an empty Ready list says comes next.
     */
    fun nextStart(today: LocalDate): LocalDate? =
        tasks.indices
            .filter { isListed(it) && status(it).type != StatusType.ON_HOLD }
            .flatMap { listOfNotNull(tasks[it].start, tasks[it].scheduled) }
            .mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }
            .filter { it.isAfter(today) }
            .minOrNull()

    /**
     * The tasks waiting on someone: open, and on hold or with a `waiting`
     * field (`work-items.md`, section 6). By who, in any case, a wikilink by
     * its text, with those that name no one last; in a group the oldest `⏳`
     * first, then by place.
     */
    fun waiting(): List<WaitingGroup> {
        val waiting =
            tasks.indices.filter { i ->
                isListed(i) && (status(i).type == StatusType.ON_HOLD || tasks[i].waiting != null)
            }
        val byWho = waiting.groupBy { tasks[it].waiting?.let(::waitingName)?.lowercase(Locale.ROOT) }
        return byWho.entries
            .sortedWith(compareBy({ it.key == null }, { it.key }))
            .map { (_, members) ->
                WaitingGroup(
                    tasks[members.first()].waiting?.let(::waitingName),
                    members.sortedWith(compareBy<Int> { tasks[it].scheduled ?: NO_DAY }.thenBy { it }),
                )
            }
    }

    /** [i] as a query sees it, over [base]: its ID, what it waits on, who, its epic, and whether it blocks or is blocked. */
    fun queryTask(
        i: Int,
        base: QueryTask,
    ): QueryTask =
        base.copy(
            id = tasks[i].id,
            dependsOn = tasks[i].dependsOn,
            blocked = isBlocked(i),
            blocking = isBlocking(i),
            waiting = tasks[i].waiting,
            epic = epic(i)?.name,
        )

    /**
     * The epic an `[epic:: …]` value in the note at [source] names: the note
     * its first wikilink goes to, else the epic whose name or alias it is;
     * null when that is no epic.
     */
    private fun epicNamed(
        field: String,
        source: String,
    ): String? {
        FIRST_LINK.find(field)?.let { link ->
            return resolve(linkTarget(link.groupValues[1]), source)?.takeIf { it in epics }
        }
        val name = field.trim().lowercase(Locale.ROOT)
        return epics.values.firstOrNull { it.name.lowercase(Locale.ROOT) == name }?.path
            ?: epics.values
                .firstOrNull { epic -> aliases[epic.path].orEmpty().any { it.trim().lowercase(Locale.ROOT) == name } }
                ?.path
    }

    companion object {
        /** How much of a blocker's text a blocked task's row shows. */
        const val BLOCKER_CHARS = 40

        private const val NO_DAY = "9999"

        /** How far [upcoming] looks: the seven days after today. */
        const val AHEAD_DAYS = 7L

        /** A task's day, as the due lists read it: its `📅`, else its `⏳`; null when neither is a date. */
        fun dayOf(task: WorkTask): LocalDate? =
            (task.due ?: task.scheduled)?.let { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }

        private val FIRST_LINK = Regex("""\[\[([^\[\]]+)]]""")
        private val ONE_LINK = Regex("""^\[\[([^\[\]]+)]]$""")

        /** A wikilink's inside, `Note#Heading|alias`, as its target: `Note`. */
        fun linkTarget(inside: String): String = inside.substringBefore('|').substringBefore('#').trim()

        /** [text] cut at [BLOCKER_CHARS] characters, with `…` when it was longer. */
        fun cut(text: String): String {
            val points = text.codePointCount(0, text.length)
            if (points <= BLOCKER_CHARS) return text
            return text.substring(0, text.offsetByCodePoints(0, BLOCKER_CHARS)) + "…"
        }

        /**
         * Whom a `waiting` value names, as shown: a value that is one
         * wikilink by its text (its alias, else its target's name), else the
         * value as written, trimmed.
         */
        fun waitingName(value: String): String {
            val link = ONE_LINK.find(value.trim()) ?: return value.trim()
            val inside = link.groupValues[1]
            return inside.substringAfter('|', "").trim().ifEmpty {
                linkTarget(inside).substringAfterLast('/').removeSuffix(".md")
            }
        }

        /**
         * The link target of a heading's text when that text, trimmed, is
         * one wikilink and nothing else (`## [[Pathinnova]]`); null otherwise.
         */
        fun headingLink(text: String): String? =
            ONE_LINK
                .find(text.trim())
                ?.groupValues
                ?.get(1)
                ?.let(::linkTarget)

        /**
         * A new ID for a task in a note whose `prefix` property is [prefix]
         * ([TaskIds.draw]), drawn again while [taken] says a task has it.
         */
        fun newId(
            prefix: String?,
            taken: (String) -> Boolean,
            random: (Int) -> Int,
        ): String = TaskIds.draw(TaskIds.prefix(prefix), taken, random)
    }
}

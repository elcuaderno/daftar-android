package me.parham1995.notes.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.TaskAt
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.calendar.TodayCalendarSource
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.tasks.TaskSource
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.feature.tasks.describeMove
import me.parham1995.notes.feature.tasks.taskSources
import me.parham1995.notes.markdown.DoTodayKind
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.NextJobEvent
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.TodayFacts
import me.parham1995.notes.markdown.TodayLists
import me.parham1995.notes.markdown.TodayPage
import me.parham1995.notes.markdown.TodaySection
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.obsidian.DayPlan
import me.parham1995.notes.obsidian.DayPlanner
import me.parham1995.notes.obsidian.PlannedTask
import me.parham1995.notes.obsidian.WorkingDay
import me.parham1995.notes.ui.NewTask
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.UiText
import me.parham1995.notes.ui.addTask
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

/** A row of Do today: the task and why it is there, with how many days late an overdue one is. */
data class DoTodayItem(
    val row: TaskRow,
    val kind: DoTodayKind,
    val late: Int = 0,
)

/** A group of Waiting on Today: whom it waits for (null for Someone) and its rows. */
data class WaitingItems(
    val who: String?,
    val rows: List<TaskRow>,
)

/** Another vault that has open tasks, for offering to switch to it when this one has nothing due. */
data class OtherVault(
    val id: Long,
    val label: String,
    val count: Int,
)

data class TodayUiState(
    val loading: Boolean = true,
    val sections: List<TodaySection> = emptyList(),
    val doToday: List<DoTodayItem> = emptyList(),
    val slipped: List<TaskRow> = emptyList(),
    val waiting: List<WaitingItems> = emptyList(),
    val lists: TodayLists = TodayLists(),
    /** The next open task with a day after today, and that day, for an empty Do today. */
    val nextDated: Pair<String, LocalDate>? = null,
    val job: NextJobEvent? = null,
    val places: VaultPlaces = VaultPlaces(),
    val canWrite: Boolean = false,
    val statuses: TaskStatuses = TaskStatuses.DEFAULT,
    val marks: Map<Long, TaskMarks> = emptyMap(),
    val said: Said? = null,
    /** Vaults that do have open tasks, when this one has nothing to do today. */
    val elsewhere: List<OtherVault> = emptyList(),
    /** Plan day is offered: the day has a working day and a task to plan (`day-planning.md` §3.6). */
    val canPlan: Boolean = false,
    /** The files a new task may go in, and the sections of each. */
    val sources: List<TaskSource> = emptyList(),
    val sectionsByPath: Map<String, List<String>> = emptyMap(),
) {
    /** A new task is offered: the vault can be written and has a task file. */
    val canAdd: Boolean get() = canWrite && sources.isNotEmpty()
}

/**
 * Plan day's preview (`day-planning.md` §3.5): the [plan] of [day], the
 * lengths the person set by task key, the tasks left out by key, the next
 * working day a task that does not fit is postponed to, and the rows of those
 * tasks to postpone them by.
 */
data class PlanPreview(
    val day: LocalDate,
    val plan: DayPlan,
    val lengths: Map<Long, Int> = emptyMap(),
    val skipped: Set<Long> = emptySet(),
    val next: LocalDate = day.plusDays(1),
    val unfitRows: Map<Long, TaskRow> = emptyMap(),
) {
    /** The planned tasks Apply writes. */
    val chosen: List<PlannedTask> get() = plan.planned.filter { it.task.key !in skipped }
}

/**
 * Today (`redesign.md` in daftar-linux's `docs/specs/`, section 7): the day's
 * meetings, Do today, the job search's next event and the slipped and
 * waiting tasks, narrowed by the focus. Home's Today card reads the same.
 */
@HiltViewModel
class TodayViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val placesRepository: PlacesRepository,
        private val workRepository: WorkRepository,
        todayCalendar: TodayCalendarSource,
    ) : ViewModel() {
        val calendar: StateFlow<TodayCalendar> =
            todayCalendar
                .observe(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), TodayCalendar())

        private val said = MutableStateFlow<Said?>(null)

        /** How many edits the snackbar's Undo takes back: a plan's or a postponing's is several. */
        private var undoCount = 1

        private val planning = MutableStateFlow<PlanPreview?>(null)

        /** Plan day's preview while its sheet is open. */
        val plan: StateFlow<PlanPreview?> = planning

        val state: StateFlow<TodayUiState> =
            combine(
                workRepository.work(repository.activeVaultId),
                placesRepository.places(repository.activeVaultId),
                calendar,
                writes.writable,
                said,
            ) { work, places, calendar, writable, said ->
                build(work, places, calendar, LocalDate.now(), work.vaultId in writable).copy(said = said)
            }.let { base ->
                combine(
                    base,
                    repository.vaults(),
                    repository.openTaskCounts(),
                    repository.openTasks(),
                ) { ui, vaults, counts, open ->
                    ui.copy(
                        sources = taskSources(open.groupingBy { it.notePath }.eachCount()),
                        sectionsByPath =
                            open.groupBy({ it.notePath }, { it.section }).mapValues { (_, sections) ->
                                sections.filter { it.isNotBlank() }.distinct()
                            },
                        elsewhere =
                            vaults
                                .filter { it.id != ui.places.vaultId }
                                .mapNotNull { vault ->
                                    counts[vault.id]?.takeIf { it > 0 }?.let { OtherVault(vault.id, vault.label, it) }
                                },
                    )
                }
            }.flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), TodayUiState())

        fun complete(row: TaskRow) =
            viewModelScope.launch { say(writes.undoable({ it.describe() }) { writes.completeTask(row) }) }

        fun reschedule(
            row: TaskRow,
            date: LocalDate,
        ) = viewModelScope.launch {
            say(writes.undoable({ it.describeMove(date.toString()) }) { writes.rescheduleTask(row, date.toString()) })
        }

        fun addTask(task: NewTask) =
            viewModelScope.launch {
                val vaultId = repository.activeVaultId.first()
                say(writes.undoable({ it.describe() }) { writes.addTask(vaultId, task) })
            }

        fun undo() =
            viewModelScope.launch {
                val vault = repository.activeVaultId.first()
                val times = undoCount
                undoCount = 1
                var last: Said? = null
                repeat(times) {
                    val undone = writes.undoSaid(vault) ?: return@repeat
                    // A failure is said rather than hidden by the next one.
                    if (last?.failure != true) last = undone
                }
                said.value = last
            }

        fun dismiss() {
            said.value = null
            undoCount = 1
        }

        /** Clear Time: takes the time off the start of [row]'s text (`day-planning.md` §3.7). */
        fun clearTime(row: TaskRow) =
            viewModelScope.launch { say(writes.undoable({ it.describe() }) { writes.clearTaskTime(row) }) }

        /** Opens Plan day's preview, planned with the default lengths. */
        fun openPlan() = viewModelScope.launch { planning.value = preview(emptyMap(), emptySet()) }

        /** Gives the task of [key] [minutes] and places the plan again from the top. */
        fun setPlanLength(
            key: Long,
            minutes: Int,
        ) = viewModelScope.launch {
            val shown = planning.value ?: return@launch
            planning.value = preview(shown.lengths + (key to minutes), shown.skipped)
        }

        /** Leaves the task of [key] out of Apply, or takes it in again; the plan stays where it is. */
        fun togglePlanned(key: Long) {
            planning.value =
                planning.value?.let { it.copy(skipped = if (key in it.skipped) it.skipped - key else it.skipped + key) }
        }

        fun closePlan() {
            planning.value = null
        }

        /**
         * Writes the chosen tasks' times, one write each through the guard of
         * a moved line (`day-planning.md` §3.5): a refused one is named, the
         * others are kept, and Undo takes back every one written.
         */
        fun applyPlan() =
            viewModelScope.launch {
                val shown = planning.value ?: return@launch
                planning.value = null
                val vault = repository.activeVaultId.first()
                var written = 0
                val refused = mutableListOf<String>()
                shown.chosen.forEach { planned ->
                    val task = planned.task
                    when (writes.setTaskTime(TaskAt(vault, task.path, task.line, task.text), planned.range)) {
                        is WriteResult.Refused -> refused += task.text
                        WriteResult.Unchanged -> Unit
                        else -> written++
                    }
                }
                undoCount = written.coerceAtLeast(1)
                said.value =
                    if (refused.isEmpty()) {
                        Said(UiText.Plural(R.plurals.plan_planned, written), undo = written > 0)
                    } else {
                        Said(
                            UiText.Resource(
                                R.string.plan_refused,
                                listOf(written, shown.chosen.size, refused.joinToString(", ")),
                            ),
                            undo = written > 0,
                            failure = true,
                        )
                    }
            }

        /** Postpones the tasks of [keys] that do not fit to the next working day, then plans again. */
        fun postpone(keys: List<Long>) =
            viewModelScope.launch {
                val shown = planning.value ?: return@launch
                val date = shown.next.toString()
                var moved = 0
                var last: Said? = null
                keys.mapNotNull(shown.unfitRows::get).forEach { row ->
                    val result = writes.undoable({ it.describeMove(date) }) { writes.rescheduleTask(row, date) }
                    if (!result.failure) moved++
                    last = result
                }
                undoCount = moved.coerceAtLeast(1)
                said.value = last
                planning.value = preview(shown.lengths, shown.skipped)
            }

        private fun say(what: Said) {
            undoCount = 1
            said.value = what
        }

        /** Plan day for today in the vault being read, narrowed by the focus as Do today is. */
        private suspend fun preview(
            lengths: Map<Long, Int>,
            skipped: Set<Long>,
        ): PlanPreview {
            val vault = repository.activeVaultId.first()
            val work = workRepository.work(vault)
            val places = placesRepository.places(flowOf(vault)).first()
            val today = calendar.value
            val day = LocalDate.now()
            val plan =
                DayPlanner.plan(
                    day = day,
                    items = work.items,
                    meetings = today.yesterday?.meetings.orEmpty() + today.today?.meetings.orEmpty(),
                    areas = places.areas,
                    zone = ZoneId.systemDefault(),
                    fallback = today.hours,
                    settings = places.plan,
                    now = System.currentTimeMillis(),
                    keep = { places.areas.shows(places.focus, it.path) },
                    lengths = lengths,
                )
            return PlanPreview(
                day = day,
                plan = plan,
                lengths = lengths,
                skipped = skipped intersect plan.planned.mapTo(mutableSetOf()) { it.task.key },
                next = WorkingDay.next(day, places.areas.areas, today.hours),
                unfitRows =
                    plan.unfit
                        .mapNotNull { task ->
                            work.rows[task.key]?.toTaskRow()?.let { task.key to it }
                        }.toMap(),
            )
        }

        /** Opens the note at [path] of the vault being read, through [open], when it is there. */
        fun openPath(
            path: String,
            open: (Long) -> Unit,
        ) = viewModelScope.launch {
            repository.resolve(repository.activeVaultId.first(), path)?.let { open(it.first) }
        }

        fun switchTo(vaultId: Long) {
            viewModelScope.launch { repository.setActiveVault(vaultId) }
        }

        fun setFocus(focus: Focus?) =
            viewModelScope.launch { placesRepository.setFocus(repository.activeVaultId.first(), focus) }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/** Today's page from the vault's work and places on [today]. */
internal fun build(
    work: VaultWork,
    places: VaultPlaces,
    calendar: TodayCalendar,
    today: LocalDate,
    canWrite: Boolean,
): TodayUiState {
    val items = work.items
    val lists = TodayLists.of(items, today) { places.areas.shows(places.focus, it.path) }

    fun row(i: Int): TaskRow? = work.row(i)?.toTaskRow()
    // The job search's part shows with no focus or with the area that has the job search (section 6.2).
    val jobsShown =
        places.focus == null || places.focus.let { it is Focus.On && places.areas.area(it.id)?.jobs == true }
    val applications = !places.jobs.isEmpty && jobsShown
    val sections =
        TodayPage.sections(
            TodayFacts(
                timeline = calendar.today?.meetings?.isNotEmpty() == true,
                calendar = calendar.live || calendar.today != null,
                lists = lists,
                applications = applications,
                upcoming = items.upcoming(today).isNotEmpty(),
                review = places.review != null,
            ),
            places.layout.today,
        )
    val shown = lists.doToday.map { it.task } + lists.slipped + lists.waiting.flatMap { it.tasks }
    val canPlan =
        canWrite &&
            WorkingDay.of(today, places.areas.areas, calendar.hours).isNotEmpty() &&
            DayPlanner.candidates(items, today) { places.areas.shows(places.focus, it.path) }.isNotEmpty()
    return TodayUiState(
        loading = false,
        sections = sections,
        doToday = lists.doToday.mapNotNull { item -> row(item.task)?.let { DoTodayItem(it, item.kind, item.late) } },
        slipped = lists.slipped.mapNotNull(::row),
        waiting = lists.waiting.map { group -> WaitingItems(group.who, group.tasks.mapNotNull(::row)) },
        lists = lists,
        nextDated = nextDated(items, today) { places.areas.shows(places.focus, it) },
        job = if (applications) places.jobs.next(ZonedDateTime.now()) else null,
        places = places,
        canWrite = canWrite,
        statuses = items.statuses,
        canPlan = canPlan,
        marks =
            shown
                .mapNotNull { i ->
                    work.rows[items.tasks[i].key]?.let { r -> work.marks(r.id)?.let { r.id to it } }
                }.toMap(),
    )
}

/** The open task of the focus with the earliest day after [today], and that day. */
private fun nextDated(
    items: WorkItems,
    today: LocalDate,
    keep: (String) -> Boolean,
): Pair<String, LocalDate>? =
    items.tasks.indices
        .filter { items.isListed(it) && keep(items.tasks[it].path) }
        .mapNotNull { i ->
            WorkItems.dayOf(items.tasks[i])?.takeIf { it.isAfter(today) }?.let {
                items.tasks[i].text to
                    it
            }
        }.minByOrNull { it.second }

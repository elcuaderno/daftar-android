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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.calendar.TodayCalendarSource
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.feature.tasks.describeMove
import me.parham1995.notes.markdown.DoTodayKind
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.NextJobEvent
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.TodayFacts
import me.parham1995.notes.markdown.TodayLists
import me.parham1995.notes.markdown.TodayPage
import me.parham1995.notes.markdown.TodaySection
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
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
)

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
        workRepository: WorkRepository,
        todayCalendar: TodayCalendarSource,
    ) : ViewModel() {
        val calendar: StateFlow<TodayCalendar> =
            todayCalendar
                .observe(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), TodayCalendar())

        private val said = MutableStateFlow<Said?>(null)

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
                combine(base, repository.vaults(), repository.openTaskCounts()) { ui, vaults, counts ->
                    ui.copy(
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
            viewModelScope.launch { said.value = writes.undoable({ it.describe() }) { writes.completeTask(row) } }

        fun reschedule(
            row: TaskRow,
            date: LocalDate,
        ) = viewModelScope.launch {
            said.value =
                writes.undoable({ it.describeMove(date.toString()) }) { writes.rescheduleTask(row, date.toString()) }
        }

        /** A slipped task's Move to Today: its `⏳` set to today (section 7.3). */
        fun moveToToday(row: TaskRow) = reschedule(row, LocalDate.now())

        fun undo() =
            viewModelScope.launch {
                said.value = writes.undoSaid(repository.activeVaultId.first())
            }

        fun dismiss() {
            said.value = null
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
        .filter { items.isOpen(it) && keep(items.tasks[it].path) }
        .mapNotNull { i ->
            WorkItems.dayOf(items.tasks[i])?.takeIf { it.isAfter(today) }?.let {
                items.tasks[i].text to
                    it
            }
        }.minByOrNull { it.second }

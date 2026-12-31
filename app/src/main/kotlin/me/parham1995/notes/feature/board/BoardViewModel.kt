package me.parham1995.notes.feature.board

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.data.ObsidianConfigStore
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.ShoppingNotes
import me.parham1995.notes.data.TaskAt
import me.parham1995.notes.data.TaskForm
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.database.QueryTaskRow
import me.parham1995.notes.feature.tasks.TaskSource
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.feature.tasks.describeMove
import me.parham1995.notes.feature.tasks.taskSources
import me.parham1995.notes.feature.work.TaskWorkController
import me.parham1995.notes.markdown.EditUndo
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.markdown.TaskState
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import javax.inject.Inject

data class BoardUiState(
    val columns: List<TaskBoard.Column<QueryTaskRow>> = emptyList(),
    val grouping: TaskBoard.Grouping = TaskBoard.Grouping.STATUS,
    /** Every done and cancelled task, not only the last two weeks'. */
    val allClosed: Boolean = false,
    /** Every file holding a task, for the filter, with its open count. */
    val sources: List<TaskSource> = emptyList(),
    val selectedPath: String? = null,
    /** Open tasks on the board as filtered. */
    val open: Int = 0,
    /** Whether this vault's credential can push, and an author is set. */
    val canWrite: Boolean = false,
    val loading: Boolean = true,
    /** What the last write has to say, with Undo where it can be taken back. */
    val said: Said? = null,
    /** The vault's areas and the focus, which narrows the board (`redesign.md`, section 6.2). */
    val places: VaultPlaces = VaultPlaces(),
    /** The vault's task statuses, from its Tasks plugin settings. */
    val statuses: TaskStatuses = TaskStatuses.DEFAULT,
    /** What each card shows beyond its text, by its task's id. */
    val marks: Map<Long, TaskMarks> = emptyMap(),
    /** The task whose form is open, and whether it opened on Blocked by. */
    val form: TaskForm? = null,
    val formBlocking: Boolean = false,
)

/**
 * What the board needs to know about a row, read off the index's columns; its
 * status is what [statuses] says the character means.
 */
internal fun QueryTaskRow.facts(statuses: TaskStatuses = TaskStatuses.DEFAULT): TaskBoard.Facts =
    TaskBoard.Facts(
        state = TaskState.entries.firstOrNull { it.name == state } ?: TaskState.UNCHECKED,
        status = statuses.of(symbol),
        reason = reason,
        path = notePath,
        title = noteTitle,
        line = line,
        day = actionableOn,
        priority = priority,
        done = done,
        cancelled = cancelled,
    )

/**
 * The active vault's tasks as a board. Every query is the active vault's;
 * every move goes through [VaultWriteRepository], and is offered only where
 * it can push and an author is set.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BoardViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val savedState: SavedStateHandle,
        config: ObsidianConfigStore,
        workRepository: WorkRepository,
        private val placesRepository: PlacesRepository,
        shopping: ShoppingNotes,
    ) : ViewModel() {
        private val work: StateFlow<VaultWork> =
            workRepository
                .work(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), VaultWork())

        /** What a card's form and menu write. */
        val taskWork =
            TaskWorkController(viewModelScope, writes, workRepository, { work.value }) {
                message.value = it
            }

        private val editing = MutableStateFlow<Pair<TaskAt, Boolean>?>(null)

        fun edit(
            row: QueryTaskRow,
            blocking: Boolean = false,
        ) {
            editing.value = TaskAt(row.vaultId, row.notePath, row.line, row.text) to blocking
        }

        fun closeForm() {
            editing.value = null
        }

        /** [row] put on hold with [status], waiting for [who] (`work-items.md`, section 4.3). */
        fun hold(
            row: QueryTaskRow,
            status: Char,
            who: String,
        ) = viewModelScope.launch {
            message.value =
                writes.undoable({ it.describe() }) { writes.setTaskStatus(row.toTaskRow(), status, waiting = who) }
        }

        private val places: StateFlow<VaultPlaces> =
            placesRepository
                .places(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.Eagerly, VaultPlaces())

        /** Sets the focus, or clears it with null. */
        fun setFocus(focus: Focus?) =
            viewModelScope.launch {
                placesRepository.setFocus(repository.activeVaultId.first(), focus)
                savedState[KEY_FILE] = null
            }

        private val statuses: StateFlow<TaskStatuses> =
            config
                .taskStatuses(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.Eagerly, TaskStatuses.DEFAULT)

        private val message = MutableStateFlow<Said?>(null)

        fun dismissMessage() {
            message.value = null
        }

        private val grouping: StateFlow<String> = savedState.getStateFlow(KEY_GROUPING, TaskBoard.Grouping.STATUS.name)
        private val allClosed: StateFlow<Boolean> = savedState.getStateFlow(KEY_ALL_CLOSED, false)
        private val selected: StateFlow<String?> = savedState.getStateFlow(KEY_FILE, null)

        fun groupBy(by: TaskBoard.Grouping) {
            savedState[KEY_GROUPING] = by.name
        }

        fun showAllClosed(all: Boolean) {
            savedState[KEY_ALL_CLOSED] = all
        }

        fun filterBy(notePath: String?) {
            savedState[KEY_FILE] = notePath
        }

        /** [row] moved to the column that writes [drop]. */
        fun move(
            row: QueryTaskRow,
            drop: TaskBoard.Drop,
            reason: String? = null,
        ) = viewModelScope.launch {
            val task = row.toTaskRow()
            message.value =
                when (drop) {
                    // A card already of the column's type keeps its own
                    // status: `[r]` on In Progress stays "In Review".
                    is TaskBoard.Drop.Status -> {
                        val status =
                            TaskBoard.statusFor(row.facts(statuses.value), drop, statuses.value) ?: return@launch
                        writes.undoable({ it.describe() }) { writes.setTaskStatus(task, status, reason) }
                    }
                    is TaskBoard.Drop.Day -> {
                        val date = drop.date
                        val what = EditUndo.What.Move(date)
                        if (date == null) {
                            writes.undoable(
                                { it.describe() },
                            ) { writes.rescheduleTask(task, null, undated = true, what = what) }
                        } else {
                            writes.undoable(
                                { it.describeMove(date) },
                            ) { writes.rescheduleTask(task, date, what = what) }
                        }
                    }
                }
        }

        /** The checkbox: an open task is ticked as it is everywhere, a closed one opened again. */
        fun toggle(row: QueryTaskRow) =
            viewModelScope.launch {
                val task = row.toTaskRow()
                message.value =
                    writes.undoable({ it.describe() }) {
                        if (row
                                .facts(
                                    statuses.value,
                                ).isOpen
                        ) {
                            writes.completeTask(task)
                        } else {
                            writes.setTaskStatus(task, ' ')
                        }
                    }
            }

        /** [row] set to [status] from the card's menu, with the reason a cancel asked for. */
        fun setStatus(
            row: QueryTaskRow,
            status: Char,
            reason: String?,
        ) = viewModelScope.launch {
            message.value = writes.undoable({ it.describe() }) { writes.setTaskStatus(row.toTaskRow(), status, reason) }
        }

        /** [row]'s reason written, changed, or cleared when blank. */
        fun setReason(
            row: QueryTaskRow,
            reason: String,
        ) = viewModelScope.launch {
            val result = writes.setTaskReason(row.toTaskRow(), reason)
            message.value = Said(result.describe(), failure = result is WriteResult.Refused)
        }

        /** Takes back the newest edit, the one the snackbar named. */
        fun undo() =
            viewModelScope.launch {
                message.value = writes.undoSaid(repository.activeVaultId.first())
            }

        /** The vault's tasks but its shopping list's (`shopping-list.md`, section 1). */
        private val listed: Flow<List<QueryTaskRow>> =
            repository.activeVaultId.flatMapLatest { id ->
                combine(repository.queryableTasks(id), shopping.of(flowOf(id))) { rows, note ->
                    rows.filter { it.notePath != note }
                }
            }

        val state: StateFlow<BoardUiState> =
            combine(
                combine(
                    listed,
                    places,
                ) { rows, places ->
                    rows.filter { places.areas.shows(places.focus, it.notePath) } to places
                },
                grouping,
                allClosed,
                selected,
                statuses,
            ) { (rows, places), by, all, chosen, known ->
                // Read here, not held: a board left open overnight moves on.
                val today = LocalDate.now()
                val grouped = TaskBoard.Grouping.entries.firstOrNull { it.name == by } ?: TaskBoard.Grouping.STATUS
                val openByPath =
                    rows.groupBy { it.notePath }.mapValues { (_, theirs) ->
                        theirs.count { it.facts(known).isOpen }
                    }
                val sources = taskSources(openByPath)
                val chosenPath = chosen?.takeIf { path -> sources.any { it.path == path } }
                val visible = chosenPath?.let { path -> rows.filter { it.notePath == path } } ?: rows
                val columns =
                    TaskBoard.columns(
                        visible,
                        grouped,
                        today,
                        closedWithin = if (all) null else TaskBoard.CLOSED_WITHIN,
                        statuses = known,
                    ) { it.facts(known) }
                BoardUiState(
                    columns = columns,
                    grouping = grouped,
                    allClosed = all,
                    sources = sources,
                    selectedPath = chosenPath,
                    open = visible.count { it.facts(known).isOpen },
                    loading = false,
                    statuses = known,
                    places = places,
                )
            }.let { base ->
                combine(base, writes.writable, repository.activeVaultId, message) { ui, writable, activeId, said ->
                    ui.copy(canWrite = activeId in writable, said = said)
                }
            }.let { base ->
                combine(base, work, editing) { ui, vault, open ->
                    ui.copy(
                        marks =
                            ui.columns
                                .flatMap { it.tasks }
                                .mapNotNull { row -> vault.marks(row.id)?.let { row.id to it } }
                                .toMap(),
                        form = open?.let { vault.form(it.first) },
                        formBlocking = open?.second == true,
                    )
                }
            }
                // Grouping a big vault's tasks into columns is work for a
                // worker thread, not for the frame that draws the board.
                .flowOn(Dispatchers.Default)
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS),
                    initialValue = BoardUiState(),
                )

        private companion object {
            const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
            const val KEY_GROUPING = "board_grouping"
            const val KEY_ALL_CLOSED = "board_all_closed"
            const val KEY_FILE = "board_file"
        }
    }

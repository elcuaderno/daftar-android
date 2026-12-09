package me.parham1995.notes.feature.tasks

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.TaskAt
import me.parham1995.notes.data.TaskForm
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.work.TaskWorkController
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.UiText
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import javax.inject.Inject

/**
 * The Tasks views (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 4.3), one segmented control: what can be done now, what waits on someone,
 * the board and the epics. Today is a screen of its own.
 */
enum class TaskView { READY, WAITING, BOARD, EPICS }

/**
 * A group of the Ready or the Waiting list (`work-items.md` in daftar-linux's
 * `docs/specs/`, section 6): a note and its heading, or whom the tasks wait
 * for, null for those that name no one ("Someone").
 */
data class WorkListGroup(
    val key: String,
    val title: String?,
    val subtitle: String? = null,
    val rows: List<TaskRow>,
)

/** A file with open tasks in it, named the way the browser names it. */
data class TaskSource(
    val path: String,
    val name: String,
    val count: Int,
)

data class TasksUiState(
    val loading: Boolean = true,
    /** Every file holding an open task in the focus, for the filter. */
    val sources: List<TaskSource> = emptyList(),
    /** The file being filtered to, or null for all of them. */
    val selectedPath: String? = null,
    /** Whether this vault's credential can push, and an author is set. */
    val canWrite: Boolean = false,
    /** The headings each file already uses, so a new task can join one. */
    val sectionsByPath: Map<String, List<String>> = emptyMap(),
    /** What the last write has to say, shown once and dismissed. */
    val said: Said? = null,
    /**
     * Edits made here that have not reached the repository.
     *
     * Shown because otherwise a queued edit is invisible: it is said once in a
     * snackbar and then only exists in a settings screen nobody opens. You
     * would think you had ticked something off and never learn that you had
     * not.
     */
    val waiting: Int = 0,
    val view: TaskView = TaskView.READY,
    /** The Ready list, by note and heading. */
    val ready: List<WorkListGroup> = emptyList(),
    /** The Waiting list, by whom the tasks wait for. */
    val waitingOn: List<WorkListGroup> = emptyList(),
    /** Whether the Ready and Waiting lists are still being worked out, and so not yet empty. */
    val workLoading: Boolean = true,
    /** The vault's statuses, which say what each row's status means. */
    val statuses: TaskStatuses = TaskStatuses.DEFAULT,
    /** What each shown task's row says beyond its text, by its id. */
    val marks: Map<Long, TaskMarks> = emptyMap(),
    /** The task whose form is open, and whether it opened on Blocked by. */
    val form: TaskForm? = null,
    val formBlocking: Boolean = false,
    /** The earliest day after today an open task not on hold starts or is scheduled on, for an empty Ready. */
    val nextStart: LocalDate? = null,
    /** The vault's areas and the focus. */
    val places: VaultPlaces = VaultPlaces(),
    /** Whether the list shown would be empty without the focus too, so an empty one says its own state. */
    val emptyUnfocused: Boolean = true,
)

@HiltViewModel
class TasksViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val savedState: SavedStateHandle,
        private val settings: SettingsStore,
        private val placesRepository: PlacesRepository,
        workRepository: WorkRepository,
    ) : ViewModel() {
        /**
         * The active vault's work items: epics, dependencies, and who each
         * task waits for; null until they are first built.
         */
        private val work: StateFlow<VaultWork?> =
            workRepository
                .work(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), null)

        private val places: StateFlow<VaultPlaces> =
            placesRepository
                .places(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), VaultPlaces())

        /** What a task's form and menu write. */
        val taskWork =
            TaskWorkController(viewModelScope, writes, workRepository, { work.value ?: VaultWork() }) {
                said.value = it
            }

        /** The view on screen, kept across launches; Ready the first time. */
        val view: StateFlow<TaskView> =
            settings.tasksView
                .map { said -> TaskView.entries.firstOrNull { it.name == said } ?: TaskView.READY }
                .stateIn(viewModelScope, SharingStarted.Eagerly, TaskView.READY)

        fun show(chosen: TaskView) {
            viewModelScope.launch { settings.setTasksView(chosen.name) }
        }

        init {
            // A link to a view (`daftar://open?path=board`) names it in the route.
            savedState
                .get<String>(KEY_ROUTE_VIEW)
                ?.let { asked -> TaskView.entries.firstOrNull { it.name.equals(asked, ignoreCase = true) } }
                ?.let(::show)
        }

        /** The task whose form is open, by where it is, and whether it opened on Blocked by. */
        private val editing = MutableStateFlow<Pair<TaskAt, Boolean>?>(null)

        fun edit(
            row: TaskRow,
            blocking: Boolean = false,
        ) {
            editing.value = TaskAt(row.vaultId, row.notePath, row.line, row.text) to blocking
        }

        fun closeForm() {
            editing.value = null
        }

        /** How many days after today a new task's ⏳ starts at (`tasks.default_scheduled`). */
        val scheduledDays: Flow<Int> = settings.settings.map { it.write.scheduledDays }.distinctUntilChanged()

        private val said = MutableStateFlow<Said?>(null)

        fun dismissMessage() {
            said.value = null
        }

        /**
         * Ticks a task and sends it, reporting what happened either way, with
         * Undo (`redesign.md`, section 13).
         *
         * Reported rather than assumed: the same tap can land in the repository,
         * sit in a queue with no signal, or be refused outright because the task
         * repeats -- and a checkbox that just changes colour says none of that.
         */
        fun complete(row: TaskRow) =
            viewModelScope.launch {
                said.value = writes.undoable({ it.describe() }) { writes.completeTask(row) }
            }

        /**
         * Pushes a task to [date], with Undo.
         *
         * The task changes group as soon as this returns, pushed or not: the
         * move is written and indexed on the device before it is sent, which
         * is what makes going through a long overdue list one task after
         * another bearable.
         */
        fun reschedule(
            row: TaskRow,
            date: LocalDate,
        ) = viewModelScope.launch {
            said.value =
                writes.undoable({ it.describeMove(date.toString()) }) { writes.rescheduleTask(row, date.toString()) }
        }

        /** Clear Time: takes the time off the start of [row]'s text (`day-planning.md` §3.7). */
        fun clearTime(row: TaskRow) =
            viewModelScope.launch { said.value = writes.undoable({ it.describe() }) { writes.clearTaskTime(row) } }

        /** Takes back the newest edit, the one the snackbar named. */
        fun undo() =
            viewModelScope.launch {
                said.value = writes.undoSaid(repository.activeVaultId.first())
            }

        fun addTask(
            path: String,
            section: String,
            text: String,
            created: String?,
            scheduled: String?,
        ) = viewModelScope.launch {
            val vaultId = repository.activeVaultId.first()
            said.value =
                writes.undoable({ it.describe() }) { writes.addTask(vaultId, path, section, text, created, scheduled) }
        }

        /** Sets the focus, or clears it with null (`redesign.md`, section 6). */
        fun setFocus(focus: Focus?) =
            viewModelScope.launch {
                placesRepository.setFocus(repository.activeVaultId.first(), focus)
                // A file outside the new focus is no filter any more.
                savedState[KEY_FILE] = null
            }

        /**
         * Which file's tasks to show, or null for all of them.
         *
         * Held here rather than in the screen so it survives the screen being
         * left and returned to, which happens every time a task is opened --
         * and in saved state, so it survives the process being killed too.
         */
        private val selected: StateFlow<String?> = savedState.getStateFlow(KEY_FILE, null)

        fun filterBy(notePath: String?) {
            savedState[KEY_FILE] = notePath
        }

        val state: StateFlow<TasksUiState> =
            combine(
                repository.openTasks(),
                places,
                selected,
            ) { rows, places, chosen ->
                // Built from the rows of the focus: the filter lists only the focused area's notes.
                val inFocus = rows.filter { places.areas.shows(places.focus, it.notePath) }
                val sources = taskSources(inFocus.groupingBy { it.notePath }.eachCount())
                // A file whose last task is ticked off stops being a filter
                // anyone can act on, and leaving it selected is an empty
                // screen with nothing saying why.
                val chosenPath = chosen?.takeIf { path -> sources.any { it.path == path } }
                TasksUiState(
                    loading = false,
                    sources = sources,
                    sectionsByPath =
                        rows
                            .groupBy { it.notePath }
                            .mapValues { (_, theirs) ->
                                theirs.map { it.section }.filter { it.isNotBlank() }.distinct()
                            },
                    selectedPath = chosenPath,
                    places = places,
                )
            }.let { base ->
                combine(
                    base,
                    writes.writable,
                    repository.activeVaultId,
                    said,
                    writes.queued,
                ) { ui, writable, activeId, said, queued ->
                    ui.copy(canWrite = activeId in writable, said = said, waiting = queued)
                }
            }.let { base ->
                combine(base, work, view, editing) { ui, vault, chosen, open ->
                    val today = LocalDate.now()
                    val keep = { path: String -> ui.places.areas.shows(ui.places.focus, path) }
                    val lists = vault?.let { workLists(it, today, ui.selectedPath, keep) } ?: WorkLists()
                    val all = vault?.let { workLists(it, today, null) } ?: WorkLists()
                    val shown = (lists.ready + lists.waiting).flatMap { it.rows }
                    ui.copy(
                        view = chosen,
                        ready = lists.ready,
                        waitingOn = lists.waiting,
                        workLoading = vault == null,
                        statuses = vault?.items?.statuses ?: TaskStatuses.DEFAULT,
                        marks = shown.mapNotNull { row -> vault?.marks(row.id)?.let { row.id to it } }.toMap(),
                        form = open?.let { vault?.form(it.first) },
                        formBlocking = open?.second == true,
                        nextStart = vault?.items?.nextStart(today),
                        emptyUnfocused = (if (chosen == TaskView.WAITING) all.waiting else all.ready).isEmpty(),
                    )
                }
            }
                // The lists, the marks and the groups are worked out over every
                // task of the vault, again for each snackbar: not on the main thread.
                .flowOn(Dispatchers.Default)
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS),
                    initialValue = TasksUiState(),
                )

        private companion object {
            const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
            const val KEY_FILE = "tasks_file"

            /** `TasksRoute.view`, as the navigation hands it over. */
            const val KEY_ROUTE_VIEW = "view"
        }
    }

/** The Ready and the Waiting lists as the tasks screen shows them. */
internal data class WorkLists(
    val ready: List<WorkListGroup> = emptyList(),
    val waiting: List<WorkListGroup> = emptyList(),
)

/**
 * The Ready and the Waiting lists of [vault] on [today], of the file at
 * [path] alone when the screen is filtered to one (null for all), and of
 * the notes [keep] keeps, the focus's (`redesign.md`, section 6.2). A group's
 * key is unique in its list: whom a group waits for is keyed apart from
 * "Someone", the tasks that name no one, even when a name reads as nothing
 * (`[[#Vendors]]`).
 */
internal fun workLists(
    vault: VaultWork,
    today: LocalDate,
    path: String?,
    /** Whether the note at a path is in the focus; every note with no focus. */
    keep: (String) -> Boolean = { true },
): WorkLists {
    fun inFile(row: TaskRow) = (path == null || row.notePath == path) && keep(row.notePath)
    val ready =
        vault.items.ready(today).filter { (path == null || it.path == path) && keep(it.path) }.map { group ->
            val rows = group.tasks.mapNotNull { vault.row(it)?.toTaskRow() }
            WorkListGroup(
                key = "${group.path}#${group.heading}",
                title = rows.firstOrNull()?.noteTitle ?: group.path,
                subtitle = group.heading.ifBlank { null },
                rows = rows,
            )
        }
    val waiting =
        vault.items.waiting().mapNotNull { group ->
            val rows = group.tasks.mapNotNull { vault.row(it)?.toTaskRow() }.filter(::inFile)
            WorkListGroup(
                key = group.who?.let { "who:" + it.lowercase() } ?: "someone",
                title = group.who,
                rows = rows,
            ).takeIf { rows.isNotEmpty() }
        }
    return WorkLists(ready, waiting)
}

/**
 * Names the files in the filter, telling apart the ones that share a name.
 *
 * This vault has 110 duplicated basenames in it, and the filter showed two
 * entries reading "Best Practices" with different counts and no way to know
 * which was which. A repeated name is qualified by the folder holding it,
 * which is what the author would have called it anyway; a unique one is left
 * alone, because "Tasks / Nobitex" is noise when there is only one Nobitex.
 */
internal fun taskSources(countsByPath: Map<String, Int>): List<TaskSource> {
    fun base(path: String) = path.substringAfterLast('/').removeSuffix(".md")

    val sharing = countsByPath.keys.groupingBy(::base).eachCount()
    return countsByPath
        .map { (path, count) ->
            val name = base(path)
            val folder = path.substringBeforeLast('/', "").substringAfterLast('/')
            val label = if ((sharing[name] ?: 0) > 1 && folder.isNotBlank()) "$folder / $name" else name
            TaskSource(path, label, count)
        }.sortedBy { it.name.lowercase() }
}

/**
 * What to say about a write, in one line. The reasons are the write path's own
 * words and are passed through; the rest is ours, and translated.
 */
internal fun WriteResult.describe(): UiText =
    when (this) {
        WriteResult.Pushed -> UiText.Resource(R.string.capture_saved)
        is WriteResult.Queued -> UiText.Resource(R.string.write_queued, listOf(why))
        WriteResult.Unchanged -> UiText.Resource(R.string.write_already_done)
        is WriteResult.Refused -> UiText.Raw(why)
    }

/** The same, for a move, which names the day it went to. */
internal fun WriteResult.describeMove(date: String): UiText =
    when (this) {
        WriteResult.Pushed -> UiText.Resource(R.string.reschedule_moved, listOf(date))
        is WriteResult.Queued -> UiText.Resource(R.string.reschedule_moved_queued, listOf(date, why))
        else -> describe()
    }

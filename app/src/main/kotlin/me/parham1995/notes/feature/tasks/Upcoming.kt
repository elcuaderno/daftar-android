package me.parham1995.notes.feature.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.ui.AddTaskDialog
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.FocusChip
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.summaryOf
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** One day of Upcoming, its tasks in order. */
data class UpcomingGroup(
    val day: LocalDate,
    val rows: List<TaskRow>,
)

data class UpcomingUiState(
    val days: List<UpcomingGroup> = emptyList(),
    val loading: Boolean = true,
    val canWrite: Boolean = false,
    /** Where a new task may go, for the empty state's New Task. */
    val sources: List<TaskSource> = emptyList(),
    val sectionsByPath: Map<String, List<String>> = emptyMap(),
    val said: Said? = null,
    /** The vault's areas and the focus, which narrows the days' tasks (`redesign.md`, section 6.2). */
    val places: VaultPlaces = VaultPlaces(),
) {
    val total: Int get() = days.sumOf { it.rows.size }
}

/** The open tasks of the next seven days, by day ([days] of `WorkItems.upcoming`). */
internal fun upcomingDays(
    vault: VaultWork,
    today: LocalDate,
    /** Whether the note at a path is in the focus; every note with no focus. */
    keep: (String) -> Boolean = { true },
): List<UpcomingGroup> =
    vault.items.upcoming(today).mapNotNull { day ->
        val rows = day.tasks.filter { keep(vault.items.tasks[it].path) }.mapNotNull { vault.row(it)?.toTaskRow() }
        UpcomingGroup(day.day, rows).takeIf { rows.isNotEmpty() }
    }

/**
 * Upcoming (`redesign.md` in daftar-linux's `docs/specs/`, section 5): what
 * comes in the next seven days, over the vault being read.
 */
@HiltViewModel
class UpcomingViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        workRepository: WorkRepository,
        settings: SettingsStore,
        private val placesRepository: PlacesRepository,
    ) : ViewModel() {
        private val message = MutableStateFlow<Said?>(null)

        /** How many days after today a new task's ⏳ starts at. */
        val scheduledDays = settings.settings.map { it.write.scheduledDays }

        val state: StateFlow<UpcomingUiState> =
            combine(
                combine(
                    workRepository.work(repository.activeVaultId),
                    placesRepository.places(repository.activeVaultId),
                ) { w, p ->
                    w to p
                },
                writes.writable,
                repository.activeVaultId,
                repository.openTasks(),
                message,
            ) { (vault, places), writable, activeId, open, said ->
                UpcomingUiState(
                    days = upcomingDays(vault, LocalDate.now()) { places.areas.shows(places.focus, it) },
                    places = places,
                    loading = false,
                    canWrite = activeId in writable,
                    sources = taskSources(open.groupingBy { it.notePath }.eachCount()),
                    sectionsByPath =
                        open
                            .groupBy { it.notePath }
                            .mapValues { (_, rows) -> rows.map { it.section }.filter { it.isNotBlank() }.distinct() },
                    said = said,
                )
            }.flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), UpcomingUiState())

        fun complete(row: TaskRow) =
            viewModelScope.launch { message.value = writes.undoable({ it.describe() }) { writes.completeTask(row) } }

        fun reschedule(
            row: TaskRow,
            date: LocalDate,
        ) = viewModelScope.launch {
            message.value =
                writes.undoable({ it.describeMove(date.toString()) }) { writes.rescheduleTask(row, date.toString()) }
        }

        /** Takes back the newest edit, the one the snackbar named. */
        fun undo() =
            viewModelScope.launch {
                message.value = writes.undoSaid(repository.activeVaultId.first())
            }

        fun setFocus(focus: Focus?) =
            viewModelScope.launch { placesRepository.setFocus(repository.activeVaultId.first(), focus) }

        fun addTask(
            path: String,
            section: String,
            text: String,
            created: String?,
            scheduled: String?,
        ) = viewModelScope.launch {
            val vaultId = repository.activeVaultId.first()
            message.value =
                writes.undoable({ it.describe() }) { writes.addTask(vaultId, path, section, text, created, scheduled) }
        }

        fun dismissMessage() {
            message.value = null
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/** The Upcoming page, pushed above the screen that opened it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpcomingScreen(
    onBack: () -> Unit,
    onOpenHeading: (Long, String?) -> Unit,
    viewModel: UpcomingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheduledDays by viewModel.scheduledDays.collectAsStateWithLifecycle(3)
    val snackbar = remember { SnackbarHostState() }
    SaidEffect(state.said, snackbar, onUndo = viewModel::undo, onShown = viewModel::dismissMessage)
    var adding by remember { mutableStateOf(false) }
    if (adding && state.sources.isNotEmpty()) {
        AddTaskDialog(
            files = state.sources.map { it.name to it.path },
            initialPath = state.sources.first().path,
            sectionsOf = { state.sectionsByPath[it].orEmpty() },
            onDismiss = { adding = false },
            scheduledDays = scheduledDays,
            onAdd = { path, section, text, created, scheduled ->
                viewModel.addTask(path, section, text, created, scheduled)
                adding = false
            },
        )
    }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            PageTopBar(
                title = stringResource(R.string.upcoming_title),
                summary =
                    if (state.loading) {
                        null
                    } else {
                        listOfNotNull(
                            summaryOf(PageHeader.Page.Upcoming(state.total)),
                            state.places.focusName,
                        ).joinToString(" · ")
                    },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                scrollBehavior = bar,
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            val places = state.places
            places.focus?.let { focus ->
                FocusChip(
                    area = (focus as? Focus.On)?.let { places.areas.area(it.id) },
                    name = places.areas.nameOf(focus),
                    onClear = { viewModel.setFocus(null) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            val tomorrow = stringResource(R.string.upcoming_tomorrow)
            val locale = LocalLocale.current.platformLocale
            val today = LocalDate.now()
            WorkTaskList(
                groups =
                    state.days.map { day ->
                        WorkListGroup(
                            key = day.day.toString(),
                            title =
                                if (day.day == today.plusDays(1)) {
                                    tomorrow
                                } else {
                                    day.day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
                                },
                            rows = day.rows,
                        )
                    },
                waiting = false,
                loading = state.loading,
                canWrite = state.canWrite,
                today = today,
                onComplete = { viewModel.complete(it) },
                onReschedule = { row, date -> viewModel.reschedule(row, date) },
                onOpen = { onOpenHeading(it.noteId, it.section.takeIf(String::isNotBlank)) },
                empty = {
                    EmptyStateView(
                        state.places.focusName?.let { EmptyStates.narrowed(it, unfocusedEmpty = false) }
                            ?: EmptyStates.upcoming(writable = state.canWrite && state.sources.isNotEmpty()),
                        onAction = {
                            when (it) {
                                EmptyAction.NewTask -> adding = true
                                EmptyAction.ClearFocus -> viewModel.setFocus(null)
                                else -> Unit
                            }
                        },
                    )
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

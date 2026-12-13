package me.parham1995.notes.feature.create

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.Destination
import me.parham1995.notes.data.Destinations
import me.parham1995.notes.data.NoteTemplates
import me.parham1995.notes.data.ObsidianConfigStore
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.WriteSettings
import me.parham1995.notes.data.database.SyncStateDao
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.feature.capture.CaptureActivity
import me.parham1995.notes.feature.tasks.TaskSource
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.feature.tasks.taskSources
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.obsidian.Creation
import me.parham1995.notes.obsidian.Period
import me.parham1995.notes.obsidian.Templates
import me.parham1995.notes.ui.AddTaskDialog
import me.parham1995.notes.ui.NewTask
import me.parham1995.notes.ui.UiText
import me.parham1995.notes.ui.addTask
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.noteNoun
import java.time.LocalDate
import javax.inject.Inject

/** What the creation menu offers in the vault being read, and what a new task or note needs. */
data class CreationUiState(
    val items: List<Creation.Item> = emptyList(),
    val period: Period = Period.DAY,
    val canWrite: Boolean = false,
    val sources: List<TaskSource> = emptyList(),
    val sectionsByPath: Map<String, List<String>> = emptyMap(),
    /** The vault's areas, which an `@word` in a new task's line names. */
    val areas: List<Area> = emptyList(),
    val message: UiText? = null,
)

/**
 * The creation commands of `redesign.md` in daftar-linux's `docs/specs/`,
 * section 10, for the vault being read: Capture, New task, New note and
 * Today's note, each where the vault allows it ([Creation.offered]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CreationViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val destinations: Destinations,
        private val configs: ObsidianConfigStore,
        private val templates: NoteTemplates,
        placesRepository: PlacesRepository,
        syncState: SyncStateDao,
        settings: SettingsStore,
    ) : ViewModel() {
        private val message = MutableStateFlow<UiText?>(null)

        /** How many days after today a new task's ⏳ starts at. */
        val scheduledDays = settings.settings.map { it.write.scheduledDays }

        /** Whether today's periodic note is there, asked again after every sync. */
        private val todaysNote =
            combine(
                repository.activeVaultId,
                syncState.observe().map { it?.lastSyncAt }.distinctUntilChanged(),
            ) { id, _ -> id }
                .mapLatest { destinations.dailyNote(LocalDate.now()) is Destination.Note }

        val state: StateFlow<CreationUiState> =
            combine(
                repository.activeVaultId,
                writes.writable,
                todaysNote,
                destinations.dailyPeriod(),
                repository.openTasks(),
            ) { id, writable, exists, period, open ->
                CreationUiState(
                    items = Creation.offered(id in writable, exists),
                    period = period,
                    canWrite = id in writable,
                    sources = taskSources(open.groupingBy { it.notePath }.eachCount()),
                    sectionsByPath =
                        open
                            .groupBy { it.notePath }
                            .mapValues { (_, rows) -> rows.map { it.section }.filter { it.isNotBlank() }.distinct() },
                )
            }.let { base ->
                combine(base, message, placesRepository.places(repository.activeVaultId)) { ui, said, places ->
                    ui.copy(message = said, areas = places.areas.areas)
                }
            }
                // Every open task is grouped by note here: off the main thread.
                .flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), CreationUiState())

        /** The template a new note in [folder] starts with, by its path; null when its folder names none. */
        suspend fun templateOf(folder: String): String? =
            Creation.template(folder, configs.folders(repository.activeVaultId.first()))

        fun addTask(task: NewTask) =
            viewModelScope.launch {
                val vaultId = repository.activeVaultId.first()
                message.value = writes.addTask(vaultId, task).describe()
            }

        /**
         * Makes `[folder]/[name].md`, reading [text] when it is given and else
         * what its folder's template starts it with, and hands its id to
         * [onOpen] once it is there; says why when it is not.
         */
        fun createNote(
            folder: String,
            name: String,
            text: String,
            onOpen: (Long) -> Unit,
        ) = viewModelScope.launch {
            val vaultId = repository.activeVaultId.first()
            val file = Templates.fileName(name)
            if (file.isEmpty()) return@launch
            val dir = folder.trim('/')
            val path = if (dir.isEmpty()) "$file.md" else "$dir/$file.md"
            val body = text.ifEmpty { templates.startOf(vaultId, path) }
            val result = writes.createNote(vaultId, path, body)
            val made = result == WriteResult.Pushed || result is WriteResult.Queued
            val opened = repository.resolve(vaultId, path)?.takeIf { made }
            opened?.let { onOpen(it.first) }
            if (opened == null || result is WriteResult.Queued) message.value = result.describe()
        }

        fun dismissMessage() {
            message.value = null
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/**
 * The creation menu at the bottom end of Home and Notes (`redesign.md`,
 * section 10.3): a toggle button that opens to [items], from the button
 * upward, and closes on an item, on Back and when [visible] goes. Nothing
 * is drawn with no item.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CreateMenu(
    items: List<Creation.Item>,
    period: Period,
    onItem: (Creation.Item) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    if (items.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    BackHandler(expanded) { expanded = false }
    LaunchedEffect(visible) { if (!visible) expanded = false }
    val create = stringResource(R.string.fab_create)
    val state = stringResource(if (expanded) R.string.fab_expanded else R.string.fab_collapsed)
    FloatingActionButtonMenu(
        expanded = expanded,
        modifier = modifier.testTag(CREATE_MENU_TAG),
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = { expanded = it },
                modifier =
                    Modifier
                        .semantics {
                            contentDescription = create
                            stateDescription = state
                        }.animateFloatingActionButton(visible = visible || expanded, alignment = Alignment.BottomEnd),
            ) {
                Icon(
                    painter =
                        rememberVectorPainter(
                            if (checkedProgress >
                                HALF
                            ) {
                                Icons.Filled.Close
                            } else {
                                Icons.Filled.Add
                            },
                        ),
                    contentDescription = null,
                    modifier = Modifier.animateIcon({ checkedProgress }),
                )
            }
        },
    ) {
        // The menu lists from the button upward: the last item is drawn nearest it.
        items.reversed().forEach { item ->
            FloatingActionButtonMenuItem(
                onClick = {
                    expanded = false
                    onItem(item)
                },
                icon = {
                    when (item) {
                        Creation.Item.CAPTURE -> Icon(Icons.Outlined.Edit, contentDescription = null)
                        Creation.Item.NEW_TASK ->
                            LucideGlyph(
                                "list-plus",
                                size = 24.dp,
                                tint = LocalContentColor.current,
                            )
                        Creation.Item.NEW_NOTE ->
                            LucideGlyph(
                                "file-plus",
                                size = 24.dp,
                                tint = LocalContentColor.current,
                            )
                        Creation.Item.TODAYS_NOTE ->
                            LucideGlyph(
                                "calendar-check",
                                size = 24.dp,
                                tint = LocalContentColor.current,
                            )
                    }
                },
                text = {
                    Text(
                        stringResource(
                            when (item) {
                                Creation.Item.CAPTURE -> R.string.fab_capture
                                Creation.Item.NEW_TASK -> R.string.fab_new_task
                                Creation.Item.NEW_NOTE -> R.string.fab_new_note
                                Creation.Item.TODAYS_NOTE -> period.noteNoun()
                            },
                        ),
                    )
                },
            )
        }
    }
}

/**
 * The creation menu with what each item does: the capture sheet, the New
 * task dialog, the New note sheet in [folder], and today's note through
 * [onToday]. A note made here opens in the editor through [onOpenNew].
 */
@Composable
fun CreateActions(
    state: CreationUiState,
    viewModel: CreationViewModel,
    folder: String,
    onToday: () -> Unit,
    onOpenNew: (Long) -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    val context = LocalContext.current
    val scheduledDays by viewModel.scheduledDays.collectAsStateWithLifecycle(WriteSettings.DEFAULT_SCHEDULED_DAYS)
    var adding by remember { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    if (adding && state.sources.isNotEmpty()) {
        AddTaskDialog(
            files = state.sources.map { it.name to it.path },
            initialPath = state.sources.first().path,
            sectionsOf = { state.sectionsByPath[it].orEmpty() },
            onDismiss = { adding = false },
            scheduledDays = scheduledDays,
            onAdd = viewModel::addTask,
            areas = state.areas,
        )
    }
    if (naming) {
        NewNoteSheet(
            folder = folder,
            templateOf = viewModel::templateOf,
            onDismiss = { naming = false },
            onCreate = { name ->
                naming = false
                viewModel.createNote(folder, name, "", onOpenNew)
            },
        )
    }
    CreateMenu(
        items = state.items.filter { it != Creation.Item.NEW_TASK || state.sources.isNotEmpty() },
        period = state.period,
        visible = visible,
        modifier = modifier,
        onItem = { item ->
            when (item) {
                Creation.Item.CAPTURE ->
                    context.startActivity(Intent(context, CaptureActivity::class.java).setAction(Intent.ACTION_VIEW))
                Creation.Item.NEW_TASK -> adding = true
                Creation.Item.NEW_NOTE -> naming = true
                Creation.Item.TODAYS_NOTE -> onToday()
            }
        },
    )
}

/**
 * The New note sheet (`redesign.md`, section 10.3): the name field with the
 * keyboard up, the folder the note goes in, and the folder's template when it
 * has one. [initialName] fills the field, as an empty search's New note does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewNoteSheet(
    folder: String,
    templateOf: suspend (String) -> String?,
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
    initialName: String = "",
) {
    var template by remember(folder) { mutableStateOf<String?>(null) }
    LaunchedEffect(folder) { template = templateOf(folder) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        NewNoteSheetForm(folder, template, onCreate, initialName)
    }
}

/**
 * The sheet's content, apart from the sheet: a field in a sheet's window
 * never settles under Robolectric, so this is what the tests drive.
 */
@Composable
internal fun NewNoteSheetForm(
    folder: String,
    template: String?,
    onCreate: (String) -> Unit,
    initialName: String = "",
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
    val ready = name.isNotBlank()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).testTag(NEW_NOTE_SHEET_TAG),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.fab_new_note), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.new_note_name)) },
            singleLine = true,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { if (ready) onCreate(name) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AssistChip(
                onClick = {},
                label = { Text(folder.ifEmpty { stringResource(R.string.browse_root) }) },
                leadingIcon = { LucideGlyph("folder", size = 16.dp) },
            )
            template?.let {
                AssistChip(
                    onClick = {},
                    label = {
                        Text(
                            stringResource(R.string.new_note_template, it.substringAfterLast('/').removeSuffix(".md")),
                        )
                    },
                    leadingIcon = { LucideGlyph("file-text", size = 16.dp) },
                )
            }
        }
        Button(onClick = { onCreate(name) }, enabled = ready, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.template_create))
        }
    }
}

private const val HALF = 0.5f

const val CREATE_MENU_TAG = "create-menu"
const val NEW_NOTE_SHEET_TAG = "new-note-sheet"

package me.parham1995.notes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteSettings
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.QuickAdd
import me.parham1995.notes.ui.icon.LucideGlyph
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A task the New Task sheet asks to add: where it goes, and its line's fields. */
data class NewTask(
    val path: String,
    val section: String,
    val text: String,
    val created: String?,
    val scheduled: String?,
    val due: String? = null,
    val priority: String? = null,
    val recurring: String? = null,
)

/** Writes [task] through the one write path, as the form read it. */
suspend fun VaultWriteRepository.addTask(
    vaultId: Long,
    task: NewTask,
) = addTask(
    vaultId = vaultId,
    path = task.path,
    section = task.section,
    text = task.text,
    created = task.created,
    scheduled = task.scheduled,
    due = task.due,
    priority = task.priority,
    recurring = task.recurring,
)

/**
 * Adds a task from one line (`quick-add.md` in daftar-linux's `docs/specs/`):
 * `Call Sara tomorrow p2 @hatchup every week` is read by [QuickAdd] into its
 * text, ⏳ or 📅, priority, repeat rule and area, each shown as a chip before
 * the task is saved, so nothing is read silently. A tap on a chip keeps its
 * words as text. The keyboard's Done adds the task and keeps the sheet open
 * for the next one; Add adds it and closes. Details opens the rest of the
 * form: the section, the created day (today unless another is picked, the
 * Mac's New Task's Created row) and the scheduled day when the line names none.
 *
 * File and section are offered from what the vault already contains rather
 * than typed: this vault keeps one file per context and one heading per
 * project, and a task filed under a heading that does not quite match an
 * existing one is a task nobody finds again. [files] is name to path; the note
 * screen offers just its own note. [sectionsOf] gives a file's section names
 * as `VaultEdits.addUnder` finds them. An `@area` the line names sends the
 * task to that area's first task file among [files], unless a file was
 * picked by hand.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskDialog(
    files: List<Pair<String, String>>,
    initialPath: String,
    sectionsOf: (String) -> List<String>,
    onDismiss: () -> Unit,
    onAdd: (NewTask) -> Unit,
    initialSection: String = "",
    /** How many days after today ⏳ starts at; 0 starts with none (`tasks.default_scheduled`). */
    scheduledDays: Int = WriteSettings.DEFAULT_SCHEDULED_DAYS,
    /** Starts ⏳ at today whatever [scheduledDays] says: a task added on Today is for today. */
    scheduledToday: Boolean = false,
    /** The vault's areas, which an `@word` in the line names. */
    areas: List<Area> = emptyList(),
) {
    val form =
        remember {
            AddTaskState(
                initialPath,
                initialSection,
                scheduledDays = scheduledDays,
                scheduledToday = scheduledToday,
            )
        }
    var added by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf(false) }
    val add = { close: Boolean ->
        form.task(areas, files)?.let {
            onAdd(it)
            added = it.text
            form.next()
        }
        if (close) onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, properties = sheetProperties()) {
        Column(
            Modifier
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .imePadding()
                .testTag(ADD_TASK_TAG),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.tasks_add), style = MaterialTheme.typography.titleMedium)
            QuickAddField(form, areas, files, onDone = { add(false) })
            added?.let {
                Text(
                    stringResource(R.string.tasks_add_added, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (details) AddTaskForm(form, files, sectionsOf, onDone = { add(false) }, withText = false)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { details = !details }) {
                    Text(stringResource(if (details) R.string.tasks_add_fewer else R.string.tasks_add_details))
                }
                Spacer(Modifier.weight(1f))
                Button(onClick = { add(true) }, enabled = form.text.isNotBlank()) {
                    Text(stringResource(R.string.action_add))
                }
            }
        }
    }
}

/** The one line and the chips of what it reads, with the file the task goes in. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickAddField(
    form: AddTaskState,
    areas: List<Area>,
    files: List<Pair<String, String>>,
    onDone: () -> Unit,
) {
    // The task is what the sheet is for, so the keyboard is up for it as it
    // opens; this runs once the field is in its window, when it can take focus.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
    OutlinedTextField(
        value = form.text,
        onValueChange = { form.text = it },
        label = { Text(stringResource(R.string.tasks_add_text)) },
        placeholder = { Text(stringResource(R.string.tasks_add_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { if (form.text.isNotBlank()) onDone() }),
        singleLine = true,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
    val read = form.read(areas)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FileChip(form, areas, files)
        read.pieces.forEach { piece ->
            val label = pieceLabel(piece, areas)
            val keeps = stringResource(R.string.tasks_add_keep_words)
            InputChip(
                selected = true,
                // A piece at no place in the line (a repeat rule's first day) has no words to keep.
                onClick = { if (piece.end > piece.start) form.keep(piece) },
                label = { Text(label) },
                trailingIcon = { if (piece.end > piece.start) LucideGlyph("x", size = 16.dp) },
                modifier = Modifier.semantics { contentDescription = "$label, $keeps" },
            )
        }
    }
}

/** Where the task goes: the file an `@area` named, else the one picked; a tap picks another. */
@Composable
private fun FileChip(
    form: AddTaskState,
    areas: List<Area>,
    files: List<Pair<String, String>>,
) {
    var open by remember { mutableStateOf(false) }
    val path = form.pathFor(form.read(areas), areas, files)
    val name = files.firstOrNull { it.second == path }?.first ?: path.substringAfterLast('/').removeSuffix(".md")
    Box {
        AssistChip(
            onClick = { open = true },
            enabled = files.size > 1,
            label = {
                Text(
                    stringResource(R.string.tasks_add_in, name),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = { LucideGlyph("file-text", size = 16.dp) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            files.forEach { (fileName, chosen) ->
                DropdownMenuItem(
                    text = { Text(fileName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        form.pick(chosen)
                        open = false
                    },
                )
            }
        }
    }
}

/** A chip's words: `⏳ Thu 10 Dec`, `⏫ High`, `🔁 every week`, the area's name. */
@Composable
private fun pieceLabel(
    piece: QuickAdd.Piece,
    areas: List<Area>,
): String {
    val day = { emoji: String ->
        "$emoji " + LocalDate.parse(piece.value).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
    }
    return when (piece.kind) {
        QuickAdd.Kind.SCHEDULED -> day("⏳")
        QuickAdd.Kind.DUE -> day("📅")
        QuickAdd.Kind.PRIORITY -> {
            val names = stringArrayResource(R.array.tasks_add_priorities)
            "${piece.value} " + names.getOrElse(QuickAdd.PRIORITIES.indexOf(piece.value)) { "" }
        }
        QuickAdd.Kind.RECURRING -> "🔁 ${piece.value}"
        QuickAdd.Kind.AREA -> "@" + (areas.firstOrNull { it.id == piece.value }?.name ?: piece.value)
    }
}

const val ADD_TASK_TAG = "add-task"

/**
 * What the New task form holds while it is open: ➕ [today], and ⏳
 * [scheduledDays] after it when that is more than 0 (`new-task.md`,
 * `tasks.default_scheduled` in `more-vault-settings.md`), or at [today]
 * itself with [scheduledToday].
 */
class AddTaskState(
    path: String,
    section: String = "",
    today: LocalDate = LocalDate.now(),
    scheduledDays: Int = WriteSettings.DEFAULT_SCHEDULED_DAYS,
    scheduledToday: Boolean = false,
) {
    var path by mutableStateOf(path)
    var section by mutableStateOf(section)
    var text by mutableStateOf("")

    /** The created day; null leaves ➕ off the line. */
    var created by mutableStateOf<LocalDate?>(today)

    /** The scheduled day; null leaves ⏳ off the line. */
    var scheduled by mutableStateOf(
        if (scheduledToday) today else today.takeIf { scheduledDays > 0 }?.plusDays(scheduledDays.toLong()),
    )

    private val day = today

    /** The words of chips turned off, by where they start: kept while the line still has them there. */
    private var kept by mutableStateOf(emptyMap<Int, String>())

    /** Whether the file was picked by hand, which an `@area` then does not move. */
    private var picked by mutableStateOf(false)

    /** The line as [QuickAdd] reads it. */
    fun read(areas: List<Area>): QuickAdd.Read {
        val still = kept.filter { (at, word) -> text.startsWith(word, at) }.keys
        return QuickAdd.read(text, day, areas, still)
    }

    /** Keeps [piece]'s words as text. */
    fun keep(piece: QuickAdd.Piece) {
        kept = kept + (piece.start to text.substring(piece.start, piece.end))
    }

    fun pick(chosen: String) {
        path = chosen
        picked = true
        // A project heading belongs to a file, so it cannot survive the file changing.
        section = ""
    }

    /** The file the task goes in: the area's first task file among [files], unless one was picked. */
    fun pathFor(
        read: QuickAdd.Read,
        areas: List<Area>,
        files: List<Pair<String, String>>,
    ): String {
        if (picked) return path
        val area = read.area?.let { id -> areas.firstOrNull { it.id == id } } ?: return path
        return area.tasks.firstOrNull { file -> files.any { it.second == file } } ?: path
    }

    /**
     * The task the form holds now; null with no text. The line's ⏳ wins over
     * the form's, and the form's ⏳ is left off when it would fall after the
     * line's 📅, which the vault's audit reports.
     */
    fun task(
        areas: List<Area>,
        files: List<Pair<String, String>>,
    ): NewTask? {
        val read = read(areas)
        if (read.text.isBlank()) return null
        val due = read.due
        val day = read.scheduled ?: scheduled?.takeUnless { due != null && it.isAfter(due) }
        val where = pathFor(read, areas, files)
        return NewTask(
            path = where,
            section = section.takeIf { where == path }.orEmpty(),
            text = read.text,
            created = created?.toString(),
            scheduled = day?.toString(),
            due = due?.toString(),
            priority = read.priority,
            recurring = read.recurring,
        )
    }

    /** Clears the line for the next task; the file, the section and the dates stay. */
    fun next() {
        text = ""
        kept = emptyMap()
    }
}

/** The fields of [AddTaskDialog]; [onDone] is the keyboard's Done with something typed. */
@Composable
internal fun AddTaskForm(
    form: AddTaskState,
    files: List<Pair<String, String>>,
    sectionsOf: (String) -> List<String>,
    onDone: () -> Unit,
    /** The text and the file; the sheet has its own line and file chip, and shows the rest. */
    withText: Boolean = true,
) {
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        DayPicker(
            day = form.created ?: LocalDate.now(),
            onDismiss = { picking = false },
            onChoose = {
                form.created = it
                picking = false
            },
        )
    }
    var scheduling by remember { mutableStateOf(false) }
    if (scheduling) {
        DayPicker(
            day = form.scheduled ?: LocalDate.now(),
            onDismiss = { scheduling = false },
            onChoose = {
                form.scheduled = it
                scheduling = false
            },
        )
    }
    // The task is what the form is for, so the keyboard is up for it as it
    // opens. Here rather than around the dialog: this runs once the field is
    // in its window, which is when it can take focus.
    val focus = remember { FocusRequester() }
    if (withText) LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (withText) {
            OutlinedTextField(
                value = form.text,
                onValueChange = { form.text = it },
                label = { Text(stringResource(R.string.tasks_add_text)) },
                keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                // Done adds it, as the button does, once there is something to add.
                keyboardActions = KeyboardActions(onDone = { if (form.text.isNotBlank()) onDone() }),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (withText) {
            ChoiceField(
                label = stringResource(R.string.tasks_add_file),
                value = files.firstOrNull { it.second == form.path }?.first ?: form.path,
                // One file is no choice: shown, not offered.
                options = files.takeIf { it.size > 1 }.orEmpty(),
                onChoose = form::pick,
            )
        }
        ChoiceField(
            label = stringResource(R.string.tasks_add_section),
            value = form.section.ifBlank { stringResource(R.string.tasks_add_section_end) },
            options = sectionsOf(form.path).map { it to it },
            onChoose = { form.section = it },
        )
        Column {
            Text(stringResource(R.string.tasks_add_created), style = MaterialTheme.typography.labelMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { picking = true }) {
                    LucideGlyph("calendar-plus", size = 16.dp, contentDescription = null)
                    Text(
                        form.created?.toString() ?: stringResource(R.string.tasks_add_created_none),
                        modifier = Modifier.weight(1f, false),
                    )
                }
                if (form.created != null) {
                    TextButton(onClick = { form.created = null }) { Text(stringResource(R.string.action_clear)) }
                }
            }
        }
        Column {
            Text(stringResource(R.string.tasks_add_scheduled), style = MaterialTheme.typography.labelMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { scheduling = true }) {
                    LucideGlyph("hourglass", size = 16.dp, contentDescription = null)
                    Text(
                        form.scheduled?.toString() ?: stringResource(R.string.tasks_add_created_none),
                        modifier = Modifier.weight(1f, false),
                    )
                }
                if (form.scheduled != null) {
                    TextButton(onClick = { form.scheduled = null }) { Text(stringResource(R.string.action_clear)) }
                }
            }
        }
    }
}

/** The picker of a day, starting on [day], its button reading [confirm]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayPicker(
    day: LocalDate,
    onDismiss: () -> Unit,
    onChoose: (LocalDate) -> Unit,
    confirm: String = stringResource(R.string.tasks_add_created_set),
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        // The picker speaks UTC midnight, whatever the
                        // device's zone, so it is read back in UTC too.
                        onChoose(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                },
                enabled = picker.selectedDateMillis != null,
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DatePicker(state = picker)
    }
}

/** A read-only field that opens a menu, for choosing from what exists. */
@Composable
private fun ChoiceField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onChoose: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Box {
            TextButton(onClick = { open = true }, enabled = options.isNotEmpty()) {
                Text(value, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                if (options.isNotEmpty()) LucideGlyph("chevron-down", size = 16.dp, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (name, chosen) ->
                    DropdownMenuItem(
                        text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = {
                            onChoose(chosen)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

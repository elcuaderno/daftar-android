package me.parham1995.notes.ui

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.TaskForm
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.theme.Accents

/**
 * What a task row shows beyond its text and reason (`work-items.md` in
 * daftar-linux's `docs/specs/`, section 4.1): `👤` whom it waits for, quiet as
 * the reason; `🔒` the first open blocker's text and how many more, in the
 * warning colour, which opens the blocker at its line; and the epic's name
 * as a small chip. Nothing when [marks] has none.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskWorkLine(
    marks: TaskMarks?,
    modifier: Modifier = Modifier,
    size: Dp = 13.dp,
    onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
) {
    if (marks == null || marks.isEmpty) return
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        marks.waiting?.let { who ->
            Mark(
                "user",
                who,
                MaterialTheme.colorScheme.onSurfaceVariant,
                size,
                stringResource(R.string.task_waiting_for),
            )
        }
        marks.blocked?.let { blocked ->
            val more = if (blocked.more > 0) " " + stringResource(R.string.task_blocked_more, blocked.more) else ""
            val blocker = marks.blocker
            Mark(
                "lock",
                blocked.text + more,
                Accents.orange,
                size,
                stringResource(R.string.task_blocked_by),
                onClick = blocker?.let { row -> onOpenBlocker?.let { open -> { open(row) } } },
            )
        }
        marks.epic?.let { EpicChip(it) }
    }
}

@Composable
private fun Mark(
    icon: String,
    text: String,
    color: androidx.compose.ui.graphics.Color,
    size: Dp,
    description: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier =
            onClick?.let {
                Modifier.clickable(onClickLabel = description, role = Role.Button, onClick = it)
            } ?: Modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LucideGlyph(icon, size = size, tint = color, contentDescription = description)
        Text(
            text.inPersianFont(),
            style = MaterialTheme.typography.bodySmall.inScript(),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** An epic's name, small and quiet, for a row in a view that mixes epics. */
@Composable
fun EpicChip(
    name: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LucideGlyph("milestone", size = 11.dp, contentDescription = stringResource(R.string.task_epic))
            Text(
                name.inPersianFont(),
                style = MaterialTheme.typography.labelSmall.inScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * The reader's work items for the note on screen: what each task row shows
 * beyond its text, by the line it is written on, and where a blocker opens.
 * Empty in an embedded note, whose lines are another note's.
 */
class ReaderWork(
    val marks: Map<Int, TaskMarks> = emptyMap(),
    val onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
)

val LocalReaderWork = compositionLocalOf { ReaderWork() }

/**
 * Asks whom a task waits for before it is put on hold (`work-items.md`,
 * section 4.3), as a cancel asks for its reason: one field, prefilled with
 * [current] and holding the keyboard; Set (Done on the keyboard) and Back,
 * which changes nothing. An empty field sets the status with no one named.
 */
@Composable
fun WaitingForDialog(
    current: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var who by rememberSaveable { mutableStateOf(current.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.task_waiting_for)) },
        text = { WaitingForField(who, onWho = { who = it }, onDone = { onConfirm(who) }) },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(who) },
            ) { Text(stringResource(R.string.task_waiting_set)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_back)) } },
    )
}

/** The dialog's one field, holding the keyboard; Done on it is Set. */
@Composable
internal fun WaitingForField(
    who: String,
    onWho: (String) -> Unit,
    onDone: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    // Here rather than around the dialog: this runs once the field is in its
    // window, which is when it can take focus.
    LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
    OutlinedTextField(
        value = who,
        onValueChange = onWho,
        label = { Text(stringResource(R.string.task_waiting_for)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
}

/** What a task's form and menu ask of a view model (`work-items.md`, section 4.2). */
interface TaskWorkHandler {
    /** Whom the task waits for and its epic, each taken off when blank. */
    fun saveFields(
        form: TaskForm,
        waiting: String,
        epic: String,
    )

    fun addId(form: TaskForm)

    fun removeBlocker(
        form: TaskForm,
        id: String,
    )

    fun addBlocker(
        form: TaskForm,
        blocker: WorkTaskRow,
    )

    /** The open tasks [form]'s task could wait on whose text holds [query]. */
    fun candidates(
        form: TaskForm,
        query: String,
    ): List<WorkTaskRow>
}

/**
 * The task form: Waiting for and Epic, the ID with Add ID or Copy, and
 * Blocked by, each blocker with its text and a remove button, and Add…,
 * which picks an open task by its text (`work-items.md`, section 4.2).
 * [blocking] opens straight on the picker, as the menu's Blocked by… does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskWorkSheet(
    form: TaskForm,
    handler: TaskWorkHandler,
    onDismiss: () -> Unit,
    blocking: Boolean = false,
) {
    // Kept by where the task is, not its row id, which every write to its
    // note changes: what was typed survives Add ID or a blocker added.
    val task = arrayOf<Any>(form.task.vaultId, form.task.notePath, form.task.text)
    var waiting by rememberSaveable(*task) { mutableStateOf(form.waiting) }
    var epic by rememberSaveable(*task) { mutableStateOf(form.epic) }
    var picking by rememberSaveable(*task) { mutableStateOf(blocking) }
    if (picking) {
        BlockerPicker(
            candidates = { handler.candidates(form, it) },
            onPick = { row ->
                picking = false
                handler.addBlocker(form, row)
            },
            onDismiss = { if (blocking) onDismiss() else picking = false },
        )
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, properties = sheetProperties()) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(
                    rememberScrollState(),
                ).padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                form.task.text,
                style = MaterialTheme.typography.titleMedium.inScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TaskDayLine(form.task)
            OutlinedTextField(
                value = waiting,
                onValueChange = { waiting = it },
                label = { Text(stringResource(R.string.task_waiting_for)) },
                leadingIcon = { LucideGlyph("user") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = epic,
                onValueChange = { epic = it },
                label = { Text(stringResource(R.string.task_epic)) },
                leadingIcon = { LucideGlyph("milestone") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (waiting != form.waiting || epic != form.epic) {
                TextButton(
                    onClick = { handler.saveFields(form, waiting, epic) },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
            HorizontalDivider()
            IdRow(form, onAdd = { handler.addId(form) })
            HorizontalDivider()
            Text(
                stringResource(R.string.task_blocked_by),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            form.blockers.forEach { blocker ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LucideGlyph(
                        "lock",
                        tint = if (blocker.open) Accents.orange else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            blocker.text ?: stringResource(R.string.task_blocker_unknown),
                            style = MaterialTheme.typography.bodyMedium.inScript(),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            blocker.id,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { handler.removeBlocker(form, blocker.id) }) {
                        LucideGlyph("x", contentDescription = stringResource(R.string.task_blocker_remove, blocker.id))
                    }
                }
            }
            TextButton(onClick = { picking = true }) {
                LucideGlyph("plus", tint = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.task_blocker_add), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** The task's ID, read-only, with Copy when it has one and Add ID when it has none. */
@Composable
private fun IdRow(
    form: TaskForm,
    onAdd: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LucideGlyph("fingerprint")
        Text(
            form.id ?: stringResource(R.string.task_id_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.run { if (form.id == null) onSurfaceVariant else onSurface },
            modifier = Modifier.weight(1f),
        )
        val id = form.id
        if (id == null) {
            TextButton(onClick = onAdd) { Text(stringResource(R.string.task_add_id)) }
        } else {
            TextButton(onClick = {
                scope.launch { clipboard.setClipEntry(ClipData.newPlainText("id", id).toClipEntry()) }
            }) { Text(stringResource(R.string.task_copy_id)) }
        }
    }
}

/** Picks the open task the one in hand waits on, searched by its text. */
@Composable
fun BlockerPicker(
    candidates: (String) -> List<WorkTaskRow>,
    onPick: (WorkTaskRow) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(query) { candidates(query).take(PICKER_LIMIT) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.task_blocked_by)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.task_blocker_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                LazyColumn(Modifier.heightIn(max = PICKER_HEIGHT)) {
                    items(found, key = { it.id }) { row ->
                        ListItem(
                            onClick = { onPick(row) },
                            supportingContent = {
                                Text(
                                    listOfNotNull(row.noteTitle, row.section.ifBlank { null }).joinToString(" · "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        ) {
                            Text(
                                row.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium.inScript(),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_back)) } },
    )
}

/**
 * A held task's work items in its menu (`work-items.md`, section 4.2): Copy
 * ID or Add ID, Blocked by…, and Details…, the form with Waiting for and
 * Epic. Add ID and the form are offered only where the vault can be written.
 */
@Composable
fun TaskWorkChoices(
    id: String?,
    onAddId: (() -> Unit)?,
    onBlockedBy: (() -> Unit)?,
    onDetails: (() -> Unit)?,
    onDone: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    if (id != null) {
        ListItem(
            onClick = {
                scope.launch { clipboard.setClipEntry(ClipData.newPlainText("id", id).toClipEntry()) }
                onDone()
            },
            leadingContent = { LucideGlyph("copy") },
            trailingContent = { Text(id, style = MaterialTheme.typography.labelMedium) },
        ) { Text(stringResource(R.string.task_copy_id)) }
    } else if (onAddId != null) {
        ListItem(
            onClick = {
                onAddId()
                onDone()
            },
            leadingContent = { LucideGlyph("fingerprint") },
        ) { Text(stringResource(R.string.task_add_id)) }
    }
    onBlockedBy?.let { blocked ->
        ListItem(
            onClick = {
                blocked()
                onDone()
            },
            leadingContent = { LucideGlyph("lock") },
        ) { Text(stringResource(R.string.task_blocked_by_action)) }
    }
    onDetails?.let { details ->
        ListItem(
            onClick = {
                details()
                onDone()
            },
            leadingContent = { LucideGlyph("user") },
        ) { Text(stringResource(R.string.task_work_details)) }
    }
}

private const val PICKER_LIMIT = 50
private val PICKER_HEIGHT = 320.dp

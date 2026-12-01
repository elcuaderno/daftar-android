package me.parham1995.notes.feature.tasks

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.data.TaskBucket
import me.parham1995.notes.data.TaskBuckets
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.TaskReminders
import me.parham1995.notes.data.WriteSettings
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.reminder.ReminderViewModel
import me.parham1995.notes.reminder.forReading
import me.parham1995.notes.ui.AddTaskDialog
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.LocalTaskStatuses
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.RescheduleSheet
import me.parham1995.notes.ui.TaskReasonLine
import me.parham1995.notes.ui.TaskStatusBadge
import me.parham1995.notes.ui.TaskWorkChoices
import me.parham1995.notes.ui.TaskWorkLine
import me.parham1995.notes.ui.TaskWorkSheet
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.summaryOf
import me.parham1995.notes.ui.text
import me.parham1995.notes.ui.theme.AccentColors
import me.parham1995.notes.ui.theme.Accents
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Everything open across the whole vault, in the order it is answerable.
 *
 * The vault this was built for keeps tasks in a file per context and a heading
 * per project, which reads well in the editor and answers nothing on a phone:
 * finding out what is late meant opening two dozen files. The same information
 * grouped by date is one screen.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    onOpenNote: (Long) -> Unit,
    onOpenBoard: () -> Unit = {},
    /** A note at a heading, for the timeline's tasks: the nearest place to the task's line. */
    onOpenHeading: (Long, String?) -> Unit = { id, _ -> onOpenNote(id) },
    onOpenEpics: () -> Unit = {},
    onOpenUpcoming: () -> Unit = {},
    viewModel: TasksViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val today by viewModel.today.collectAsStateWithLifecycle()
    val scheduledDays by viewModel.scheduledDays.collectAsStateWithLifecycle(WriteSettings.DEFAULT_SCHEDULED_DAYS)
    val snackbar = remember { SnackbarHostState() }
    var adding by remember { mutableStateOf(false) }

    val reminders: ReminderViewModel = hiltViewModel()
    val context = LocalContext.current
    val scheduled = stringResource(R.string.reminder_scheduled)

    val upcoming by reminders.upcoming.collectAsStateWithLifecycle()
    val remindedKeys = remember(upcoming) { upcoming.map { TaskReminders.keyOf(it.vaultId, it.path, it.text) }.toSet() }

    fun remind(
        row: TaskRow,
        at: LocalDateTime,
    ) {
        reminders.remind(row, at)
        Toast.makeText(context, scheduled.format(at.forReading()), Toast.LENGTH_LONG).show()
    }

    // Said once and cleared: the same message arriving again on a
    // recomposition would stack a second snackbar on top of the first.
    val message = state.message?.text()
    val undo = state.undo
    val undoLabel = stringResource(R.string.action_undo)
    LaunchedEffect(message, undo) {
        message?.let {
            val answer =
                snackbar.showSnackbar(
                    message = it,
                    actionLabel = undo?.let { undoLabel },
                    duration = SnackbarDuration.Short,
                )
            // Before the dismissal: clearing the message recomposes, and
            // that cancels this effect.
            if (answer == SnackbarResult.ActionPerformed && undo != null) viewModel.undo(undo)
            viewModel.dismissMessage()
        }
    }

    state.form?.let { form ->
        TaskWorkSheet(
            form = form,
            handler = viewModel.taskWork,
            onDismiss = viewModel::closeForm,
            blocking = state.formBlocking,
        )
    }

    if (adding) {
        AddTaskDialog(
            files = state.sources.map { it.name to it.path },
            initialPath = state.selectedPath ?: state.sources.first().path,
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
        floatingActionButton = {
            // Only where there is somewhere to put it. A task needs a file, and
            // offering to add one into a vault the app cannot push to is an
            // offer that fails after the thing has been typed.
            if (state.canWrite && state.sources.isNotEmpty()) {
                FloatingActionButton(onClick = { adding = true }) {
                    LucideGlyph("plus", contentDescription = stringResource(R.string.tasks_add))
                }
            }
        },
        topBar = {
            PageTopBar(
                title =
                    stringResource(
                        when (state.view) {
                            TaskView.TODAY -> R.string.tasks_view_today
                            TaskView.READY -> R.string.tasks_view_ready
                            TaskView.WAITING -> R.string.tasks_view_waiting
                        },
                    ),
                summary = if (state.loading) null else summaryOf(state.summary(today)),
                scrollBehavior = bar,
                actions = {
                    // Only when there is something to say. A counter that
                    // reads zero most of the time is a counter nobody reads
                    // the rest of the time.
                    if (state.waiting > 0) {
                        Text(
                            text = pluralStringResource(R.plurals.tasks_waiting, state.waiting, state.waiting),
                            style = MaterialTheme.typography.labelMedium,
                            color = Accents.orange,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    // Only worth the chrome once there is something to choose
                    // between. This vault keeps tasks in a file per context,
                    // so the file is the project.
                    if (state.sources.size > 1) {
                        SourceFilter(state, viewModel)
                    }
                    // The epics the tasks belong to, as columns by their status.
                    IconButton(onClick = onOpenEpics) {
                        LucideGlyph(
                            "milestone",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.epics_title),
                        )
                    }
                    // The same tasks as columns, closed ones included.
                    IconButton(onClick = onOpenBoard) {
                        LucideGlyph(
                            "square-kanban",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.board_title),
                        )
                    }
                },
            )
        },
    ) { padding ->
        val openBlocker: (WorkTaskRow) -> Unit = { onOpenHeading(it.noteId, it.section.takeIf(String::isNotBlank)) }
        val menu =
            TaskMenuWork(
                marks = state.marks,
                onAddId = if (state.canWrite) viewModel.taskWork::addId else null,
                onBlockedBy = if (state.canWrite) ({ row -> viewModel.edit(row, blocking = true) }) else null,
                onDetails = if (state.canWrite) ({ row -> viewModel.edit(row) }) else null,
            )
        // A column, not two things side by side in the scaffold's box.
        Column(Modifier.fillMaxSize().padding(padding)) {
            ViewTabs(state.view, onShow = viewModel::show)
            if (state.view != TaskView.TODAY) {
                WorkTaskList(
                    groups = if (state.view == TaskView.READY) state.ready else state.waitingOn,
                    waiting = state.view == TaskView.WAITING,
                    loading = state.workLoading,
                    canWrite = state.canWrite,
                    today = LocalDate.now(),
                    onComplete = { viewModel.complete(it) },
                    onReschedule = { row, date -> viewModel.reschedule(row, date) },
                    onOpen = { onOpenHeading(it.noteId, it.section.takeIf(String::isNotBlank)) },
                    menu = menu,
                    onOpenBlocker = openBlocker,
                    empty = {
                        val writable = state.canWrite && state.sources.isNotEmpty()
                        EmptyStateView(
                            if (state.view == TaskView.READY) {
                                EmptyStates.ready(
                                    state.waitingOn.sumOf { it.rows.size },
                                    state.nextStart,
                                    LocalDate.now(),
                                )
                            } else {
                                EmptyStates.waiting(state.statuses.onHold?.symbol, writable)
                            },
                            onAction = { action ->
                                when (action) {
                                    EmptyAction.ShowUpcoming -> onOpenUpcoming()
                                    EmptyAction.NewTask -> adding = true
                                    else -> Unit
                                }
                            },
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            } else {
                TodayList(
                    state,
                    viewModel,
                    today,
                    menu,
                    openBlocker,
                    onOpenNote,
                    onOpenHeading,
                    ::remind,
                    remindedKeys,
                    onOpenUpcoming,
                )
            }
        }
    }
}

/** The day's list: the open tasks by when they are answerable, under the day's card and timeline. */
@Composable
private fun ColumnScope.TodayList(
    state: TasksUiState,
    viewModel: TasksViewModel,
    today: TodayCalendar,
    menu: TaskMenuWork,
    openBlocker: (WorkTaskRow) -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenHeading: (Long, String?) -> Unit,
    remind: (TaskRow, LocalDateTime) -> Unit,
    remindedKeys: Set<String>,
    onOpenUpcoming: () -> Unit,
) {
    if (!state.loading && state.groups.isEmpty()) {
        // Saying where the tasks actually are is what makes an empty list in
        // one vault useful: another vault's open tasks are offered under it.
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EmptyStateView(
                EmptyStates.doToday(state.nextDated?.first, state.nextDated?.second, LocalDate.now()),
                onAction = { if (it == EmptyAction.ShowUpcoming) onOpenUpcoming() },
            )
            state.elsewhere.forEach { other ->
                TextButton(onClick = { viewModel.switchTo(other.id) }) {
                    Text(
                        pluralStringResource(
                            R.plurals.tasks_open_in_vault,
                            other.count,
                            other.count,
                            other.label,
                        ),
                    )
                }
            }
        }
        return
    }

    TaskList(
        groups = state.groups,
        canWrite = state.canWrite,
        today = LocalDate.now(),
        onComplete = { viewModel.complete(it) },
        onReschedule = { row, date -> viewModel.reschedule(row, date) },
        onRemind = { row, at -> remind(row, at) },
        reminded = { row -> TaskReminders.keyOf(row.vaultId, row.notePath, row.text) in remindedKeys },
        onOpen = { onOpenNote(it.noteId) },
        modifier = Modifier.weight(1f),
        menu = menu,
        onOpenBlocker = openBlocker,
        // The day, above the whole vault's tasks; a list filtered to one
        // file is about that file, not the day.
        header =
            if (state.selectedPath == null) {
                {
                    Column {
                        TodayCard(today, TodayCounts.of(state.groups, state.statuses))
                        TodayTimeline(
                            calendar = today,
                            tasks = state.groups.flatMap { it.rows },
                            canWrite = state.canWrite,
                            onComplete = { viewModel.complete(it) },
                            onOpen = { onOpenHeading(it.noteId, it.section.takeIf(String::isNotBlank)) },
                        )
                    }
                }
            } else {
                null
            },
    )
}

/** Today, Ready and Waiting: the day's list, what can be done now, and what waits on someone. */
@Composable
private fun ViewTabs(
    view: TaskView,
    onShow: (TaskView) -> Unit,
) {
    PrimaryTabRow(selectedTabIndex = view.ordinal) {
        TaskView.entries.forEach { tab ->
            Tab(
                selected = tab == view,
                onClick = { onShow(tab) },
                text = {
                    Text(
                        stringResource(
                            when (tab) {
                                TaskView.TODAY -> R.string.tasks_view_today
                                TaskView.READY -> R.string.tasks_view_ready
                                TaskView.WAITING -> R.string.tasks_view_waiting
                            },
                        ),
                    )
                },
            )
        }
    }
}

/**
 * What a held task's menu offers of its work items, and what each row shows
 * beyond its text ([marks], by the task's id). A null action is one the
 * vault cannot be written for.
 */
internal class TaskMenuWork(
    val marks: Map<Long, TaskMarks> = emptyMap(),
    val onAddId: ((TaskRow) -> Unit)? = null,
    val onBlockedBy: ((TaskRow) -> Unit)? = null,
    val onDetails: ((TaskRow) -> Unit)? = null,
)

/**
 * The Ready or the Waiting list (`work-items.md` in notes-linux's
 * `docs/specs/`, section 6), by note and heading or by whom the tasks wait
 * for, with the same rows and held-row sheet as the day's list.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WorkTaskList(
    groups: List<WorkListGroup>,
    waiting: Boolean,
    canWrite: Boolean,
    today: LocalDate,
    onComplete: (TaskRow) -> Unit,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    onOpen: (TaskRow) -> Unit,
    modifier: Modifier = Modifier,
    menu: TaskMenuWork = TaskMenuWork(),
    onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
    loading: Boolean = false,
    /** What the list says when it has no group: the place's empty state. */
    empty: @Composable () -> Unit = {},
) {
    // Nothing is said until the lists are worked out: an empty list read
    // first in a large vault is not true for the seconds it is on screen.
    if (loading) {
        Box(modifier.fillMaxSize())
        return
    }
    if (groups.isEmpty()) {
        Box(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) { empty() }
        return
    }
    var moving by remember { mutableStateOf<TaskRow?>(null) }
    moving?.let { row -> HeldTask(row, today, canWrite, menu, onReschedule) { moving = null } }
    val someone = stringResource(R.string.tasks_waiting_someone)
    LazyColumn(modifier) {
        groups.forEach { group ->
            stickyHeader(key = "group-${group.key}") {
                GroupHeader(group.title ?: someone, group.subtitle, group.rows.size)
            }
            items(group.rows, key = { "${group.key}-${it.id}" }) { row ->
                TaskRowView(
                    row = row,
                    bucket = TaskBuckets.of(row.actionableOn, today),
                    onComplete = if (canWrite) ({ onComplete(row) }) else null,
                    onReschedule = { moving = row },
                    onClick = { onOpen(row) },
                    marks = menu.marks[row.id],
                    onOpenBlocker = onOpenBlocker,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }
}

/** A held row's sheet: move it, and its work items. */
@Composable
private fun HeldTask(
    row: TaskRow,
    today: LocalDate,
    canWrite: Boolean,
    menu: TaskMenuWork,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    onRemind: ((TaskRow, LocalDateTime) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    RescheduleSheet(
        today = today,
        onChoose = { date ->
            onDismiss()
            onReschedule(row, date)
        },
        onDismiss = onDismiss,
        canMove = canWrite,
        onRemind =
            onRemind?.let { remind ->
                { at: LocalDateTime ->
                    onDismiss()
                    remind(row, at)
                }
            },
        filed = row.actionableOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        extra = {
            TaskWorkChoices(
                id = menu.marks[row.id]?.id,
                onAddId = menu.onAddId?.let { add -> { add(row) } },
                onBlockedBy = menu.onBlockedBy?.let { block -> { block(row) } },
                onDetails = menu.onDetails?.let { details -> { details(row) } },
                onDone = onDismiss,
            )
        },
    )
}

@Composable
private fun GroupHeader(
    title: String,
    subtitle: String?,
    count: Int,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = listOfNotNull(title, subtitle).joinToString(" › "),
                style = MaterialTheme.typography.labelLarge.inScript(),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The grouped list itself, and the sheet a held row opens.
 *
 * Apart from the screen so it can be driven without a view model: the thing
 * worth testing is that holding a row and choosing a day hands back that row
 * and that day, and [today] is a parameter so the day is one the test knows.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TaskList(
    groups: List<TaskGroup>,
    canWrite: Boolean,
    today: LocalDate,
    onComplete: (TaskRow) -> Unit,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    onOpen: (TaskRow) -> Unit,
    modifier: Modifier = Modifier,
    onRemind: ((TaskRow, LocalDateTime) -> Unit)? = null,
    /** Whether a task has a reminder waiting, to draw its bell. */
    reminded: (TaskRow) -> Boolean = { false },
    /** Drawn above the groups, scrolling with them. */
    header: (@Composable () -> Unit)? = null,
    menu: TaskMenuWork = TaskMenuWork(),
    onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
) {
    var moving by remember { mutableStateOf<TaskRow?>(null) }

    moving?.let { row -> HeldTask(row, today, canWrite, menu, onReschedule, onRemind) { moving = null } }

    LazyColumn(modifier) {
        header?.let { item(key = "header") { it() } }
        groups.forEach { group ->
            stickyHeader(key = "header-${group.bucket.name}") {
                BucketHeader(group.bucket, group.rows.size)
            }
            items(group.rows, key = { it.id }) { row ->
                // The same gate as the checkbox: offered only where the
                // vault can be pushed to and an author is set.
                val complete: (() -> Unit)? = if (canWrite) ({ onComplete(row) }) else null
                // A reminder is kept on the phone and needs no write, so a
                // held row opens the sheet wherever there is one to set.
                val reschedule: (() -> Unit)? = if (canWrite || onRemind != null) ({ moving = row }) else null
                TaskRowView(
                    row = row,
                    bucket = group.bucket,
                    onComplete = complete,
                    onReschedule = reschedule,
                    onClick = { onOpen(row) },
                    reminded = reminded(row),
                    marks = menu.marks[row.id],
                    onOpenBlocker = onOpenBlocker,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }
}

@Composable
private fun BucketHeader(
    bucket: TaskBucket,
    count: Int,
) {
    // Opaque rather than translucent: it scrolls over the rows beneath it, and
    // a see-through header over a list of text is unreadable.
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = bucket.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = bucket.accent(Accents),
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TaskRowView(
    row: TaskRow,
    bucket: TaskBucket,
    onComplete: (() -> Unit)?,
    onReschedule: (() -> Unit)?,
    onClick: () -> Unit,
    reminded: Boolean = false,
    marks: TaskMarks? = null,
    onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            // Held rather than tapped: a tap opens the note, as it always has,
            // and moving a task is the thing you do to fifty of them in a row.
            .combinedClickable(
                onClick = onClick,
                onLongClick = onReschedule,
                onLongClickLabel = onReschedule?.let { stringResource(R.string.reschedule_action) },
            ).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LucideGlyph(
            name =
                when {
                    row.state != IN_PROGRESS -> "square"
                    LocalTaskStatuses.current.of(row.symbol).type == StatusType.ON_HOLD -> "square-pause"
                    else -> "square-dot"
                },
            modifier =
                Modifier
                    .padding(top = 2.dp)
                    // The box is the affordance, not the row: tapping the text
                    // opens the note, which is what it has always done, and a
                    // list where a stray tap ticks something off is a list
                    // nobody trusts.
                    .then(
                        onComplete?.let { complete ->
                            Modifier
                                .semantics { toggleableState = ToggleableState.Off }
                                .clickable(
                                    onClickLabel = stringResource(R.string.task_complete_action),
                                    role = Role.Checkbox,
                                    onClick = complete,
                                ).padding(CHECKBOX_TAP)
                        } ?: Modifier,
                    ),
            tint = if (row.state == IN_PROGRESS) Accents.blue else MaterialTheme.colorScheme.onSurfaceVariant,
            contentDescription =
                stringResource(
                    if (row.state ==
                        IN_PROGRESS
                    ) {
                        R.string.task_state_in_progress
                    } else {
                        R.string.task_state_open
                    },
                ),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AutoDirection(row.text) {
                Text(
                    text = row.text,
                    style = MaterialTheme.typography.bodyMedium.inScript(),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val status = LocalTaskStatuses.current.of(row.symbol)
            if (!status.isDefault) TaskStatusBadge(status.name)
            row.reason?.let { TaskReasonLine(it) }
            TaskWorkLine(marks, onOpenBlocker = onOpenBlocker)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Where it came from, because the same task text turns up under
                // several projects and the file is what disambiguates it.
                Text(
                    text = listOfNotNull(row.noteTitle, row.section.takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                row.actionableOn?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.labelSmall,
                        color = bucket.accent(Accents),
                    )
                }
                if (reminded) {
                    LucideGlyph(
                        "bell",
                        size = 12.dp,
                        tint = Accents.orange,
                        modifier = Modifier.align(Alignment.CenterVertically),
                        contentDescription = stringResource(R.string.task_reminder_set),
                    )
                }
            }
        }
    }
}

private const val IN_PROGRESS = "IN_PROGRESS"

private fun TaskBucket.accent(accents: AccentColors): Color =
    when (this) {
        TaskBucket.OVERDUE -> accents.red
        TaskBucket.TODAY -> accents.orange
        TaskBucket.TOMORROW -> accents.vividYellow
        TaskBucket.THIS_WEEK -> accents.springGreen
        TaskBucket.LATER -> accents.blue
        TaskBucket.UNDATED -> accents.grey
    }

/**
 * Narrows the list to one file.
 *
 * The vault this was built for keeps tasks in a file per context -- one for
 * each job, one for the flat, one for the course -- so filtering by file is
 * filtering by which part of a life is being looked at. The count beside each
 * name is what makes it possible to choose without opening them one by one.
 */
@Composable
private fun SourceFilter(
    state: TasksUiState,
    viewModel: TasksViewModel,
) {
    var open by remember { mutableStateOf(false) }
    val chosen = state.sources.firstOrNull { it.path == state.selectedPath }

    Box {
        TextButton(onClick = { open = true }) {
            Text(
                text = chosen?.name ?: stringResource(R.string.tasks_all_files),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = FILTER_LABEL_WIDTH),
            )
            LucideGlyph("chevron-down", size = 16.dp, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tasks_all_files)) },
                onClick = {
                    viewModel.filterBy(null)
                    open = false
                },
                trailingIcon = {
                    Text(
                        state.sources.sumOf { it.count }.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            HorizontalDivider()
            state.sources.forEach { source ->
                DropdownMenuItem(
                    text = {
                        Text(
                            source.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = FILTER_MENU_WIDTH),
                        )
                    },
                    onClick = {
                        viewModel.filterBy(source.path)
                        open = false
                    },
                    trailingIcon = {
                        Text(
                            source.count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
        }
    }
}

private val FILTER_LABEL_WIDTH = 120.dp
private val FILTER_MENU_WIDTH = 220.dp

/** Widens the checkbox to something a thumb can hit without opening the note. */
private val CHECKBOX_TAP = 6.dp

/** What the header says the view on screen holds (`redesign.md`, section 12.3). */
private fun TasksUiState.summary(calendar: TodayCalendar): PageHeader.Page =
    when (view) {
        TaskView.TODAY -> {
            val counts = TodayCounts.of(groups, statuses)
            PageHeader.Page.Today(
                date = LocalDate.now(),
                meetings = calendar.today?.meetings?.size ?: 0,
                overdue = counts.overdue,
                due = counts.due,
                free = calendar.today?.free?.takeIf { it != FREE_NONE },
            )
        }
        TaskView.READY ->
            PageHeader.Page.Ready(
                ready.sumOf {
                    it.rows.size
                },
                ready.mapNotNull { it.rows.firstOrNull()?.notePath }.distinct().size,
            )
        TaskView.WAITING ->
            PageHeader.Page.Waiting(
                waitingOn.sumOf { it.rows.size },
                waitingOn.count { it.title != null },
            )
    }

/** The calendar's word for a day with no free time left. */
private const val FREE_NONE = "none"

package me.parham1995.notes.feature.tasks

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.TaskBucket
import me.parham1995.notes.data.TaskBuckets
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.WriteSettings
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskTime
import me.parham1995.notes.ui.AddTaskDialog
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.FocusChips
import me.parham1995.notes.ui.LocalTaskStatuses
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.RelativeDayText
import me.parham1995.notes.ui.RescheduleSheet
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.TaskDayLine
import me.parham1995.notes.ui.TaskReasonLine
import me.parham1995.notes.ui.TaskStatusBadge
import me.parham1995.notes.ui.TaskWorkChoices
import me.parham1995.notes.ui.TaskWorkLine
import me.parham1995.notes.ui.TaskWorkSheet
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.relativeDay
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
    /** A note at a heading: the nearest place to the task's line. */
    onOpenHeading: (Long, String?) -> Unit,
    onOpenUpcoming: () -> Unit = {},
    viewModel: TasksViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scheduledDays by viewModel.scheduledDays.collectAsStateWithLifecycle(WriteSettings.DEFAULT_SCHEDULED_DAYS)
    val snackbar = remember { SnackbarHostState() }
    var adding by remember { mutableStateOf(false) }

    SaidEffect(state.said, snackbar, onUndo = viewModel::undo, onShown = viewModel::dismissMessage)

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
            onAdd = viewModel::addTask,
            areas = state.places.areas.areas,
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
                        if (state.view ==
                            TaskView.WAITING
                        ) {
                            R.string.tasks_view_waiting
                        } else {
                            R.string.tasks_view_ready
                        },
                    ),
                summary =
                    if (state.loading) {
                        null
                    } else {
                        listOfNotNull(
                            summaryOf(state.summary()),
                            state.places.focusName,
                        ).joinToString(" · ")
                    },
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
                onClearTime = if (state.canWrite) ({ row -> viewModel.clearTime(row) }) else null,
            )
        // A column, not two things side by side in the scaffold's box.
        Column(Modifier.fillMaxSize().padding(padding)) {
            TasksSegments(state.view, onShow = viewModel::show)
            FocusChips(state.places.areas.areas, state.places.focus, onFocus = viewModel::setFocus)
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
                    val narrowed =
                        state.places.focusName?.let { EmptyStates.narrowed(it, state.emptyUnfocused) }
                    EmptyStateView(
                        when {
                            narrowed != null -> narrowed
                            state.view == TaskView.READY ->
                                EmptyStates.ready(
                                    state.waitingOn.sumOf { it.rows.size },
                                    state.nextStart,
                                    LocalDate.now(),
                                )
                            else -> EmptyStates.waiting(state.statuses.onHold?.symbol, writable)
                        },
                        onAction = { action ->
                            when (action) {
                                EmptyAction.ShowUpcoming -> onOpenUpcoming()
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
    /** Clear Time (`day-planning.md` §3.7), offered for a task whose text starts with a time. */
    val onClearTime: ((TaskRow) -> Unit)? = null,
)

/**
 * The Ready or the Waiting list (`work-items.md` in daftar-linux's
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
            stickyHeader(key = "group-${group.key}", contentType = "header") {
                SectionHeader(
                    listOfNotNull(group.title ?: someone, group.subtitle).joinToString(" › "),
                    count = group.rows.size,
                )
            }
            items(group.rows, key = { "${group.key}-${it.id}" }, contentType = { "task" }) { row ->
                SwipeableTask(
                    enabled = canWrite,
                    onComplete = { onComplete(row) },
                    onPush = { onReschedule(row, today.plusDays(1)) },
                ) {
                    TaskRowView(
                        row = row,
                        today = today,
                        onComplete = if (canWrite) ({ onComplete(row) }) else null,
                        onReschedule = { moving = row },
                        onClick = { onOpen(row) },
                        marks = menu.marks[row.id],
                        onOpenBlocker = onOpenBlocker,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }
}

/**
 * A task row's swipes (the redesign's wave 2 task gestures on the phone):
 * towards the end completes it, towards the start pushes it to tomorrow;
 * each is an ordinary write, so its snackbar offers Undo. The row springs
 * back, since the list moves it when the write lands. Nothing swipes where
 * the vault cannot be written.
 */
@Composable
internal fun SwipeableTask(
    enabled: Boolean,
    onComplete: () -> Unit,
    onPush: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    val state = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            // Only while a row is being swiped: at rest the wash showed
            // through every row, and its icon was read out with each one.
            if (state.dismissDirection == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (toEnd) {
                            Accents.springGreen.copy(
                                alpha = SWIPE_WASH,
                            )
                        } else {
                            Accents.orange.copy(alpha = SWIPE_WASH)
                        },
                    ).padding(horizontal = 24.dp),
                horizontalArrangement = if (toEnd) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LucideGlyph(
                    if (toEnd) "check" else "calendar-arrow-up",
                    contentDescription =
                        stringResource(
                            if (toEnd) R.string.task_complete_action else R.string.reschedule_tomorrow,
                        ),
                )
            }
        },
        onDismiss = { direction ->
            when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> onComplete()
                SwipeToDismissBoxValue.EndToStart -> onPush()
                SwipeToDismissBoxValue.Settled -> Unit
            }
            scope.launch { state.reset() }
        },
    ) {
        // The row is opaque, so the swipe's wash is seen only where the row has moved off it.
        Surface(color = MaterialTheme.colorScheme.background) { content() }
    }
}

private const val SWIPE_WASH = 0.35f

/** A held row's sheet: move it, and its work items. */
@Composable
internal fun HeldTask(
    row: TaskRow,
    today: LocalDate,
    canWrite: Boolean,
    menu: TaskMenuWork,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    onRemind: ((TaskRow, LocalDateTime) -> Unit)? = null,
    /** Today's Move to Today for a slipped task (`redesign.md`, section 7.3); null elsewhere. */
    onMoveToToday: ((TaskRow) -> Unit)? = null,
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
        about = { TaskDayLine(row, Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) },
        filed = row.actionableOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        extra = {
            Column {
                if (canWrite && onMoveToToday != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onMoveToToday(row)
                        },
                    ) { Text(stringResource(R.string.today_move_to_today)) }
                }
                val clear = menu.onClearTime
                if (clear != null && TaskTime.parse(row.text) != null) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            clear(row)
                        },
                    ) { Text(stringResource(R.string.task_clear_time)) }
                }
                TaskWorkChoices(
                    id = menu.marks[row.id]?.id,
                    onAddId = menu.onAddId?.let { add -> { add(row) } },
                    onBlockedBy = menu.onBlockedBy?.let { block -> { block(row) } },
                    onDetails = menu.onDetails?.let { details -> { details(row) } },
                    onDone = onDismiss,
                )
            }
        },
    )
}

@Composable
internal fun TaskRowView(
    row: TaskRow,
    today: LocalDate,
    onComplete: (() -> Unit)?,
    onReschedule: (() -> Unit)?,
    onClick: () -> Unit,
    reminded: Boolean = false,
    marks: TaskMarks? = null,
    onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
    /** A mark in front of the text: Today's half circle of a task in progress. */
    lead: (@Composable () -> Unit)? = null,
) {
    // The whole row reads the way its text does: a Persian task has its box
    // on the right, where its line starts, and its day at the left.
    AutoDirection(row.text) {
        TaskRowContent(row, today, onComplete, onReschedule, onClick, reminded, marks, onOpenBlocker, lead)
    }
}

@Composable
private fun TaskRowContent(
    row: TaskRow,
    today: LocalDate,
    onComplete: (() -> Unit)?,
    onReschedule: (() -> Unit)?,
    onClick: () -> Unit,
    reminded: Boolean,
    marks: TaskMarks?,
    onOpenBlocker: ((WorkTaskRow) -> Unit)?,
    lead: (@Composable () -> Unit)?,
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
            TitleAndDay(
                title = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        lead?.let { mark -> Box(Modifier.padding(top = 4.dp)) { mark() } }
                        Text(
                            text = row.text.inPersianFont(),
                            style = MaterialTheme.typography.bodyMedium.inScript(),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                day = { row.actionableOn?.let { TaskDay(it, row, today) } },
            )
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

/** A row's day in words. The error colour is for a due day that has passed; a slipped one is quiet. */
@Composable
private fun TaskDay(
    day: String,
    row: TaskRow,
    today: LocalDate,
) {
    val relative = remember(day, today, row.due) { relativeDay(day, today, due = row.due != null) }
    val bucket = TaskBuckets.of(day, today)
    RelativeDayText(
        day = day,
        relative = relative,
        task = row.text,
        rule = row.recurring,
        today = today,
        style = MaterialTheme.typography.labelMedium.inScript(),
        color =
            if (bucket == TaskBucket.OVERDUE && relative?.isLate != true) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                bucket.accent(Accents)
            },
    )
}

/**
 * A task's text with its day at the end of the text's first line, on one
 * baseline. The day goes under the text instead where it would take more
 * than [DAY_SHARE] of the row -- a large text size on a narrow phone -- and
 * leave the text a word a line.
 */
@Composable
internal fun TitleAndDay(
    title: @Composable () -> Unit,
    day: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(title, day),
        modifier = modifier.fillMaxWidth(),
    ) { (titles, days), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val end = days.firstOrNull()?.measure(loose)
        val gap = DAY_GAP.roundToPx()
        val beside = end != null && end.width <= constraints.maxWidth * DAY_SHARE
        val room = if (end != null && beside) constraints.maxWidth - end.width - gap else constraints.maxWidth
        val text = titles.first().measure(loose.copy(maxWidth = room.coerceAtLeast(0)))
        if (end == null || !beside) {
            layout(constraints.maxWidth, text.height + (end?.height ?: 0)) {
                text.placeRelative(0, 0)
                end?.placeRelative(0, text.height)
            }
        } else {
            val line = maxOf(text[FirstBaseline], end[FirstBaseline])
            val down = line - end[FirstBaseline]
            val textDown = line - text[FirstBaseline]
            layout(constraints.maxWidth, maxOf(textDown + text.height, down + end.height)) {
                text.placeRelative(0, textDown)
                end.placeRelative(constraints.maxWidth - end.width, down)
            }
        }
    }
}

private val DAY_GAP = 12.dp
private const val DAY_SHARE = 0.3f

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
private fun TasksUiState.summary(): PageHeader.Page =
    if (view == TaskView.WAITING) {
        PageHeader.Page.Waiting(waitingOn.sumOf { it.rows.size }, waitingOn.count { it.title != null })
    } else {
        PageHeader.Page.Ready(
            ready.sumOf {
                it.rows.size
            },
            ready.mapNotNull { it.rows.firstOrNull()?.notePath }.distinct().size,
        )
    }

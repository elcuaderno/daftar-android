package me.parham1995.notes.feature.board

import android.content.ClipData
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.WriteSettings
import me.parham1995.notes.data.database.QueryTaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.feature.create.CreationViewModel
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyState
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.markdown.RelativeDay
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.ui.AddTaskDialog
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.RelativeDayText
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.TaskDayLine
import me.parham1995.notes.ui.TaskReasonDialog
import me.parham1995.notes.ui.TaskReasonLine
import me.parham1995.notes.ui.TaskStatusBadge
import me.parham1995.notes.ui.TaskWorkLine
import me.parham1995.notes.ui.TaskWorkSheet
import me.parham1995.notes.ui.WaitingForDialog
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.relativeDay
import me.parham1995.notes.ui.summaryOf
import me.parham1995.notes.ui.text
import me.parham1995.notes.ui.theme.Accents
import me.parham1995.notes.ui.theme.wash
import java.time.LocalDate
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * The active vault's tasks on a board, as the Mac app draws them: by status,
 * by day or by file, a column each, side by side.
 *
 * A phone cannot drag a card across a screen it can only show one column of,
 * so a held card offers "Move to …" for every column it can go to instead.
 * What a move writes is the board's rule ([TaskBoard]) through the one write
 * path there is; a vault the app cannot push to shows the board and offers
 * neither the menu nor the checkbox.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardScreen(
    /** Back, when pushed over another screen; null in the Tasks tab, which is a place of its own. */
    onBack: (() -> Unit)?,
    onOpenNote: (noteId: Long, heading: String?) -> Unit,
    viewModel: BoardViewModel = hiltViewModel(),
    /** Drawn under the top bar: the Tasks segments and the focus, in the Tasks tab. */
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // The empty board's New task: the creation commands' own form.
    val creation: CreationViewModel = hiltViewModel()
    val creating by creation.state.collectAsStateWithLifecycle()
    val scheduledDays by creation.scheduledDays.collectAsStateWithLifecycle(WriteSettings.DEFAULT_SCHEDULED_DAYS)
    var adding by remember { mutableStateOf(false) }
    if (adding && state.sources.isNotEmpty()) {
        AddTaskDialog(
            files = state.sources.map { it.name to it.path },
            initialPath = state.sources.first().path,
            sectionsOf = { creating.sectionsByPath[it].orEmpty() },
            onDismiss = { adding = false },
            scheduledDays = scheduledDays,
            onAdd = creation::addTask,
        )
    }
    val added = creating.message?.text()
    LaunchedEffect(added) {
        added?.let {
            snackbar.showSnackbar(it)
            creation.dismissMessage()
        }
    }

    SaidEffect(state.said, snackbar, onUndo = viewModel::undo, onShown = viewModel::dismissMessage)

    state.form?.let { form ->
        TaskWorkSheet(form, viewModel.taskWork, onDismiss = viewModel::closeForm, blocking = state.formBlocking)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                PageTopBar(
                    title = stringResource(R.string.board_title),
                    summary =
                        if (state.loading) {
                            null
                        } else {
                            listOfNotNull(summaryOf(state.summary()), state.places.focusName).joinToString(" · ")
                        },
                    navigationIcon = {
                        onBack?.let { back ->
                            IconButton(onClick = back) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.action_back),
                                )
                            }
                        }
                    },
                    actions = {
                        if (state.sources.size > 1) NoteFilter(state, viewModel::filterBy)
                    },
                )
                header?.invoke()
            }
        },
    ) { padding ->
        // A column, not two things side by side in the scaffold's box.
        Column(Modifier.fillMaxSize().padding(padding)) {
            BoardControls(
                grouping = state.grouping,
                allClosed = state.allClosed,
                onGroup = viewModel::groupBy,
                onAllClosed = viewModel::showAllClosed,
            )
            val empty = if (state.loading) null else state.emptyState()
            if (empty != null) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        empty,
                        onAction = { action ->
                            when (action) {
                                EmptyAction.ShowAllNotes -> viewModel.filterBy(null)
                                EmptyAction.NewTask -> adding = true
                                else -> Unit
                            }
                        },
                    )
                }
            } else if (!state.loading) {
                BoardColumns(
                    columns = state.columns,
                    canWrite = state.canWrite,
                    today = LocalDate.now(),
                    onMove = { row, drop -> viewModel.move(row, drop) },
                    onToggle = { viewModel.toggle(it) },
                    onOpen = { row -> onOpenNote(row.noteId, row.section.takeIf { it.isNotBlank() }) },
                    modifier = Modifier.weight(1f),
                    statuses = state.statuses,
                    onSetStatus = { row, status, reason -> viewModel.setStatus(row, status, reason) },
                    onSetReason = { row, reason -> viewModel.setReason(row, reason) },
                    onHold = { row, status, who -> viewModel.hold(row, status, who) },
                    work =
                        BoardWork(
                            marks = state.marks,
                            onAddId = { viewModel.taskWork.addId(it.toTaskRow()) },
                            onBlockedBy = { viewModel.edit(it, blocking = true) },
                            onDetails = { viewModel.edit(it) },
                            onOpenBlocker = { onOpenNote(it.noteId, it.section.takeIf(String::isNotBlank)) },
                        ),
                )
            }
        }
    }
}

/** The grouping, and for the status board whether every closed task shows. */
@Composable
internal fun BoardControls(
    grouping: TaskBoard.Grouping,
    allClosed: Boolean,
    onGroup: (TaskBoard.Grouping) -> Unit,
    onAllClosed: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val groupings = TaskBoard.Grouping.entries
        SingleChoiceSegmentedButtonRow {
            groupings.forEachIndexed { index, by ->
                SegmentedButton(
                    selected = by == grouping,
                    onClick = { onGroup(by) },
                    shape = SegmentedButtonDefaults.itemShape(index, groupings.size),
                    icon = {},
                    label = { Text(stringResource(by.label())) },
                )
            }
        }
        if (grouping == TaskBoard.Grouping.STATUS) {
            FilterChip(
                selected = allClosed,
                onClick = { onAllClosed(!allClosed) },
                label = { Text(stringResource(R.string.board_all_closed)) },
                leadingIcon = { LucideGlyph("archive", size = 16.dp) },
            )
        }
    }
}

/**
 * The columns themselves, and the menu a held card opens.
 *
 * Apart from the screen so it can be driven without a view model: what is
 * worth testing is that holding a card and choosing a column hands back that
 * card and that column's move.
 *
 * With [onSetStatus], the menu also lists every status of the vault by name
 * and symbol, and anything that cancels -- a cancelled-typed status, the
 * Cancelled column -- asks for the reason first. With [onSetReason] it offers
 * to write, change or clear the reason, whatever the status.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BoardColumns(
    columns: List<TaskBoard.Column<QueryTaskRow>>,
    canWrite: Boolean,
    today: LocalDate,
    onMove: (QueryTaskRow, TaskBoard.Drop) -> Unit,
    onToggle: (QueryTaskRow) -> Unit,
    onOpen: (QueryTaskRow) -> Unit,
    modifier: Modifier = Modifier,
    statuses: TaskStatuses = TaskStatuses.DEFAULT,
    onSetStatus: ((QueryTaskRow, Char, String?) -> Unit)? = null,
    onSetReason: ((QueryTaskRow, String) -> Unit)? = null,
    /** An on-hold status set, with whom the task waits for, which a move to one asks first. */
    onHold: ((QueryTaskRow, Char, String) -> Unit)? = null,
    work: BoardWork = BoardWork(),
) {
    val targets = columns.filter { it.drop != null }
    val listState = rememberLazyListState()
    val drag = remember { BoardDrag() }
    drag.accepts = { id -> canWrite && targets.any { it.id == id } }
    // A drop that has to ask first: the reason for a cancel, whom an on-hold task waits for.
    var asking by remember { mutableStateOf<Pair<QueryTaskRow, DropAsk>?>(null) }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(drag.hovered) {
        if (drag.hovered != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    var board by remember { mutableStateOf(Rect.Zero) }
    val edge = with(LocalDensity.current) { DRAG_EDGE.toPx() }
    // Held near a side, the board scrolls the next column in under the card.
    LaunchedEffect(drag.row != null) {
        fun step() =
            when {
                drag.row == null -> 0f
                drag.at.x < board.left + edge -> -DRAG_SCROLL
                drag.at.x > board.right - edge -> DRAG_SCROLL
                else -> 0f
            }
        while (drag.row != null) {
            // Asleep until the finger reaches a side; a frame at a time while it is there.
            snapshotFlow { drag.row == null || step() != 0f }.first { it }
            val by = step()
            if (by == 0f) continue
            listState.scrollBy(by)
            drag.settle()
            withFrameMillis {}
        }
    }
    asking?.let { (row, ask) ->
        when (ask) {
            is DropAsk.Reason ->
                TaskReasonDialog(
                    current = row.facts(statuses).reason,
                    cancelling = true,
                    onDismiss = { asking = null },
                    onConfirm = { reason ->
                        asking = null
                        onSetStatus?.invoke(row, ask.status, reason)
                    },
                )
            is DropAsk.Waiting ->
                WaitingForDialog(
                    current = work.marks[row.id]?.waitingValue,
                    onDismiss = { asking = null },
                    onConfirm = { who ->
                        asking = null
                        onHold?.invoke(row, ask.status, who)
                    },
                )
            DropAsk.Move -> Unit
        }
    }
    val dropped: () -> Unit = {
        drag.end()?.let { (row, id) ->
            val drop = targets.firstOrNull { it.id == id }?.drop
            if (drop != null) {
                when (val ask = askBeforeDrop(drop, statuses, onSetStatus != null, onHold != null)) {
                    DropAsk.Move -> onMove(row, drop)
                    else -> asking = row to ask
                }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().onGloballyPositioned { board = it.boundsInWindow() }) {
        val columnWidth = min(maxWidth * COLUMN_SHARE, COLUMN_MAX)
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            // One column at a time, as a phone shows them.
            flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Start),
        ) {
            items(columns, key = { it.id }) { column ->
                // A column scrolled out of the list is no place to drop on.
                DisposableEffect(column.id) { onDispose { drag.columns.remove(column.id) } }
                val color = columnColor(column)
                val title = column.label()
                val hovered = drag.hovered == column.id
                Column(
                    Modifier
                        // A share of the board, held to the cap: a fill after the
                        // cap ignored it, and a tablet's columns were each 86% of
                        // the window.
                        .width(columnWidth)
                        .fillMaxHeight()
                        .onGloballyPositioned { drag.columns[column.id] = it.boundsInWindow() }
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            color.wash(MaterialTheme.colorScheme.background, if (hovered) DROP_WASH else COLUMN_WASH),
                        ).border(
                            if (hovered) 2.dp else 0.dp,
                            if (hovered) color else Color.Transparent,
                            RoundedCornerShape(16.dp),
                        ).padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ColumnHeader(title, column.tasks.size, color)
                    if (column.tasks.isEmpty()) {
                        Text(
                            stringResource(R.string.board_column_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Keyed by where the task is: its row id changes with every
                        // write to its note, and a new key would close a dialog
                        // the card has open, with what was typed in it.
                        items(column.tasks, key = { "${it.noteId}:${it.line}" }, contentType = { "card" }) { row ->
                            // Every column it could go to but the one it is in.
                            val moves = if (canWrite) targets.filter { it.id != column.id } else emptyList()
                            BoardCard(
                                row = row,
                                color = color,
                                today = today,
                                moves = moves.map { it.label() to it.drop!! },
                                onMove = { drop -> onMove(row, drop) },
                                onToggle = if (canWrite) ({ onToggle(row) }) else null,
                                onOpen = { onOpen(row) },
                                statuses = statuses,
                                onSetStatus =
                                    onSetStatus?.takeIf { canWrite }?.let { set ->
                                        { s, r -> set(row, s, r) }
                                    },
                                onSetReason = onSetReason?.takeIf { canWrite }?.let { set -> { r -> set(row, r) } },
                                onHold = onHold?.takeIf { canWrite }?.let { hold -> { s, who -> hold(row, s, who) } },
                                work = work,
                                canWrite = canWrite,
                                dragging = drag.row?.let { it.noteId == row.noteId && it.line == row.line } == true,
                                grip =
                                    if (moves.isEmpty()) {
                                        null
                                    } else {
                                        CardGrip(
                                            onStart = { finger -> drag.start(row, column.id, finger) },
                                            onMove = drag::move,
                                            onEnd = dropped,
                                            onCancel = drag::cancel,
                                        )
                                    },
                            )
                        }
                    }
                }
            }
        }
        drag.row?.let { row -> DragGhost(row, drag.at - board.topLeft) }
    }
}

/** What a card's grip reports as it is dragged: where it started in the window, each move, and how it ended. */
internal class CardGrip(
    val onStart: (Offset) -> Unit,
    val onMove: (Offset) -> Unit,
    val onEnd: () -> Unit,
    val onCancel: () -> Unit,
)

/** The card under the finger while it is dragged: its words on a raised surface. */
@Composable
private fun DragGhost(
    row: QueryTaskRow,
    finger: Offset,
) {
    val density = LocalDensity.current
    val width = with(density) { GHOST_WIDTH.toPx() }
    val lift = with(density) { GHOST_LIFT.toPx() }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(11.dp),
        shadowElevation = 8.dp,
        modifier =
            Modifier
                .offset { IntOffset((finger.x - width / 2).roundToInt(), (finger.y - lift).roundToInt()) }
                .width(GHOST_WIDTH)
                .testTag(DRAG_GHOST_TAG),
    ) {
        Text(
            row.text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp),
        )
    }
}

/** A card's grip, for tests to drag by: one per card, named by its note and line. */
internal fun gripTag(row: QueryTaskRow): String = "grip:${row.noteId}:${row.line}"

internal const val DRAG_GHOST_TAG = "drag-ghost"

@Composable
private fun ColumnHeader(
    title: String,
    count: Int,
    color: Color,
) {
    Surface(
        color = color.wash(MaterialTheme.colorScheme.surfaceContainer, HEADER_WASH),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(color))
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                "$count",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier =
                    Modifier
                        .clip(CircleShape)
                        .background(color.copy(alpha = COUNT_ALPHA))
                        .padding(horizontal = 7.dp, vertical = 1.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoardCard(
    row: QueryTaskRow,
    color: Color,
    today: LocalDate,
    moves: List<Pair<String, TaskBoard.Drop>>,
    onMove: (TaskBoard.Drop) -> Unit,
    onToggle: (() -> Unit)?,
    onOpen: () -> Unit,
    statuses: TaskStatuses = TaskStatuses.DEFAULT,
    onSetStatus: ((Char, String?) -> Unit)? = null,
    onSetReason: ((String) -> Unit)? = null,
    onHold: ((Char, String) -> Unit)? = null,
    work: BoardWork = BoardWork(),
    canWrite: Boolean = false,
    /** This card is the one being dragged: it stays, faded, where it was. */
    dragging: Boolean = false,
    /** Its grip to drag it to another column; null where it cannot move. */
    grip: CardGrip? = null,
) {
    val facts = row.facts(statuses)
    val marks = work.marks[row.id]
    var menu by remember { mutableStateOf(false) }
    // The on-hold status that asks whom the task waits for first.
    var holding by remember { mutableStateOf<Char?>(null) }
    // The status a cancel is waiting on the reason for, or the reason alone
    // being edited (a null status); nothing asked when the dialog is shut.
    var asking by remember { mutableStateOf<Pair<Char?, Boolean>?>(null) }
    val pickable = onSetStatus?.let { statuses.all.filter { it.symbol != facts.status.symbol } }.orEmpty()
    val holdable = moves.isNotEmpty() || pickable.isNotEmpty() || onSetReason != null || marks?.id != null || canWrite
    Box {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(11.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .alpha(if (dragging) DRAGGED_ALPHA else 1f)
                    .combinedClickable(
                        onClick = onOpen,
                        // Held rather than dragged: the phone's way to move a card.
                        onLongClick = if (!holdable) null else ({ menu = true }),
                        onLongClickLabel = if (!holdable) null else stringResource(R.string.board_move_action),
                    ),
        ) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(color))
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // A Persian card's line starts at the right, and its box with it.
                    AutoDirection(row.text) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBox(facts.status.type, color, onToggle)
                            Text(
                                text = row.text.inPersianFont(),
                                style = MaterialTheme.typography.bodyMedium.inScript(),
                                color =
                                    if (facts.isOpen) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                textDecoration = if (facts.isOpen) null else TextDecoration.LineThrough,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            grip?.let { Grip(row, it) }
                        }
                    }
                    // A status beyond the four, by its name; the reason, quieter.
                    if (!facts.status.isDefault) TaskStatusBadge(facts.status.name)
                    facts.reason?.let { TaskReasonLine(it) }
                    TaskWorkLine(marks, onOpenBlocker = work.onOpenBlocker)
                    CardFooter(row, facts, today)
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            // The exact day, which the card says in words.
            TaskDayLine(row.toTaskRow(), Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            moves.forEach { (title, drop) ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.board_move_to, title)) },
                    onClick = {
                        menu = false
                        when (val ask = askBeforeDrop(drop, statuses, onSetStatus != null, onHold != null)) {
                            is DropAsk.Reason -> asking = ask.status to true
                            is DropAsk.Waiting -> holding = ask.status
                            DropAsk.Move -> onMove(drop)
                        }
                    },
                )
            }
            pickable.forEach { status ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.board_set_status, "${status.name} [${status.symbol}]")) },
                    onClick = {
                        menu = false
                        when {
                            status.type == StatusType.CANCELLED -> asking = status.symbol to true
                            status.type == StatusType.ON_HOLD && onHold != null -> holding = status.symbol
                            else -> onSetStatus?.invoke(status.symbol, null)
                        }
                    },
                )
            }
            if (onSetReason != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.board_edit_reason)) },
                    leadingIcon = { LucideGlyph("message-circle", size = 16.dp) },
                    onClick = {
                        menu = false
                        asking = null to false
                    },
                )
            }
            BoardWorkChoices(row, marks?.id, work.takeIf { canWrite }) { menu = false }
        }
    }
    holding?.let { status ->
        WaitingForDialog(
            current = marks?.waitingValue,
            onDismiss = { holding = null },
            onConfirm = { who ->
                holding = null
                onHold?.invoke(status, who)
            },
        )
    }
    asking?.let { (status, cancelling) ->
        TaskReasonDialog(
            current = facts.reason,
            cancelling = cancelling,
            onDismiss = { asking = null },
            onConfirm = { reason ->
                asking = null
                if (status != null) onSetStatus?.invoke(status, reason) else onSetReason?.invoke(reason)
            },
        )
    }
}

/**
 * The grip a card is dragged by: a drag that starts on it moves the card,
 * at once, with no hold first, so a hold on the card still opens its menu.
 * A screen reader moves a card from that menu; the grip is not read out.
 */
@Composable
private fun Grip(
    row: QueryTaskRow,
    grip: CardGrip,
) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    // Kept composed while it is dragged: the board scrolls its column away
    // under the finger, and a card the list let go of would end the drag.
    val pinnable = LocalPinnableContainer.current
    var pinned by remember { mutableStateOf<PinnableContainer.PinnedHandle?>(null) }

    fun unpin() {
        pinned?.release()
        pinned = null
    }
    LucideGlyph(
        "grip-vertical",
        size = 18.dp,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier
                .testTag(gripTag(row))
                .onGloballyPositioned { origin = it.positionInWindow() }
                .pointerInput(row.noteId, row.line) {
                    detectDragGestures(
                        onDragStart = { at ->
                            pinned = pinnable?.pin()
                            grip.onStart(origin + at)
                        },
                        onDrag = { change, by ->
                            change.consume()
                            grip.onMove(by)
                        },
                        onDragEnd = {
                            unpin()
                            grip.onEnd()
                        },
                        onDragCancel = {
                            unpin()
                            grip.onCancel()
                        },
                    )
                },
    )
}

/**
 * What the board's cards offer and show of their work items: each card's
 * marks by its task's id, and the menu's ID, Blocked by… and form.
 */
internal class BoardWork(
    val marks: Map<Long, TaskMarks> = emptyMap(),
    val onAddId: (QueryTaskRow) -> Unit = {},
    val onBlockedBy: (QueryTaskRow) -> Unit = {},
    val onDetails: (QueryTaskRow) -> Unit = {},
    val onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
)

/** A held card's work items: Copy ID or Add ID, Blocked by…, and the form; [work] null where nothing can be written. */
@Composable
private fun BoardWorkChoices(
    row: QueryTaskRow,
    id: String?,
    work: BoardWork?,
    onDone: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    if (id != null) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.task_copy_id)) },
            leadingIcon = { LucideGlyph("copy", size = 16.dp) },
            onClick = {
                onDone()
                scope.launch { clipboard.setClipEntry(ClipData.newPlainText("id", id).toClipEntry()) }
            },
        )
    }
    if (work == null) return
    if (id == null) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.task_add_id)) },
            leadingIcon = { LucideGlyph("fingerprint", size = 16.dp) },
            onClick = {
                onDone()
                work.onAddId(row)
            },
        )
    }
    DropdownMenuItem(
        text = { Text(stringResource(R.string.task_blocked_by_action)) },
        leadingIcon = { LucideGlyph("lock", size = 16.dp) },
        onClick = {
            onDone()
            work.onBlockedBy(row)
        },
    )
    DropdownMenuItem(
        text = { Text(stringResource(R.string.task_work_details)) },
        leadingIcon = { LucideGlyph("user", size = 16.dp) },
        onClick = {
            onDone()
            work.onDetails(row)
        },
    )
}

/** The checkbox, ticking as it does everywhere else, and only where a write can land. */
@Composable
private fun StatusBox(
    type: StatusType,
    color: Color,
    onToggle: (() -> Unit)?,
) {
    val open = !type.isClosed
    LucideGlyph(
        name =
            when (type) {
                StatusType.IN_PROGRESS -> "square-dot"
                StatusType.ON_HOLD -> "square-pause"
                StatusType.DONE -> "square-check"
                StatusType.CANCELLED, StatusType.NON_TASK -> "square-x"
                StatusType.TODO -> "square"
            },
        tint = color,
        modifier =
            Modifier
                .padding(top = 2.dp)
                .then(
                    onToggle?.let { toggle ->
                        Modifier
                            .semantics { toggleableState = if (open) ToggleableState.Off else ToggleableState.On }
                            .clickable(
                                onClickLabel =
                                    stringResource(
                                        if (open) R.string.task_complete_action else R.string.board_reopen_action,
                                    ),
                                role = Role.Checkbox,
                                onClick = toggle,
                            )
                    } ?: Modifier,
                ),
        contentDescription =
            stringResource(
                if (type == StatusType.IN_PROGRESS) {
                    R.string.task_state_in_progress
                } else {
                    R.string.task_state_open
                },
            ).takeIf { open },
    )
}

/** Note › section, then the repeat, the priority and the day. */
@Composable
private fun CardFooter(
    row: QueryTaskRow,
    facts: TaskBoard.Facts,
    today: LocalDate,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = row.noteTitle,
                style = MaterialTheme.typography.labelSmall,
                color = Accents.aqua,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (row.section.isNotBlank()) {
                Text(
                    text = "› ${row.section}",
                    style = MaterialTheme.typography.labelSmall.inScript(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        if (row.recurring != null) LucideGlyph("repeat", size = 12.dp)
        priorityMark(facts.priority)?.let { (glyph, tint) -> LucideGlyph(glyph, size = 14.dp, tint = tint) }
        facts.day?.let { day ->
            DayChip(day, row, open = facts.isOpen, today = today)
        }
    }
}

@Composable
private fun DayChip(
    day: String,
    row: QueryTaskRow,
    open: Boolean,
    today: LocalDate,
) {
    val due = row.due != null
    val relative = remember(day, today, due, open) { relativeDay(day, today, due = due && open) }
    val color =
        when {
            !open || relative == null -> Accents.grey
            // Only a due day that passed is late; a scheduled one slipped.
            relative.isLate -> Accents.red
            relative == RelativeDay.Today -> MaterialTheme.colorScheme.primary
            LocalDate.parse(day).isBefore(today) -> Accents.grey
            else -> Accents.blue
        }
    Row(
        Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = CHIP_ALPHA))
            .padding(horizontal = 5.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        LucideGlyph(if (due) "calendar" else "hourglass", size = 11.dp, tint = color)
        RelativeDayText(
            day = day,
            relative = relative,
            task = row.text,
            rule = row.recurring,
            today = today,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}

/** A Lucide glyph and its colour for a priority mark, or null for none. */
@Composable
private fun priorityMark(priority: String?): Pair<String, Color>? =
    when (priority) {
        "🔺" -> "chevrons-up" to Accents.red
        "⏫" -> "chevrons-up" to Accents.orange
        "🔼" -> "chevron-up" to Accents.vividYellow
        "🔽" -> "chevron-down" to Accents.blue
        "⏬" -> "chevrons-down" to Accents.grey
        else -> null
    }

/** The colour of a column, as the Mac app picks it; a file's from its name. */
@Composable
private fun columnColor(column: TaskBoard.Column<*>): Color =
    when (column.id) {
        "todo", "today" -> MaterialTheme.colorScheme.primary
        "doing", "week" -> Accents.blue
        "waiting" -> Accents.orange
        "done" -> Accents.springGreen
        "overdue" -> Accents.red
        "tomorrow" -> Accents.vividYellow
        "later" -> Accents.purple
        "cancelled", "none" -> Accents.grey
        else ->
            Accents.let { listOf(it.aqua, it.purple, it.pink, it.chartreuse, it.orange, it.blue) }.let { palette ->
                palette[column.title.hashCode().absoluteValue % palette.size]
            }
    }

/** A fixed column's name in the reader's language; a file column's is its note's title. */
@Composable
private fun TaskBoard.Column<*>.label(): String =
    when (id) {
        "todo" -> stringResource(R.string.board_column_todo)
        "doing" -> stringResource(R.string.board_column_doing)
        "done" -> stringResource(R.string.board_column_done)
        "cancelled" -> stringResource(R.string.board_column_cancelled)
        "waiting" -> stringResource(R.string.board_column_waiting)
        "overdue" -> stringResource(R.string.board_column_overdue)
        "today" -> stringResource(R.string.board_column_today)
        "tomorrow" -> stringResource(R.string.board_column_tomorrow)
        "week" -> stringResource(R.string.board_column_week)
        "later" -> stringResource(R.string.board_column_later)
        "none" -> stringResource(R.string.board_column_none)
        else -> title
    }

private fun TaskBoard.Grouping.label(): Int =
    when (this) {
        TaskBoard.Grouping.STATUS -> R.string.board_group_status
        TaskBoard.Grouping.DAY -> R.string.board_group_day
        TaskBoard.Grouping.FILE -> R.string.board_group_file
    }

/** Narrows the board to one note. */
@Composable
private fun NoteFilter(
    state: BoardUiState,
    onChoose: (String?) -> Unit,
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
                    onChoose(null)
                    open = false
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
                        onChoose(source.path)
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

/** Most of a phone's width, so the next column shows at the edge and says there is one. */
private const val COLUMN_SHARE = 0.86f
private val COLUMN_MAX = 340.dp
private const val COLUMN_WASH = 0.06f

/** A column with a dragged card over it, washed deeper to say it takes the drop. */
private const val DROP_WASH = 0.16f
private const val DRAGGED_ALPHA = 0.4f
private val GHOST_WIDTH = 260.dp
private val GHOST_LIFT = 28.dp

/** How near a side of the board a dragged card scrolls it, and by how much a frame. */
private val DRAG_EDGE = 40.dp
private const val DRAG_SCROLL = 18f
private const val HEADER_WASH = 0.22f
private const val COUNT_ALPHA = 0.18f
private const val CHIP_ALPHA = 0.14f
private val FILTER_LABEL_WIDTH = 120.dp
private val FILTER_MENU_WIDTH = 220.dp

/** What the board's header says it holds (`redesign.md`, section 12.3). */
internal fun BoardUiState.summary(): PageHeader.Page =
    PageHeader.Page.Board(
        open = open,
        closed = (columns.sumOf { it.tasks.size } - open).coerceAtLeast(0),
        allClosed = allClosed,
        note = selectedPath?.let { path -> sources.firstOrNull { it.path == path }?.name },
    )

/**
 * What the board says when no column has a card (`redesign.md`, section
 * 11.2): the one note chosen has no open task, or the vault has tasks and
 * none open, or none at all. Null while a column has one. The phone's board
 * has no filter field and no checklist rule, so the states for those never
 * come up here; New task is offered where a task file is there to add to.
 */
internal fun BoardUiState.emptyState(): EmptyState? {
    if (columns.any { it.tasks.isNotEmpty() }) return null
    return EmptyStates.board(
        note = selectedPath?.let { path -> sources.firstOrNull { it.path == path }?.name ?: path },
        anyTask = sources.isNotEmpty(),
        anyOpen = open > 0,
        writable = canWrite && sources.isNotEmpty(),
    )
}

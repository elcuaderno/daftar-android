package me.parham1995.notes.feature.work

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import me.parham1995.notes.R
import me.parham1995.notes.feature.create.CreationViewModel
import me.parham1995.notes.feature.create.NewNoteSheet
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.EpicBoard
import me.parham1995.notes.markdown.EpicCard
import me.parham1995.notes.markdown.EpicColumn
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.image.rememberVaultImage
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.summaryOf
import me.parham1995.notes.ui.text
import me.parham1995.notes.ui.theme.Accents
import me.parham1995.notes.ui.theme.wash
import java.time.LocalDate

/**
 * The epics as cards in columns by their status (`work-items.md` in
 * daftar-linux's `docs/specs/`, section 5.4): a column for each of the
 * vault's epic statuses, the closed ones folded into one Closed column at
 * the end until unfolded. A card opens its note; held, it offers "Move to"
 * every other status, which writes the note's `status` line.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpicsScreen(
    /** Back, when pushed over another screen; null in the Tasks tab, which is a place of its own. */
    onBack: (() -> Unit)?,
    onOpenNote: (Long) -> Unit,
    /** A note just made from the empty state's New epic note, to open in the editor. */
    onOpenNew: (Long) -> Unit = onOpenNote,
    viewModel: EpicsViewModel = hiltViewModel(),
    /** Drawn under the top bar: the Tasks segments and the focus, in the Tasks tab. */
    header: (@Composable () -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val creation: CreationViewModel = hiltViewModel()
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) {
        NewNoteSheet(
            folder = "",
            templateOf = { null },
            onDismiss = { naming = false },
            onCreate = { name ->
                naming = false
                creation.createNote("", name, EmptyStates.epicNoteText(state.statuses), onOpenNew)
            },
        )
    }
    val snackbar = remember { SnackbarHostState() }
    val creating by creation.state.collectAsStateWithLifecycle()
    SaidEffect(
        said = state.said ?: creating.message?.let { Said(it) },
        snackbar = snackbar,
        onUndo = viewModel::undo,
        onShown = {
            viewModel.dismissMessage()
            creation.dismissMessage()
        },
    )
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                PageTopBar(
                    title = stringResource(R.string.epics_title),
                    summary =
                        if (state.loading) {
                            null
                        } else {
                            summaryOf(
                                PageHeader.Page.Epics(
                                    open = state.board.columns.sumOf { it.cards.size },
                                    closed = state.board.closed.sumOf { it.cards.size },
                                ),
                            )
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
                        if (state.board.closed.isNotEmpty()) {
                            FilterChip(
                                selected = state.unfolded,
                                onClick = { viewModel.unfold(!state.unfolded) },
                                label = { Text(stringResource(R.string.epics_closed)) },
                                leadingIcon = { LucideGlyph("archive", size = 16.dp) },
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                    },
                )
                header?.invoke()
            }
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        if (state.noteIds.isEmpty()) {
            Box(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStateView(
                    EmptyStates.epics(writable = state.canWrite),
                    onAction = { if (it == EmptyAction.NewEpicNote) naming = true },
                )
            }
            return@Scaffold
        }
        // Every epic closed, and Closed folded: nothing would show but the fold.
        val closed = state.board.closed.sumOf { it.cards.size }
        if (!state.unfolded && closed > 0 && state.board.columns.all { it.cards.isEmpty() }) {
            Box(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStateView(
                    EmptyStates.epics(closed = closed, writable = state.canWrite),
                    onAction = { if (it == EmptyAction.ShowClosed) viewModel.unfold(true) },
                )
            }
            return@Scaffold
        }
        EpicColumns(
            board = state.board,
            unfolded = state.unfolded,
            statuses = state.statuses,
            today = LocalDate.now(),
            canWrite = state.canWrite,
            onOpen = { card -> state.noteIds[card.epic.path]?.let(onOpenNote) },
            onMove = viewModel::move,
            onUnfold = { viewModel.unfold(true) },
            logo = { card -> state.logos[card.epic.path]?.let { state.vaultId to it } },
            modifier = Modifier.padding(padding),
        )
    }
}

/**
 * The columns: each open status, then the closed ones, folded into one
 * column of counts unless [unfolded]. Apart from the screen so it can be
 * driven without a view model.
 */
@Composable
internal fun EpicColumns(
    board: EpicBoard,
    unfolded: Boolean,
    statuses: List<String>,
    today: LocalDate,
    canWrite: Boolean,
    onOpen: (EpicCard) -> Unit,
    onMove: (EpicCard, String) -> Unit,
    onUnfold: () -> Unit,
    modifier: Modifier = Modifier,
    logo: (EpicCard) -> Pair<Long, String>? = { null },
) {
    val listState = rememberLazyListState()
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Start),
    ) {
        val shown = board.columns + if (unfolded) board.closed else emptyList()
        items(shown, key = { it.status }) { column ->
            ColumnOfCards(column, statuses, today, canWrite, onOpen, onMove, logo)
        }
        if (!unfolded && board.closed.isNotEmpty()) {
            item(key = "closed") { FoldedClosed(board.closed, onUnfold) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.ColumnOfCards(
    column: EpicColumn,
    statuses: List<String>,
    today: LocalDate,
    canWrite: Boolean,
    onOpen: (EpicCard) -> Unit,
    onMove: (EpicCard, String) -> Unit,
    logo: (EpicCard) -> Pair<Long, String>?,
) {
    val color = statusColor(column.status, statuses)
    Column(
        Modifier
            .fillParentMaxWidth(COLUMN_SHARE)
            .widthIn(max = COLUMN_MAX)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(color.wash(MaterialTheme.colorScheme.background, COLUMN_WASH))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Header(column.status, column.cards.size, color)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(column.cards, key = { it.epic.path }) { card ->
                EpicCardView(
                    card = card,
                    color = color,
                    today = today,
                    moves = if (canWrite) statuses.filter { it != card.epic.status } else emptyList(),
                    onOpen = { onOpen(card) },
                    onMove = { onMove(card, it) },
                    logo = logo(card),
                )
            }
        }
    }
}

/** The closed statuses folded: the total, then each status's count; a tap unfolds them. */
@Composable
private fun androidx.compose.foundation.lazy.LazyItemScope.FoldedClosed(
    closed: List<EpicColumn>,
    onUnfold: () -> Unit,
) {
    val color = Accents.grey
    Column(
        Modifier
            .fillParentMaxWidth(COLUMN_SHARE)
            .widthIn(max = COLUMN_MAX)
            .clip(RoundedCornerShape(16.dp))
            .background(color.wash(MaterialTheme.colorScheme.background, COLUMN_WASH))
            .clickable(onClickLabel = stringResource(R.string.epics_closed), onClick = onUnfold)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Header(stringResource(R.string.epics_closed), closed.sumOf { it.cards.size }, color)
        closed.forEach { column ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(column.status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    "${column.cards.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Header(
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
            Text("$count", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * One epic: its logo, name and context, its target day (red once it has
 * passed and the epic is open), a progress bar with done of the total, and
 * how many tasks are blocked and waiting when any are.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EpicCardView(
    card: EpicCard,
    color: Color,
    today: LocalDate,
    moves: List<String>,
    onOpen: () -> Unit,
    onMove: (String) -> Unit,
    logo: Pair<Long, String>?,
) {
    var menu by remember { mutableStateOf(false) }
    val progress = card.progress
    Box {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(11.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .combinedClickable(
                        onClick = onOpen,
                        onLongClick = if (moves.isEmpty()) null else ({ menu = true }),
                        onLongClickLabel = if (moves.isEmpty()) null else stringResource(R.string.board_move_action),
                    ),
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    logo?.let { EpicLogo(it) }
                    Column(Modifier.weight(1f)) {
                        Text(
                            card.epic.name,
                            style = MaterialTheme.typography.bodyMedium.inScript(),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (card.epic.context.isNotBlank()) {
                            Text(
                                card.epic.context,
                                style = MaterialTheme.typography.labelSmall.inScript(),
                                color = Accents.aqua,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                card.epic.target?.let { target ->
                    val late = target.isBefore(today) && !card.epic.closed
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        LucideGlyph(
                            "target",
                            size = 12.dp,
                            tint = if (late) Accents.red else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.epics_target, target.toString()),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (late) Accents.red else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                progress.ratio?.let { ratio ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LinearProgressIndicator(
                            progress = { ratio },
                            color = color,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            pluralStringResource(R.plurals.epics_done, progress.total, progress.done, progress.total),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (progress.blocked > 0 || progress.waiting > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (progress.blocked > 0) {
                            Text(
                                pluralStringResource(R.plurals.epics_blocked, progress.blocked, progress.blocked),
                                style = MaterialTheme.typography.labelSmall,
                                color = Accents.orange,
                            )
                        }
                        if (progress.waiting > 0) {
                            Text(
                                pluralStringResource(R.plurals.epics_waiting, progress.waiting, progress.waiting),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            moves.forEach { status ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.board_move_to, status)) },
                    onClick = {
                        menu = false
                        onMove(status)
                    },
                )
            }
        }
    }
}

/** The epic's folder's logo, once the file is on the phone. */
@Composable
private fun EpicLogo(logo: Pair<Long, String>) {
    val image by rememberVaultImage(logo.first, logo.second)
    val file = image.file ?: return
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(file).build(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(LOGO).clip(MaterialTheme.shapes.small),
    )
}

/** A status's colour by its place in the vault's list, so the same status has the same colour every time. */
@Composable
private fun statusColor(
    status: String,
    statuses: List<String>,
): Color {
    val palette =
        listOf(Accents.grey, Accents.blue, MaterialTheme.colorScheme.primary, Accents.springGreen, Accents.purple)
    return palette[statuses.indexOf(status).coerceAtLeast(0) % palette.size]
}

private const val COLUMN_SHARE = 0.86f
private val COLUMN_MAX = 340.dp
private const val COLUMN_WASH = 0.06f
private const val HEADER_WASH = 0.22f
private val LOGO = 28.dp

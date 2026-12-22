package me.parham1995.notes.feature.jobs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.feature.create.CreationViewModel
import me.parham1995.notes.feature.create.NewNoteSheet
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyState
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.JobSearch
import me.parham1995.notes.obsidian.JobBoard
import me.parham1995.notes.obsidian.JobCard
import me.parham1995.notes.obsidian.JobStage
import me.parham1995.notes.obsidian.JobStages
import me.parham1995.notes.obsidian.JobWhen
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.theme.Accents
import me.parham1995.notes.ui.theme.wash
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * The job search on a phone (`job-board.md` in daftar-linux's
 * `docs/specs/`): a section for each stage in a search's order, each with
 * its count, the closed stages folded into one row at the end until
 * unfolded. A card opens its note; held, or by its menu button, it offers
 * the other stages as chips, which write the note's `job_stage`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobSearchScreen(
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    /** A note just made from the empty state's New note, to open in the editor. */
    onOpenNew: (Long) -> Unit = onOpenNote,
    viewModel: JobSearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val creation: CreationViewModel = hiltViewModel()
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    naming?.let { folder ->
        NewNoteSheet(
            folder = folder,
            templateOf = { null },
            onDismiss = { naming = null },
            onCreate = { name ->
                naming = null
                creation.createNote(
                    folder,
                    name,
                    EmptyStates.jobSearch(LocalDate.now(JobSearch.ZONE)).newNoteText(),
                    onOpenNew,
                )
            },
        )
    }
    val snackbar = remember { SnackbarHostState() }
    val creating by creation.state.collectAsStateWithLifecycle()
    SaidEffect(
        said = state.said ?: creating.message?.let { Said(it) },
        snackbar = snackbar,
        onUndo = {},
        onShown = {
            viewModel.dismissMessage()
            creation.dismissMessage()
        },
    )
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            PageTopBar(
                title = stringResource(R.string.place_job_search),
                summary = if (state.loading) null else summary(state.going, state.closed),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        if (state.stages.isEmpty) {
            Box(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyStateView(
                    EmptyStates.jobSearch(LocalDate.now(JobSearch.ZONE), writable = state.canWrite),
                    onAction = { if (it is EmptyAction.NewNote) naming = it.folder },
                )
            }
            return@Scaffold
        }
        JobStageList(
            stages = state.stages,
            unfolded = state.unfolded,
            now = ZonedDateTime.now(JobSearch.ZONE),
            canWrite = state.canWrite,
            onOpen = { card -> viewModel.open(card, onOpenNote) },
            onMove = viewModel::move,
            onUnfold = viewModel::unfold,
            modifier = Modifier.padding(padding),
        )
    }
}

/** The text a New note of the empty state starts with: an application applied today. */
private fun EmptyState.newNoteText(): String = (action as? EmptyAction.NewNote)?.text.orEmpty()

@Composable
private fun summary(
    going: Int,
    closed: Int,
): String =
    listOfNotNull(
        pluralStringResource(R.plurals.job_search_going, going, going),
        closed.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.job_search_closed, it, it) },
    ).joinToString(" · ")

/**
 * The sections: each stage that holds an application, in a search's
 * order, then the closed ones, folded into one row unless [unfolded].
 * Apart from the screen so it can be drawn without a view model.
 */
@Composable
internal fun JobStageList(
    stages: JobStages,
    unfolded: Boolean,
    now: ZonedDateTime,
    canWrite: Boolean,
    onOpen: (JobCard) -> Unit,
    onMove: (JobCard, String) -> Unit,
    onUnfold: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val all = (stages.going + stages.closed).map { it.stage }
    val closedStages = stages.closed.map { it.stage }.toSet()

    fun section(
        scope: LazyListScope,
        stage: JobStage,
    ) {
        scope.item(key = "stage-${stage.stage}", contentType = "header") {
            SectionHeader(stageTitle(stage.stage), count = stage.cards.size)
        }
        scope.items(stage.cards, key = { it.application.path }, contentType = { "card" }) { card ->
            JobCardView(
                card = card,
                closed = card.application.stage in closedStages,
                now = now,
                moves = if (canWrite) all.filter { it != card.application.stage } else emptyList(),
                closedStages = closedStages,
                onOpen = { onOpen(card) },
                onMove = { onMove(card, it) },
            )
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        stages.going.filter { it.cards.isNotEmpty() }.forEach { section(this, it) }
        val closed = stages.closed.sumOf { it.cards.size }
        if (closed > 0) {
            item(
                key = "closed",
                contentType = "fold",
            ) { ClosedRow(closed, unfolded, onToggle = { onUnfold(!unfolded) }) }
            if (unfolded) stages.closed.filter { it.cards.isNotEmpty() }.forEach { section(this, it) }
        }
    }
}

/** The closed applications folded into one row with their count; a tap unfolds or folds them. */
@Composable
private fun ClosedRow(
    count: Int,
    unfolded: Boolean,
    onToggle: () -> Unit,
) {
    val label = stringResource(R.string.epics_closed)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = label, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LucideGlyph(if (unfolded) "chevron-down" else "chevron-right", size = 16.dp, autoMirror = true)
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * One application: the company, its stage as a coloured chip, when its
 * next event is and what it is, and how long it has been quiet when it
 * has. A tap opens the note; a hold, or the menu button, offers [moves].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun JobCardView(
    card: JobCard,
    closed: Boolean,
    now: ZonedDateTime,
    moves: List<String>,
    closedStages: Set<String>,
    onOpen: () -> Unit,
    onMove: (String) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val moveLabel = stringResource(R.string.board_move_action)
    val actions =
        moves.map { stage ->
            CustomAccessibilityAction(stringResource(R.string.board_move_to, stageTitle(stage))) {
                onMove(stage)
                true
            }
        }
    Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) { if (actions.isNotEmpty()) customActions = actions }
                    .combinedClickable(
                        onClick = onOpen,
                        onLongClick = if (moves.isEmpty()) null else ({ menu = true }),
                        onLongClickLabel = if (moves.isEmpty()) null else moveLabel,
                    ),
        ) {
            Row(
                Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        card.application.company,
                        style = MaterialTheme.typography.bodyLarge.inScript(),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StageChip(card.application.stage, stageColor(card.application.stage, closed))
                        EventLine(card, now, Modifier.weight(1f, fill = false))
                    }
                    card.quiet?.takeIf { !closed }?.let { quiet ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            LucideGlyph("hourglass", size = 12.dp, tint = Accents.orange)
                            Text(
                                pluralStringResource(R.plurals.job_search_quiet, quiet.days, quiet.days),
                                style = MaterialTheme.typography.labelSmall,
                                color = Accents.orange,
                            )
                        }
                    }
                }
                if (moves.isNotEmpty()) {
                    IconButton(onClick = { menu = true }) {
                        LucideGlyph("ellipsis-vertical", size = 18.dp, contentDescription = moveLabel)
                    }
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            Text(
                moveLabel,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            FlowRow(
                Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                moves.forEach { stage ->
                    val color = stageColor(stage, stage in closedStages)
                    SuggestionChip(
                        onClick = {
                            menu = false
                            onMove(stage)
                        },
                        label = { Text(stageTitle(stage)) },
                        icon = { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) },
                    )
                }
            }
        }
    }
}

/** A stage as a small pill in its colour. */
@Composable
private fun StageChip(
    stage: String,
    color: Color,
) {
    Text(
        stageTitle(stage),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(color.wash(MaterialTheme.colorScheme.surfaceContainer, CHIP_WASH))
                .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** When the next event is, from [now], and what it is; nothing with no event. A passed one is red. */
@Composable
private fun EventLine(
    card: JobCard,
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
) {
    val seen = JobBoard.whenOf(card, now) ?: return
    val (at, hasTime) = card.event ?: return
    val day =
        when (seen) {
            JobWhen.Passed -> stringResource(R.string.job_search_passed)
            JobWhen.Today -> stringResource(R.string.job_search_today)
            JobWhen.Tomorrow -> stringResource(R.string.job_search_tomorrow)
            is JobWhen.InDays -> pluralStringResource(R.plurals.job_search_in_days, seen.days, seen.days)
        }
    val time = at.format(TIME).takeIf { hasTime }
    val text =
        listOfNotNull(
            listOfNotNull(day, time).joinToString(", "),
            card.application.nextStep?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    val passed = seen == JobWhen.Passed
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LucideGlyph(
            "calendar-clock",
            size = 12.dp,
            tint = if (passed) Accents.red else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.inScript(),
            color = if (passed) Accents.red else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A stage's colour: by its place in a search's order, grey once closed, purple for one the order does not know. */
@Composable
private fun stageColor(
    stage: String,
    closed: Boolean,
): Color =
    when {
        closed -> Accents.grey
        else ->
            when (JobBoard.ORDER.indexOf(stage)) {
                0 -> Accents.blue
                1 -> Accents.aqua
                2 -> Accents.purple
                3 -> Accents.orange
                4 -> Accents.springGreen
                else -> Accents.yellow
            }
    }

private val TIME = DateTimeFormatter.ofPattern("HH:mm")
private const val CHIP_WASH = 0.32f

package me.parham1995.notes.feature.review

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.ReviewTally
import me.parham1995.notes.obsidian.Timeline
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.DayPicker
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.TaskReasonDialog
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.theme.Accents
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * The guided review (`guided-review.md` in daftar-linux's `docs/specs/`,
 * sections 2 to 4): one late task with its answers under the thumb, then the
 * week ahead.
 */
@Composable
fun GuidedReviewScreen(
    onBack: () -> Unit,
    onOpenHeading: (Long, String?) -> Unit,
    viewModel: GuidedReviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A note opened from here may have been edited: the task is found again.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    val snackbar = remember { SnackbarHostState() }
    SaidEffect(state.said, snackbar, onUndo = viewModel::undo, onShown = viewModel::dismissSaid)
    val context = LocalContext.current
    val summary = state.tally.said()
    var picking by remember { mutableStateOf<ReviewCard?>(null) }
    var cancelling by remember { mutableStateOf<ReviewCard?>(null) }
    val today = LocalDate.now()
    picking?.let { card ->
        DayPicker(
            day = today.plusDays(1),
            confirm = stringResource(R.string.reschedule_move),
            onChoose = {
                picking = null
                viewModel.move(card, it)
            },
            onDismiss = { picking = null },
        )
    }
    cancelling?.let { card ->
        TaskReasonDialog(
            current = null,
            cancelling = true,
            onDismiss = { cancelling = null },
            onConfirm = {
                cancelling = null
                viewModel.cancel(card, it)
            },
        )
    }
    GuidedReviewPage(
        state = state,
        today = today,
        snackbar = snackbar,
        onClose = onBack,
        onWeek = viewModel::goToWeek,
        onFinish = {
            Toast.makeText(context, summary, Toast.LENGTH_LONG).show()
            onBack()
        },
        onOpen = { onOpenHeading(it.noteId, it.section.takeIf(String::isNotBlank)) },
        answers =
            ReviewAnswers(
                onDone = viewModel::done,
                onMove = viewModel::move,
                onPick = { picking = it },
                onSomeday = viewModel::someday,
                onCancel = { cancelling = it },
                onSkip = viewModel::skip,
            ),
        onStar = viewModel::star,
    )
}

/** What each of the review's buttons does with the task shown. */
class ReviewAnswers(
    val onDone: (ReviewCard) -> Unit,
    val onMove: (ReviewCard, LocalDate) -> Unit,
    val onPick: (ReviewCard) -> Unit,
    val onSomeday: (ReviewCard) -> Unit,
    val onCancel: (ReviewCard) -> Unit,
    val onSkip: (ReviewCard) -> Unit,
)

/** The page itself, apart from its model so a test can draw it from a state. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuidedReviewPage(
    state: ReviewUiState,
    today: LocalDate,
    onClose: () -> Unit,
    onWeek: () -> Unit,
    onFinish: () -> Unit,
    onOpen: (TaskRow) -> Unit,
    answers: ReviewAnswers,
    onStar: (WeekTask) -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val card = state.card
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            PageTopBar(
                title = stringResource(if (card != null) R.string.review_late_title else R.string.review_week_title),
                summary =
                    when {
                        state.loading -> null
                        card != null -> stringResource(R.string.review_progress, card.at, state.total)
                        else -> weekSummary(state)
                    },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        LucideGlyph("x", size = 22.dp, contentDescription = stringResource(R.string.action_close))
                    }
                },
                actions = {
                    if (card != null) {
                        TextButton(onClick = onWeek) { Text(stringResource(R.string.review_go_to_week)) }
                    }
                },
            )
        },
        bottomBar = {
            if (!state.loading) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when {
                            card == null ->
                                Button(
                                    onClick = onFinish,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = ANSWER_HEIGHT),
                                ) { Text(stringResource(R.string.review_finish)) }
                            state.canWrite -> Answers(card, state.lightest, today, answers)
                            else -> AnswerRow { Answer(R.string.review_skip) { answers.onSkip(card) } }
                        }
                    }
                }
            }
        },
    ) { padding ->
        val page = Modifier.fillMaxSize().padding(padding)
        when {
            state.loading ->
                Column(page, Arrangement.Center, Alignment.CenterHorizontally) { CircularProgressIndicator() }
            card != null -> LateCard(card, onOpen = { onOpen(card.row) }, modifier = page)
            else -> WeekAhead(state, today, onOpen, onStar, page)
        }
    }
}

/** The seven answers: the four that are nearly every answer large, the others under them. */
@Composable
private fun Answers(
    card: ReviewCard,
    lightest: LocalDate?,
    today: LocalDate,
    answers: ReviewAnswers,
) {
    val locale = LocalLocale.current.platformLocale
    AnswerRow {
        Answer(R.string.review_done) { answers.onDone(card) }
        Answer(R.string.tasks_view_today) { answers.onMove(card, today) }
    }
    AnswerRow {
        lightest?.let { day ->
            Answer(
                R.string.review_this_week,
                under = day.format(DateTimeFormatter.ofPattern("EEE d MMM", locale)),
            ) { answers.onMove(card, day) }
        }
        Answer(R.string.review_pick_day) { answers.onPick(card) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        // A repeat needs a day to repeat from.
        if (card.row.recurring == null) {
            TextButton(onClick = { answers.onSomeday(card) }) { Text(stringResource(R.string.review_someday)) }
        }
        TextButton(onClick = { answers.onCancel(card) }) { Text(stringResource(R.string.review_cancel)) }
        TextButton(onClick = { answers.onSkip(card) }) { Text(stringResource(R.string.review_skip)) }
    }
}

@Composable
private fun AnswerRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun RowScope.Answer(
    label: Int,
    under: String? = null,
    onClick: () -> Unit,
) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.weight(1f).heightIn(min = ANSWER_HEIGHT)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(label), textAlign = TextAlign.Center)
            under?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}

/** The task asked about: its text, which opens its note, where it is, and how late. Said by TalkBack as it changes. */
@Composable
private fun LateCard(
    card: ReviewCard,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val late = card.late
    val day = late.day.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", LocalLocale.current.platformLocale))
    // A new task starts at its top, wherever the last one was scrolled to.
    key(card.at) {
        Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp).testTag(REVIEW_CARD_TAG)) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier
                        .clickable(
                            onClickLabel = stringResource(R.string.review_open_note),
                            role = Role.Button,
                            onClick = onOpen,
                        ).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AutoDirection(card.row.text) {
                        Text(
                            card.row.text.inPersianFont(),
                            style = MaterialTheme.typography.headlineSmall.inScript(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        listOfNotNull(card.row.noteTitle, card.row.section.takeIf(String::isNotBlank))
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium.inScript(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        stringResource(
                            if (card.row.due !=
                                null
                            ) {
                                R.string.review_was_due
                            } else {
                                R.string.review_was_planned
                            },
                            day,
                        ),
                        style = MaterialTheme.typography.bodyMedium.inScript(),
                    )
                    Text(
                        pluralStringResource(
                            if (late.isLongLate) R.plurals.review_long_late else R.plurals.review_days_late,
                            late.daysLate.toInt(),
                            late.daysLate.toInt(),
                        ),
                        style = MaterialTheme.typography.titleSmall.inScript(),
                        color = if (late.isLongLate) Accents.orange else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    card.row.recurring?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall.inScript(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun weekSummary(state: ReviewUiState): String {
    val tasks = state.week.sumOf { it.tasks.size }
    return listOfNotNull(
        pluralStringResource(R.plurals.review_week_tasks, tasks, tasks),
        state.meetings?.takeIf { it.count > 0 }?.let {
            pluralStringResource(R.plurals.review_week_meetings, it.count, it.count, Timeline.duration(it.minutes))
        },
    ).joinToString(" · ")
}

/** Today's tasks and the next seven days', each with a star: three of them may be the week's priorities. */
@Composable
private fun WeekAhead(
    state: ReviewUiState,
    today: LocalDate,
    onOpen: (TaskRow) -> Unit,
    onStar: (WeekTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalLocale.current.platformLocale
    LazyColumn(modifier.testTag(REVIEW_WEEK_TAG)) {
        if (state.week.isEmpty()) {
            item(key = "empty") { EmptyStateView(EmptyStates.upcoming(writable = false), onAction = {}) }
        } else if (state.canWrite) {
            item(key = "hint") {
                Text(
                    stringResource(R.string.review_priorities_hint),
                    style = MaterialTheme.typography.bodyMedium.inScript(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        state.week.forEach { day ->
            item(key = "day-${day.day}", contentType = "day") {
                SectionHeader(
                    when (day.day) {
                        today -> stringResource(R.string.tasks_view_today)
                        today.plusDays(1) -> stringResource(R.string.upcoming_tomorrow)
                        else -> day.day.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
                    },
                    count = day.tasks.size,
                )
            }
            items(day.tasks, key = { "task-${it.row.id}" }, contentType = { "task" }) { task ->
                WeekRow(task, state, onOpen = { onOpen(task.row) }, onStar = { onStar(task) })
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }
}

@Composable
private fun WeekRow(
    task: WeekTask,
    state: ReviewUiState,
    onOpen: () -> Unit,
    onStar: () -> Unit,
) {
    AutoDirection(task.row.text) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.review_open_note), onClick = onOpen)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    task.row.text.inPersianFont(),
                    style = MaterialTheme.typography.bodyMedium.inScript(),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    task.row.noteTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.canWrite) Star(task.priority, enabled = task.priority || state.mayChoose, onStar)
        }
    }
}

/** The star of a row; with three given the others are off, and a long press says why. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Star(
    given: Boolean,
    enabled: Boolean,
    onStar: () -> Unit,
) {
    val hint =
        stringResource(
            when {
                given -> R.string.review_star_off
                enabled -> R.string.review_star
                else -> R.string.review_star_full
            },
        )
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(hint) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onStar, enabled = enabled, modifier = Modifier.semantics { selected = given }) {
            if (given) {
                // Filled: given or not is told by its shape as well as its colour.
                Icon(Icons.Filled.Star, contentDescription = hint, tint = Accents.orange)
            } else {
                LucideGlyph(
                    "star",
                    size = 20.dp,
                    tint = with(MaterialTheme.colorScheme) { if (enabled) onSurfaceVariant else outlineVariant },
                    contentDescription = hint,
                )
            }
        }
    }
}

/** `3 moved, 2 done`, the zeros left out, or that nothing changed. */
@Composable
internal fun ReviewTally.said(): String {
    if (isEmpty) return stringResource(R.string.review_nothing_changed)
    return listOf(
        R.plurals.review_moved to moved,
        R.plurals.review_did to done,
        R.plurals.review_dropped to dropped,
        R.plurals.review_somedays to someday,
    ).filter { (_, n) -> n > 0 }
        .map { (words, n) -> pluralStringResource(words, n, n) }
        .joinToString(stringResource(R.string.review_separator))
}

private val ANSWER_HEIGHT = 56.dp

const val REVIEW_CARD_TAG = "review-card"
const val REVIEW_WEEK_TAG = "review-week"

/** The review's row in the drawer. */
internal const val REVIEW_ICON = "clipboard-check"

package me.parham1995.notes.feature.today

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.dates.DatesAheadViewModel
import me.parham1995.notes.feature.dates.SoonLine
import me.parham1995.notes.feature.tasks.HeldTask
import me.parham1995.notes.feature.tasks.SwipeableTask
import me.parham1995.notes.feature.tasks.TaskMenuWork
import me.parham1995.notes.feature.tasks.TaskRowView
import me.parham1995.notes.feature.tasks.TodayCard
import me.parham1995.notes.feature.tasks.TodayCounts
import me.parham1995.notes.feature.tasks.TodayTimeline
import me.parham1995.notes.feature.trackers.TrackersCard
import me.parham1995.notes.feature.trackers.TrackersUiState
import me.parham1995.notes.feature.trackers.TrackersViewModel
import me.parham1995.notes.markdown.DateAhead
import me.parham1995.notes.markdown.DatesAhead
import me.parham1995.notes.markdown.DoTodayKind
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.markdown.TodayChip
import me.parham1995.notes.markdown.TodaySection
import me.parham1995.notes.obsidian.DrawerPlaces
import me.parham1995.notes.obsidian.Place
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.reminder.ReminderViewModel
import me.parham1995.notes.reminder.forReading
import me.parham1995.notes.reminder.rememberReminderSaid
import me.parham1995.notes.ui.AddTaskDialog
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.FocusChip
import me.parham1995.notes.ui.NewTask
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.summaryOf
import me.parham1995.notes.ui.theme.Accents
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Today on its own screen (`redesign.md` in daftar-linux's `docs/specs/`,
 * sections 4.3 and 7): the day's meetings and timeline, Do today, the job
 * search's next event, the slipped and waiting tasks, and the links row,
 * in that order; the full layout of `[today] layout = "full"` draws each
 * part as a card of its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onBack: () -> Unit,
    onOpenHeading: (Long, String?) -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenUpcoming: () -> Unit,
    /** The job search's part, tapped: the Job Search place. */
    onOpenJobSearch: () -> Unit = {},
    /** Trackers, Dates Ahead or the review of the late tasks, by its row's id. */
    onOpenPlace: (String) -> Unit = {},
    viewModel: TodayViewModel = hiltViewModel(),
    trackersModel: TrackersViewModel = hiltViewModel(),
    datesModel: DatesAheadViewModel = hiltViewModel(),
    // A reminder is kept on the phone and needs no write, as it was on the Tasks tab's Today.
    reminders: ReminderViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val calendar by viewModel.calendar.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val trackers by trackersModel.state.collectAsStateWithLifecycle()
    val dates by datesModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SaidEffect(trackers.said, snackbar, onUndo = trackersModel::undo, onShown = trackersModel::dismiss)
    val reminderSaid = rememberReminderSaid(snackbar)
    SaidEffect(state.said, snackbar, onUndo = viewModel::undo, onShown = viewModel::dismiss)
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val places = state.places
    plan?.let { preview ->
        PlanDaySheet(
            preview = preview,
            areas = places.areas,
            onLength = viewModel::setPlanLength,
            onToggle = viewModel::togglePlanned,
            onPostpone = viewModel::postpone,
            onApply = viewModel::applyPlan,
            onDismiss = viewModel::closePlan,
        )
    }
    val summary =
        summaryOf(
            PageHeader.Page.Today(
                date = LocalDate.now(),
                meetings = calendar.today?.meetings?.size ?: 0,
                overdue = state.lists.overdue,
                due = state.lists.due,
                free = calendar.today?.free?.takeIf { it != FREE_NONE },
            ),
        )
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            PageTopBar(
                title = stringResource(R.string.tasks_view_today),
                summary = if (state.loading) null else listOfNotNull(summary, places.focusName).joinToString(" · "),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = { NewTodayTask(state, viewModel::addTask) },
                scrollBehavior = bar,
            )
        },
    ) { padding ->
        TodayPage(
            state = state,
            calendar = calendar,
            modifier = Modifier.fillMaxSize().padding(padding),
            onComplete = viewModel::complete,
            onReschedule = viewModel::reschedule,
            onOpen = { onOpenHeading(it.noteId, it.section.takeIf(String::isNotBlank)) },
            onOpenUpcoming = onOpenUpcoming,
            onOpenJobSearch = onOpenJobSearch,
            soon = remember(dates) { DatesAhead.soon(dates.dates.ahead) },
            trackers = trackers,
            onLogTracker = { tracker, value -> trackersModel.log(tracker, trackers.today, value) },
            onOpenPlace = onOpenPlace,
            onOpenPath = { viewModel.openPath(it, onOpenNote) },
            onFocus = viewModel::setFocus,
            onSwitchVault = viewModel::switchTo,
            onPlan = viewModel::openPlan,
            onClearTime = viewModel::clearTime,
            onRemind = { task, at ->
                reminders.remind(task, at)
                reminderSaid(at.forReading())
            },
        )
    }
}

/**
 * New Task on Today's bar (`redesign.md`, section 7), its `⏳` at today. In
 * the bar rather than over Do today, which is not drawn on the empty day this
 * is wanted on. Nothing where a task cannot be added.
 */
@Composable
internal fun NewTodayTask(
    state: TodayUiState,
    onAdd: (NewTask) -> Unit,
) {
    if (!state.canAdd) return
    var adding by remember { mutableStateOf(false) }
    if (adding) {
        AddTaskDialog(
            files = state.sources.map { it.name to it.path },
            initialPath = state.sources.first().path,
            sectionsOf = { state.sectionsByPath[it].orEmpty() },
            onDismiss = { adding = false },
            onAdd = onAdd,
            scheduledToday = true,
            areas = state.places.areas.areas,
        )
    }
    IconButton(onClick = { adding = true }) {
        LucideGlyph("plus", contentDescription = stringResource(R.string.tasks_add))
    }
}

/** The page under the header, apart from the screen so a test can draw it from a state. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun TodayPage(
    state: TodayUiState,
    calendar: TodayCalendar,
    onComplete: (TaskRow) -> Unit,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    onOpen: (TaskRow) -> Unit,
    onOpenUpcoming: () -> Unit,
    onOpenPath: (String) -> Unit,
    onFocus: (Focus?) -> Unit,
    modifier: Modifier = Modifier,
    onSwitchVault: (Long) -> Unit = {},
    /** Plan day, offered in the timeline's header when [TodayUiState.canPlan]. */
    onPlan: () -> Unit = {},
    /** Clear Time in a held task's sheet. */
    onClearTime: (TaskRow) -> Unit = {},
    /** A reminder set from a held task's sheet, kept on the phone. */
    onRemind: (TaskRow, LocalDateTime) -> Unit = { _, _ -> },
    /** The job search's part, tapped: the Job Search place. */
    onOpenJobSearch: () -> Unit = {},
    /** The marked days that are near, a line each (`dates-ahead.md`, section 3). */
    soon: List<DateAhead> = emptyList(),
    /** The trackers asked for today, as a card (`trackers.md`, section 3). */
    trackers: TrackersUiState = TrackersUiState(),
    onLogTracker: (Tracker, String) -> Unit = { _, _ -> },
    /** Trackers, Dates Ahead or the review of the late tasks, by its row's id. */
    onOpenPlace: (String) -> Unit = {},
    /** The day the page is of: today, but a test's picture is of one day. */
    today: LocalDate = LocalDate.now(),
) {
    var held by remember { mutableStateOf<TaskRow?>(null) }
    val menu = TaskMenuWork(marks = state.marks, onClearTime = onClearTime.takeIf { state.canWrite })
    held?.let { row ->
        HeldTask(
            row,
            today,
            state.canWrite,
            menu,
            onReschedule,
            onRemind = onRemind,
        ) { held = null }
    }
    val places = state.places
    val slippedTitle = stringResource(R.string.today_slipped_title)
    val waitingTitle = stringResource(R.string.today_waiting_title)
    val someone = stringResource(R.string.tasks_waiting_someone)
    LazyColumn(modifier.testTag(TODAY_PAGE_TAG)) {
        item(key = "chips") {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                places.focus?.let { focus ->
                    FocusChip(
                        area = (focus as? Focus.On)?.let { places.areas.area(it.id) },
                        name = places.areas.nameOf(focus),
                        onClear = { onFocus(null) },
                    )
                }
                state.lists.chips().forEach { (chip, count) ->
                    AssistChip(onClick = {}, label = { Text(chipText(chip, count)) })
                }
            }
        }
        itemsIndexed(soon, key = { i, _ -> "soon-$i" }) { _, date ->
            SoonLine(date, today, onOpen = { onOpenPlace(Place.DATES_AHEAD.id) })
        }
        // After the day's own parts, before what was left behind: the first of these the layout has.
        val before = state.sections.firstOrNull { it in AFTER_TRACKERS }

        fun trackersCard() {
            if (trackers.asked.isEmpty()) return
            item(key = "trackers") {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    TrackersCard(trackers, onOpen = { onOpenPlace(Place.TRACKERS.id) }, onLog = onLogTracker)
                }
            }
        }
        val counts = TodayCounts.of(state.lists)
        state.sections.forEach { section ->
            if (section == before) trackersCard()
            when (section) {
                TodaySection.TIMELINE ->
                    item(key = "timeline") {
                        Column {
                            TodayCard(calendar, counts, areas = places.areas, focus = places.focus)
                            TodayTimeline(
                                calendar = calendar,
                                tasks = state.doToday.map { it.row },
                                canWrite = state.canWrite,
                                onComplete = onComplete,
                                onOpen = onOpen,
                                areas = places.areas,
                                focus = places.focus,
                                onPlan = onPlan.takeIf { state.canPlan },
                            )
                        }
                    }
                TodaySection.MEETINGS ->
                    item(key = "meetings") { TodayCard(calendar, counts, areas = places.areas, focus = places.focus) }
                TodaySection.DO_TODAY ->
                    rows("do", R.string.today_do_today, state.doToday, state, today, onComplete, onOpen, onReschedule) {
                        held =
                            it
                    }
                TodaySection.CALM -> {
                    item(key = "calm") {
                        EmptyStateView(
                            EmptyStates.doToday(state.nextDated?.first, state.nextDated?.second, today),
                            onAction = { if (it == EmptyAction.ShowUpcoming) onOpenUpcoming() },
                            compact = true,
                        )
                    }
                    // Saying where the tasks are is what makes an empty day in one
                    // vault useful: another vault's open tasks are offered under it.
                    items(state.elsewhere, key = { "elsewhere-${it.id}" }) { other ->
                        TextButton(
                            onClick = { onSwitchVault(other.id) },
                            modifier = Modifier.padding(horizontal = 8.dp),
                        ) {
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
                TodaySection.JOBS -> item(key = "jobs") { JobPart(state, onOpenJobSearch) }
                TodaySection.SLIPPED_WAITING, TodaySection.SLIPPED, TodaySection.WAITING -> {
                    val slipped = section != TodaySection.WAITING
                    val waiting = section != TodaySection.SLIPPED
                    if (slipped && state.slipped.isNotEmpty()) {
                        folded(
                            "slipped",
                            slippedTitle,
                            state.slipped,
                            state,
                            today,
                            onComplete,
                            onOpen,
                            onReschedule,
                            onReview = { onOpenPlace(DrawerPlaces.REVIEW_LATE) }.takeIf { state.canWrite },
                        ) { held = it }
                    }
                    if (waiting) {
                        state.waiting.forEach { group ->
                            folded(
                                "waiting-${group.who}",
                                waitingTitle + " · " + (group.who ?: someone),
                                group.rows,
                                state,
                                today,
                                onComplete,
                                onOpen,
                                onReschedule,
                            ) { held = it }
                        }
                    }
                }
                TodaySection.OVERDUE ->
                    rows(
                        "overdue",
                        R.string.today_overdue_title,
                        state.doToday.filter {
                            it.kind == DoTodayKind.OVERDUE
                        },
                        state,
                        today,
                        onComplete,
                        onOpen,
                        onReschedule,
                    ) {
                        held = it
                    }
                TodaySection.DUE_TODAY ->
                    rows(
                        "due",
                        R.string.today_due_title,
                        state.doToday.filter { it.kind == DoTodayKind.DUE },
                        state,
                        today,
                        onComplete,
                        onOpen,
                        onReschedule,
                    ) {
                        held = it
                    }
                TodaySection.IN_PROGRESS ->
                    rows(
                        "started",
                        R.string.today_in_progress_title,
                        state.doToday.filter { it.kind == DoTodayKind.IN_PROGRESS },
                        state,
                        today,
                        onComplete,
                        onOpen,
                        onReschedule,
                    ) { held = it }
                TodaySection.UPCOMING ->
                    item(key = "upcoming") {
                        TextButton(onClick = onOpenUpcoming, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(stringResource(R.string.upcoming_title))
                        }
                    }
                TodaySection.LINKS, TodaySection.REVIEW ->
                    places.review?.let { review ->
                        item(key = "links") {
                            val locale = LocalLocale.current.platformLocale
                            val days = DateTimeFormatter.ofPattern("d MMM", locale)
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                AssistChip(
                                    onClick = { onOpenPath(review.path) },
                                    label = {
                                        Text(
                                            stringResource(
                                                R.string.today_review_link,
                                                review.from.dayOfMonth.toString(),
                                                review.to.format(days),
                                            ),
                                        )
                                    },
                                    leadingIcon = { LucideGlyph("notebook-pen", size = 16.dp) },
                                )
                            }
                        }
                    }
                TodaySection.HOLIDAYS -> Unit
            }
        }
        if (before == null) trackersCard()
    }
}

/** Do today's rows (or a full layout's card of them) under a heading, each with its mark. */
private fun LazyListScope.rows(
    key: String,
    title: Int,
    items: List<DoTodayItem>,
    state: TodayUiState,
    today: LocalDate,
    onComplete: (TaskRow) -> Unit,
    onOpen: (TaskRow) -> Unit,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    onHold: (TaskRow) -> Unit,
) {
    if (items.isEmpty()) return
    item(key = "$key-title", contentType = "title") { SectionHeader(stringResource(title), count = items.size) }
    items(items, key = { "$key-${it.row.id}" }, contentType = { "task" }) { item ->
        SwipeableTask(
            enabled = state.canWrite,
            onComplete = { onComplete(item.row) },
            onPush = { onReschedule(item.row, today.plusDays(1)) },
        ) {
            TaskRowView(
                row = item.row,
                today = today,
                onComplete = if (state.canWrite) ({ onComplete(item.row) }) else null,
                onReschedule = { onHold(item.row) },
                onClick = { onOpen(item.row) },
                marks = state.marks[item.row.id],
                lead = if (item.kind == DoTodayKind.IN_PROGRESS) ({ InProgressMark() }) else null,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

/** A group of Slipped and waiting: its first [SHOWN] rows and Show all, which opens the rest in place. */
private fun LazyListScope.folded(
    key: String,
    title: String,
    rows: List<TaskRow>,
    state: TodayUiState,
    today: LocalDate,
    onComplete: (TaskRow) -> Unit,
    onOpen: (TaskRow) -> Unit,
    onReschedule: (TaskRow, LocalDate) -> Unit,
    /** The guided review of the late tasks, on Slipped's head; null for no button. */
    onReview: (() -> Unit)? = null,
    onHold: (TaskRow) -> Unit,
) {
    item(key = "$key-group") {
        var all by rememberSaveable(key) { mutableStateOf(false) }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader(title, Modifier.weight(1f), count = rows.size)
                onReview?.let { review ->
                    TextButton(onClick = review, modifier = Modifier.padding(end = 8.dp)) {
                        Text(stringResource(R.string.review_late_title))
                    }
                }
            }
            (if (all) rows else rows.take(SHOWN)).forEach { row ->
                SwipeableTask(
                    enabled = state.canWrite,
                    onComplete = { onComplete(row) },
                    onPush = { onReschedule(row, today.plusDays(1)) },
                ) {
                    TaskRowView(
                        row = row,
                        today = today,
                        onComplete = if (state.canWrite) ({ onComplete(row) }) else null,
                        onReschedule = { onHold(row) },
                        onClick = { onOpen(row) },
                        marks = state.marks[row.id],
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
            if (!all && rows.size > SHOWN) {
                TextButton(onClick = { all = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(R.string.today_show_all, rows.size))
                }
            }
        }
    }
}

/** An in-progress row's half circle; an overdue one says how late it is at the end of its line. */
@Composable
private fun InProgressMark() {
    LucideGlyph("contrast", size = 12.dp, tint = Accents.purple)
}

/** The job search's next booked event, or `Nothing booked` when the vault has applications and none is booked. */
@Composable
private fun JobPart(
    state: TodayUiState,
    onOpen: () -> Unit,
) {
    Column(Modifier.clickable(onClickLabel = stringResource(R.string.place_job_search), onClick = onOpen)) {
        JobLines(state)
    }
}

/** Under the job search's header: the next booked event, or that nothing is booked. */
@Composable
private fun JobLines(state: TodayUiState) {
    SectionHeader(stringResource(R.string.today_jobs_title))
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val next = state.job
        if (next == null) {
            Text(
                stringResource(R.string.today_jobs_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        val locale = LocalLocale.current.platformLocale
        val at =
            next.event.at.format(
                DateTimeFormatter.ofPattern(if (next.event.hasTime) "EEE d MMM, HH:mm" else "EEE d MMM", locale),
            )
        Text(
            listOfNotNull(next.event.application.company, next.event.application.nextStep, at).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            pluralStringResource(R.plurals.today_jobs_more, next.more, next.more),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun chipText(
    chip: TodayChip,
    count: Int,
): String =
    when (chip) {
        TodayChip.IN_PROGRESS -> pluralStringResource(R.plurals.today_in_progress, count, count)
        TodayChip.SLIPPED -> pluralStringResource(R.plurals.today_slipped, count, count)
        TodayChip.WAITING -> pluralStringResource(R.plurals.today_waiting, count, count)
        TodayChip.CARDS_DUE -> count.toString()
    }

/** The parts the trackers' card stands before. */
private val AFTER_TRACKERS =
    setOf(
        TodaySection.JOBS,
        TodaySection.SLIPPED_WAITING,
        TodaySection.SLIPPED,
        TodaySection.WAITING,
        TodaySection.UPCOMING,
        TodaySection.LINKS,
        TodaySection.REVIEW,
    )

/** How many rows of a Slipped and waiting group show before Show all. */
private const val SHOWN = 5

/** The calendar's word for a day with no free time left. */
private const val FREE_NONE = "none"

const val TODAY_PAGE_TAG = "today-page"

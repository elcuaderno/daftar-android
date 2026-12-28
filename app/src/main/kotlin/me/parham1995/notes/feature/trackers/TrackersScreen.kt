package me.parham1995.notes.feature.trackers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerKind
import me.parham1995.notes.ui.EmptyPage
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The Trackers page (`trackers.md` in daftar-linux's `docs/specs/`, section 3): every tracker, today's or not. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackersScreen(
    onBack: () -> Unit,
    onOpenHeading: (Long, String?) -> Unit,
    /** The tracker a widget's row asked for: the page opens at its field. */
    asked: String? = null,
    viewModel: TrackersViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SaidEffect(state.said, snackbar, onUndo = viewModel::undo, onShown = viewModel::dismiss)
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            PageTopBar(
                title = stringResource(R.string.place_trackers),
                summary = null,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                scrollBehavior = bar,
            )
        },
    ) { padding ->
        TrackersPage(
            state = state,
            onLog = viewModel::log,
            onOpenNote = { viewModel.openNote(it, onOpenHeading) },
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
            asked = asked,
        )
    }
}

/** The page under the header, apart from the screen so a test can draw it from a state. */
@Composable
internal fun TrackersPage(
    state: TrackersUiState,
    onLog: (Tracker, LocalDate, String) -> Unit,
    onOpenNote: (Tracker) -> Unit,
    modifier: Modifier = Modifier,
    asked: String? = null,
) {
    // A day of a tracker being logged: its number or its text is asked for in a dialog.
    var logging by remember { mutableStateOf<Pair<String, LocalDate>?>(null) }
    logging?.let { (id, day) ->
        state.logs.firstOrNull { it.tracker.id == id }?.let { log ->
            DayDialog(log, day, onDismiss = { logging = null }) {
                logging = null
                onLog(log.tracker, day, it)
            }
        }
    }
    val list = rememberLazyListState()
    val at = state.logs.indexOfFirst { it.tracker.id == asked }
    LaunchedEffect(at) { if (at >= 0) list.scrollToItem(at) }
    LazyColumn(modifier.testTag(TRACKERS_PAGE_TAG), state = list) {
        if (!state.loading && state.logs.isEmpty()) {
            item(key = "empty") {
                EmptyPage(stringResource(R.string.trackers_empty), stringResource(R.string.trackers_empty_line))
            }
        }
        items(state.logs, key = { it.tracker.id }) { log ->
            val onDay = { day: LocalDate ->
                if (log.tracker.kind == TrackerKind.CHECK) {
                    onLog(log.tracker, day, "")
                } else {
                    logging = log.tracker.id to day
                }
            }
            TrackerSection(
                log = log,
                today = state.today,
                canWrite = state.canWrite,
                asked = log.tracker.id == asked,
                onLog = { onLog(log.tracker, state.today, it) },
                onDay = onDay.takeIf { state.canWrite },
                onOpenNote = { onOpenNote(log.tracker) },
            )
        }
    }
}

@Composable
private fun TrackerSection(
    log: TrackerLog,
    today: LocalDate,
    canWrite: Boolean,
    asked: Boolean,
    onLog: (String) -> Unit,
    onDay: ((LocalDate) -> Unit)?,
    onOpenNote: () -> Unit,
) {
    val tracker = log.tracker
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("tracker-${tracker.id}"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val open = stringResource(R.string.tracker_open_note, tracker.name)
                TextButton(
                    onClick = onOpenNote,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.weight(1f, fill = false).semantics { contentDescription = open },
                ) {
                    Text(
                        tracker.name.inPersianFont(),
                        style = MaterialTheme.typography.titleMedium.inScript(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (canWrite && tracker.kind != TrackerKind.CHECK) TrackerEntry(log, today, onLog, asked)
            if (tracker.kind == TrackerKind.NUMBER) {
                NumberSummary(log, today)
                NumberLine(log, today, onDay)
            } else {
                DayGrid(log, today, onDay)
            }
            val kept = log.kept(today)
            Text(
                pluralStringResource(
                    if (tracker.days == null) R.plurals.tracker_kept else R.plurals.tracker_kept_asked,
                    kept,
                    kept,
                    TrackerLog.KEPT_OF,
                ),
                style = MaterialTheme.typography.bodyMedium.inScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The last value, its day, and the change over the days the line shows. */
@Composable
private fun NumberSummary(
    log: TrackerLog,
    today: LocalDate,
) {
    val last = log.entries.lastOrNull()
    if (last == null) {
        Text(
            pluralStringResource(R.plurals.tracker_no_entry, TrackerLog.DAYS, TrackerLog.DAYS),
            style = MaterialTheme.typography.bodyMedium.inScript(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val day =
        if (last.day == today) {
            stringResource(R.string.tasks_view_today)
        } else {
            last.day.format(DateTimeFormatter.ofPattern("EEE d MMM", LocalLocale.current.platformLocale))
        }
    Text(
        listOfNotNull(
            log.tracker.shown(last.value),
            day,
            log.change()?.let {
                pluralStringResource(
                    R.plurals.tracker_change_over,
                    TrackerLog.DAYS,
                    log.tracker.shown(it),
                    TrackerLog.DAYS,
                )
            },
        ).joinToString(" · "),
        style = MaterialTheme.typography.bodyLarge.inScript(),
    )
}

/** Asks for the value of a past day, or shows the one it has to change. */
@Composable
private fun DayDialog(
    log: TrackerLog,
    day: LocalDate,
    onDismiss: () -> Unit,
    onLog: (String) -> Unit,
) {
    val said = day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", LocalLocale.current.platformLocale))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${log.tracker.name} · $said") },
        text = { TrackerEntry(log, day, onLog, asked = true) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

const val TRACKERS_PAGE_TAG = "trackers-page"

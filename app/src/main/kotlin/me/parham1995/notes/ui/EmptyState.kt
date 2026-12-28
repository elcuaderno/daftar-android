package me.parham1995.notes.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyKind
import me.parham1995.notes.markdown.EmptyState
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * The one empty-state component (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 11.1): the panda, a title, one
 * line, and at most one button, for a place whose whole content is empty.
 * [compact] leaves the panda out and sets the title smaller, for a part of a
 * page. The words are [EmptyState]'s, said through this app's resources.
 */
@Composable
fun EmptyStateView(
    state: EmptyState,
    onAction: (EmptyAction) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    EmptyPage(title(state), line(state), modifier, compact) {
        state.action?.let { action ->
            label(action)?.let { text -> FilledTonalButton(onClick = { onAction(action) }) { Text(text) } }
        }
    }
}

/** The panda, a [title] and one [line], and an [action] under them: the empty state's drawing, for any words. */
@Composable
fun EmptyPage(
    title: String,
    line: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier
            .fillMaxWidth()
            .padding(
                horizontal = 32.dp,
                vertical = if (compact) 16.dp else 48.dp,
            ).testTag(EMPTY_STATE_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!compact) {
                // For the eye only: the title says what the page is.
                Icon(
                    painterResource(R.drawable.panda_empty),
                    contentDescription = null,
                    modifier = Modifier.size(PANDA),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                title,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
        action()
    }
}

/** The Lucide glyph for an icon key of section 11.3. */
internal fun glyphOf(key: String): String =
    when (key) {
        "inbox" -> "inbox"
        "today" -> "circle-check"
        "upcoming" -> "calendar-clock"
        "calendar" -> "calendar-x"
        "ready" -> "badge-check"
        "waiting" -> "hourglass"
        "board" -> "square-kanban"
        "epics" -> "flag"
        "jobs" -> "briefcase"
        "cards" -> "layers"
        "updates" -> "sparkles"
        "search" -> "search-x"
        else -> "folder-open"
    }

/** A day as the app says one in a sentence: tomorrow, else `Fri 4 Dec` in the phone's language. */
@Composable
private fun spoken(
    day: LocalDate?,
    today: LocalDate?,
): String {
    if (day == null) return ""
    if (today != null && day == today.plusDays(1)) return stringResource(R.string.day_tomorrow)
    return day.format(DateTimeFormatter.ofPattern("EEE d MMM", LocalLocale.current.platformLocale))
}

@Composable
private fun title(state: EmptyState): String =
    when (state.kind) {
        EmptyKind.DO_TODAY, EmptyKind.DO_TODAY_UNDATED -> stringResource(R.string.empty_do_today)
        EmptyKind.UPCOMING -> stringResource(R.string.empty_upcoming)
        EmptyKind.READY -> stringResource(R.string.empty_ready)
        EmptyKind.WAITING, EmptyKind.WAITING_NO_STATUS -> stringResource(R.string.empty_waiting)
        EmptyKind.EPICS -> stringResource(R.string.empty_epics)
        EmptyKind.EPICS_ALL_CLOSED -> stringResource(R.string.empty_epics_all_closed)
        EmptyKind.JOB_SEARCH -> stringResource(R.string.empty_job_search)
        EmptyKind.BOARD_NOTE -> stringResource(R.string.empty_board_note, state.name)
        EmptyKind.BOARD_NOTHING_OPEN -> stringResource(R.string.empty_board_nothing_open)
        EmptyKind.BOARD_NO_TASKS -> stringResource(R.string.empty_board_no_tasks)
        EmptyKind.SEARCH -> stringResource(R.string.empty_search, state.name)
        EmptyKind.NOT_SYNCED -> stringResource(R.string.empty_not_synced)
        EmptyKind.INBOX_ZERO -> stringResource(R.string.empty_inbox_zero)
        EmptyKind.NO_INBOX -> stringResource(R.string.empty_no_inbox)
        EmptyKind.NARROWED -> stringResource(R.string.empty_narrowed, state.name)
        EmptyKind.SETTINGS_SEARCH -> stringResource(R.string.empty_settings_search, state.name)
        // Places the phone does not have: said in the spec's English, which
        // no screen here reaches.
        else -> state.title
    }

@Composable
private fun line(state: EmptyState): String =
    when (state.kind) {
        EmptyKind.DO_TODAY ->
            stringResource(R.string.empty_do_today_line, state.name, spoken(state.day, state.today))
        EmptyKind.DO_TODAY_UNDATED -> stringResource(R.string.empty_do_today_undated)
        EmptyKind.UPCOMING -> stringResource(R.string.empty_upcoming_line)
        EmptyKind.READY ->
            buildList {
                add(stringResource(R.string.empty_ready_line))
                if (state.waiting > 0) {
                    add(pluralStringResource(R.plurals.empty_ready_waiting, state.waiting, state.waiting))
                }
                state.day?.let { add(stringResource(R.string.empty_ready_next, spoken(it, state.today))) }
            }.joinToString(" ")
        EmptyKind.WAITING -> stringResource(R.string.empty_waiting_line, state.name)
        EmptyKind.WAITING_NO_STATUS -> stringResource(R.string.empty_waiting_no_status)
        EmptyKind.EPICS -> stringResource(R.string.empty_epics_line)
        EmptyKind.EPICS_ALL_CLOSED ->
            pluralStringResource(R.plurals.empty_epics_all_closed_line, state.count, state.count)
        EmptyKind.JOB_SEARCH -> stringResource(R.string.empty_job_search_line)
        EmptyKind.BOARD_NOTE -> stringResource(R.string.empty_board_note_line)
        EmptyKind.BOARD_NOTHING_OPEN -> stringResource(R.string.empty_board_nothing_open_line)
        EmptyKind.BOARD_NO_TASKS -> stringResource(R.string.empty_board_no_tasks_line)
        EmptyKind.SEARCH -> stringResource(R.string.empty_search_line)
        EmptyKind.NOT_SYNCED -> stringResource(R.string.empty_not_synced_line)
        EmptyKind.INBOX_ZERO -> stringResource(R.string.empty_inbox_zero_line)
        EmptyKind.NO_INBOX -> stringResource(R.string.empty_no_inbox_line, state.name)
        EmptyKind.NARROWED -> stringResource(R.string.empty_narrowed_line, state.name)
        EmptyKind.SETTINGS_SEARCH -> stringResource(R.string.empty_settings_search_line)
        else -> state.line
    }

/** The button's words; null for an action the phone has no way to take, which draws no button. */
@Composable
private fun label(action: EmptyAction): String? =
    when (action) {
        EmptyAction.NewTask -> stringResource(R.string.empty_action_new_task)
        EmptyAction.ShowUpcoming -> stringResource(R.string.empty_action_show_upcoming)
        EmptyAction.NewEpicNote -> stringResource(R.string.empty_action_new_epic_note)
        EmptyAction.ShowAllNotes -> stringResource(R.string.empty_action_show_all_notes)
        EmptyAction.ShowClosed -> stringResource(R.string.empty_action_show_closed)
        EmptyAction.Capture -> stringResource(R.string.fab_capture)
        EmptyAction.ClearFocus -> stringResource(R.string.command_go_clear_focus)
        is EmptyAction.NewNote ->
            if (action.name.isNotEmpty()) {
                stringResource(R.string.empty_action_new_note_named, action.name)
            } else {
                stringResource(R.string.command_file_new_note)
            }
        else -> null
    }

private val PANDA = 96.dp

const val EMPTY_STATE_TAG = "empty-state"

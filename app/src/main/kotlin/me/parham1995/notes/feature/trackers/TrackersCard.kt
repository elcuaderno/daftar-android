package me.parham1995.notes.feature.trackers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.feature.home.HomeCard
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.ui.icon.LucideGlyph

/**
 * The trackers asked for today, on Home and Today (`trackers.md` in
 * daftar-linux's `docs/specs/`, section 3): a row each, logged in place; a
 * tap on the card opens the Trackers page. No card when none is asked for.
 */
@Composable
internal fun TrackersCard(
    state: TrackersUiState,
    onOpen: () -> Unit,
    onLog: (Tracker, String) -> Unit,
) {
    val asked = state.asked
    if (asked.isEmpty()) return
    HomeCard(onOpen, TRACKERS_CARD_TAG) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LucideGlyph(name = TRACKERS_ICON, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.place_trackers),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        asked.forEach { log ->
            key(log.tracker.id) {
                TrackerRow(log, state.today, state.canWrite, onLog = { onLog(log.tracker, it) })
            }
        }
    }
}

const val TRACKERS_CARD_TAG = "trackers-card"
internal const val TRACKERS_ICON = "list-checks"

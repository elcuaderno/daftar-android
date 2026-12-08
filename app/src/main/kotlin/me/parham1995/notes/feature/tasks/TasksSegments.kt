package me.parham1995.notes.feature.tasks

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R

/**
 * The Tasks views as one segmented control, `Ready · Waiting · Board ·
 * Epics` (`redesign.md` in daftar-linux's `docs/specs/`, section 4.3), right
 * under the top bar of whichever view is on screen.
 */
@Composable
fun TasksSegments(
    view: TaskView,
    onShow: (TaskView) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag(TASKS_SEGMENTS_TAG),
    ) {
        TaskView.entries.forEachIndexed { index, segment ->
            SegmentedButton(
                selected = segment == view,
                onClick = { onShow(segment) },
                shape = SegmentedButtonDefaults.itemShape(index, TaskView.entries.size),
                label = { Text(stringResource(segment.title), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

/** The view's name, as the command table's Show commands name it. */
internal val TaskView.title: Int
    get() =
        when (this) {
            TaskView.READY -> R.string.tasks_view_ready
            TaskView.WAITING -> R.string.tasks_view_waiting
            TaskView.BOARD -> R.string.board_title
            TaskView.EPICS -> R.string.epics_title
        }

const val TASKS_SEGMENTS_TAG = "tasks-segments"

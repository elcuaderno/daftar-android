package me.parham1995.notes.feature.work

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.markdown.EpicSummary
import me.parham1995.notes.ui.TaskWorkLine
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inScript

/**
 * The panel above an epic's note (`work-items.md` in daftar-linux's
 * `docs/specs/`, section 5.5): `Epic · active · 2/5 done · 1 blocked ·
 * 1 waiting · target 2026-12-20`, a part that is 0 or absent left out, and
 * under it the epic's open tasks by the note that holds them, each ticking
 * and opening as a task row does. Folded to its first line by the chevron.
 */
@Composable
fun EpicPanelView(
    panel: EpicPanel,
    folded: Boolean,
    onFold: (Boolean) -> Unit,
    onOpen: (TaskRow) -> Unit,
    modifier: Modifier = Modifier,
    onComplete: ((TaskRow) -> Unit)? = null,
    onOpenBlocker: ((WorkTaskRow) -> Unit)? = null,
    /** A task was held: its menu, with its work items. */
    onHold: ((TaskRow) -> Unit)? = null,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().clickable(
                    onClickLabel = stringResource(if (folded) R.string.epic_panel_unfold else R.string.epic_panel_fold),
                    role = Role.Button,
                ) { onFold(!folded) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LucideGlyph(if (folded) "chevron-right" else "chevron-down", size = 16.dp, autoMirror = true)
                LucideGlyph("milestone", size = 16.dp, tint = MaterialTheme.colorScheme.primary)
                Text(
                    summary(panel.card.summary),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!folded) {
                // At most part of the window, scrolled inside: an epic with
                // forty open tasks would otherwise push its note off the screen.
                val window = LocalWindowInfo.current.containerSize.height
                val most = with(LocalDensity.current) { (window * MAX_SHARE).toDp() }
                Column(
                    Modifier.heightIn(max = most).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    panel.groups.forEach { group ->
                        Text(
                            group.title,
                            style = MaterialTheme.typography.labelMedium.inScript(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        group.rows.forEach { row ->
                            PanelTask(row, panel, onOpen, onComplete, onOpenBlocker, onHold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelTask(
    row: TaskRow,
    panel: EpicPanel,
    onOpen: (TaskRow) -> Unit,
    onComplete: ((TaskRow) -> Unit)?,
    onOpenBlocker: ((WorkTaskRow) -> Unit)?,
    onHold: ((TaskRow) -> Unit)?,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                role = Role.Button,
                onLongClick = onHold?.let { hold -> { hold(row) } },
                onLongClickLabel = onHold?.let { stringResource(R.string.reschedule_action) },
            ) { onOpen(row) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LucideGlyph(
            "square",
            modifier =
                onComplete?.let { complete ->
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.task_complete_action),
                        role = Role.Checkbox,
                    ) { complete(row) }
                } ?: Modifier,
            contentDescription = stringResource(R.string.task_state_open),
        )
        Column(Modifier.weight(1f)) {
            Text(
                row.text,
                style = MaterialTheme.typography.bodyMedium.inScript(),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            TaskWorkLine(panel.marks[row.id], onOpenBlocker = onOpenBlocker)
        }
    }
}

/** The panel's first line in the phone's language, a part that is 0 or absent left out. */
@Composable
private fun summary(summary: EpicSummary): String =
    listOfNotNull(
        stringResource(R.string.epic_panel_title),
        summary.status,
        pluralStringResource(R.plurals.epics_done, summary.total, summary.done, summary.total).takeIf {
            summary.total >
                0
        },
        pluralStringResource(R.plurals.epics_blocked, summary.blocked, summary.blocked).takeIf { summary.blocked > 0 },
        pluralStringResource(R.plurals.epics_waiting, summary.waiting, summary.waiting).takeIf { summary.waiting > 0 },
        summary.target?.let { stringResource(R.string.epics_target, it.toString()) },
    ).joinToString(" · ")

/** The most of the window the panel's tasks take before they scroll. */
private const val MAX_SHARE = 0.4f

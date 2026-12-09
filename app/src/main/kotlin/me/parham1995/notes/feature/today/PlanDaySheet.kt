package me.parham1995.notes.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.obsidian.PlanSettings
import me.parham1995.notes.obsidian.PlannedTask
import me.parham1995.notes.obsidian.Timeline
import me.parham1995.notes.ui.AreaBadge
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.sheetProperties
import me.parham1995.notes.ui.theme.Accents
import java.time.format.DateTimeFormatter

/** Plan day's preview in a bottom sheet (`day-planning.md` §3.5); the form is [PlanDayForm]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlanDaySheet(
    preview: PlanPreview,
    areas: AreaMap,
    onLength: (Long, Int) -> Unit,
    onToggle: (Long) -> Unit,
    onPostpone: (List<Long>) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, properties = sheetProperties()) {
        PlanDayForm(preview, areas, onLength, onToggle, onPostpone, onApply)
    }
}

/**
 * The planned tasks in time order, each with its time, its area's badge, its
 * text, a check box to leave it out and its length as a chip; then the tasks
 * that do not fit, each with Postpone; then Apply. Apart from the sheet, so a
 * test can draw it.
 */
@Composable
internal fun PlanDayForm(
    preview: PlanPreview,
    areas: AreaMap,
    onLength: (Long, Int) -> Unit,
    onToggle: (Long) -> Unit,
    onPostpone: (List<Long>) -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val next = preview.next.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale))
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp)
            .testTag(PLAN_FORM_TAG),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.plan_title), style = MaterialTheme.typography.titleMedium.inScript())
        if (preview.plan.planned.isEmpty()) {
            Text(
                stringResource(R.string.plan_empty),
                style = MaterialTheme.typography.bodyMedium.inScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        preview.plan.planned.forEach { planned ->
            PlannedRow(
                planned = planned,
                checked = planned.task.key !in preview.skipped,
                onToggle = { onToggle(planned.task.key) },
                onLength = { onLength(planned.task.key, it) },
                areas = areas,
            )
        }
        val unfit = preview.plan.unfit
        if (unfit.isNotEmpty()) {
            Text(
                stringResource(R.string.plan_does_not_fit),
                style = MaterialTheme.typography.titleSmall.inScript(),
                color = Accents.red,
                modifier = Modifier.padding(top = 8.dp),
            )
            unfit.forEach { task ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        task.text,
                        style = MaterialTheme.typography.bodyMedium.inScript(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (task.key in preview.unfitRows) {
                        TextButton(onClick = { onPostpone(listOf(task.key)) }) {
                            Text(stringResource(R.string.plan_postpone, next))
                        }
                    }
                }
            }
            val all = unfit.map { it.key }.filter { it in preview.unfitRows }
            if (all.size > 1) {
                TextButton(onClick = { onPostpone(all) }) { Text(stringResource(R.string.plan_postpone_all, next)) }
            }
        }
        Button(
            onClick = onApply,
            enabled = preview.chosen.isNotEmpty(),
            modifier = Modifier.align(Alignment.End).testTag(PLAN_APPLY_TAG),
        ) { Text(stringResource(R.string.plan_apply)) }
    }
}

@Composable
private fun PlannedRow(
    planned: PlannedTask,
    checked: Boolean,
    onToggle: () -> Unit,
    onLength: (Int) -> Unit,
    areas: AreaMap,
) {
    var choosing by remember { mutableStateOf(false) }
    val length = Timeline.duration(planned.minutes)
    val said = stringResource(R.string.plan_length, length)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Checkbox(checked = checked, onCheckedChange = {
            onToggle()
        }, modifier = Modifier.testTag("plan-skip-${planned.task.key}"))
        Column(Modifier.weight(1f)) {
            Text(
                planned.range.replace('-', '–'),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                (planned.area ?: areas.areaOf(planned.task.path))?.let { AreaBadge(it) }
                Text(
                    planned.task.text,
                    style = MaterialTheme.typography.bodyMedium.inScript(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            AssistChip(
                onClick = { choosing = true },
                label = { Text(length) },
                modifier = Modifier.semantics { contentDescription = said }.testTag("plan-length-${planned.task.key}"),
            )
            DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                PlanSettings.CHOICES.forEach { minutes ->
                    DropdownMenuItem(
                        text = { Text(Timeline.duration(minutes)) },
                        onClick = {
                            choosing = false
                            onLength(minutes)
                        },
                    )
                }
            }
        }
    }
}

internal const val PLAN_FORM_TAG = "plan-day"
internal const val PLAN_APPLY_TAG = "plan-apply"

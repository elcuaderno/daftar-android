package me.parham1995.notes.feature.trackers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerKind
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.theme.Accents
import java.time.LocalDate

/** A value as it is shown: a number with its unit, which keep their order in a line of the other direction. */
internal fun Tracker.shown(value: String): String = unit?.let { "$FIRST_STRONG_ISOLATE$value $it$POP_ISOLATE" } ?: value

private const val FIRST_STRONG_ISOLATE = '\u2068'
private const val POP_ISOLATE = '\u2069'

/**
 * One tracker's row of the card (`trackers.md`, section 3): its name, and
 * what logs it, or its value once it is logged, which a tap changes. A vault
 * that cannot be written shows the value alone.
 */
@Composable
internal fun TrackerRow(
    log: TrackerLog,
    today: LocalDate,
    canWrite: Boolean,
    onLog: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tracker = log.tracker
    // Its chips and their Other… need the width; a box and a number sit beside the name.
    if (tracker.kind == TrackerKind.TEXT && canWrite) {
        Column(modifier.fillMaxWidth()) {
            Name(tracker)
            TrackerEntry(log, today, onLog)
        }
        return
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Name(tracker, Modifier.weight(1f))
        if (canWrite) {
            TrackerEntry(log, today, onLog)
        } else {
            val value = log.on(today)?.value
            Text(
                when {
                    value == null -> stringResource(R.string.tracker_not_logged)
                    tracker.kind == TrackerKind.CHECK -> stringResource(R.string.tracker_logged)
                    else -> tracker.shown(value)
                }.inPersianFont(),
                style = MaterialTheme.typography.bodyMedium.inScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Name(
    tracker: Tracker,
    modifier: Modifier = Modifier,
) = Text(
    tracker.name.inPersianFont(),
    style = MaterialTheme.typography.bodyLarge.inScript(),
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/** What logs [day]: a round box, a field, or chips with Other…; the value, once there is one, until it is tapped. */
@Composable
internal fun TrackerEntry(
    log: TrackerLog,
    day: LocalDate,
    onLog: (String) -> Unit,
    /** Open at the field, with the keyboard: a widget's tap, or a day of the page. */
    asked: Boolean = false,
) {
    val tracker = log.tracker
    val value = log.on(day)?.value
    if (tracker.kind == TrackerKind.CHECK) {
        RoundBox(tracker, checked = value != null, onLog = { onLog("") })
        return
    }
    // Back to the value when it changes: what was typed is in the note.
    var changing by rememberSaveable(tracker.id, day, value) { mutableStateOf(asked) }
    if (value != null && !changing) {
        val change = stringResource(R.string.tracker_change, tracker.name)
        TextButton(onClick = { changing = true }, contentPadding = PaddingValues(0.dp)) {
            Text(
                tracker.shown(value).inPersianFont(),
                style = MaterialTheme.typography.titleMedium.inScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = "${tracker.shown(value)}, $change" },
            )
        }
        return
    }
    if (tracker.kind == TrackerKind.NUMBER) {
        ValueField(
            tracker = tracker,
            typed = value.orEmpty(),
            hint = log.before(day)?.value,
            focused = changing,
            onLog = onLog,
            modifier = Modifier.width(FIELD_WIDTH),
        )
    } else {
        TextChoices(tracker, value, asked, onLog)
    }
}

/** A check's round box. Logged, it stays: a tap that was wrong is taken back with Undo. */
@Composable
private fun RoundBox(
    tracker: Tracker,
    checked: Boolean,
    onLog: () -> Unit,
) {
    IconButton(
        onClick = onLog,
        enabled = !checked,
        modifier =
            Modifier.testTag("tracker-box-${tracker.id}").semantics {
                role = Role.Checkbox
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            },
    ) {
        LucideGlyph(
            if (checked) "circle-check" else "circle",
            size = 26.dp,
            tint = if (checked) Accents.springGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            contentDescription = tracker.name,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextChoices(
    tracker: Tracker,
    value: String?,
    asked: Boolean,
    onLog: (String) -> Unit,
) {
    var typing by rememberSaveable(tracker.id) { mutableStateOf(tracker.options.isEmpty()) }
    Column(Modifier.fillMaxWidth()) {
        if (tracker.options.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tracker.options.forEach { option ->
                    FilterChip(
                        selected = option == value,
                        onClick = { onLog(option) },
                        label = { Text(option.inPersianFont()) },
                    )
                }
                FilterChip(
                    selected = typing,
                    onClick = { typing = !typing },
                    label = { Text(stringResource(R.string.tracker_other)) },
                )
            }
        }
        if (typing) {
            ValueField(
                tracker = tracker,
                typed = value?.takeIf { it !in tracker.options }.orEmpty(),
                hint = null,
                focused = tracker.options.isNotEmpty() || asked,
                onLog = onLog,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A field that logs what is typed in it, with Done on the keyboard or its tick; nothing while it does not fit. */
@Composable
private fun ValueField(
    tracker: Tracker,
    typed: String,
    hint: String?,
    focused: Boolean,
    onLog: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable(tracker.id, typed) { mutableStateOf(typed) }
    val focus = remember { FocusRequester() }
    if (focused) LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
    val fits = tracker.cleaned(text) != null
    val log = { if (fits) onLog(text) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = true,
        placeholder = hint?.let { { Text(it) } },
        suffix = tracker.unit?.let { { Text(it) } },
        trailingIcon = {
            IconButton(onClick = log, enabled = fits) {
                LucideGlyph(
                    "check",
                    size = 20.dp,
                    tint = if (fits) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    contentDescription = stringResource(R.string.tracker_log, tracker.name),
                )
            }
        },
        isError = text.isNotBlank() && !fits,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = if (tracker.kind == TrackerKind.NUMBER) KeyboardType.Decimal else KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { log() }),
        modifier =
            modifier
                .widthIn(max = 480.dp)
                .focusRequester(focus)
                .semantics { contentDescription = tracker.name }
                .testTag("tracker-field-${tracker.id}"),
    )
}

/** Room for `120.45`, a unit of two letters and the tick. */
private val FIELD_WIDTH = 190.dp

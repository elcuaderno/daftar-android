package me.parham1995.notes.feature.shopping

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.sheetProperties

/** The section what is added goes in, a shop most often; a tap offers [sections] and a new one. */
@Composable
internal fun SectionChip(
    section: String?,
    sections: List<String>,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    Box(modifier) {
        AssistChip(
            onClick = { open = true },
            label = {
                val said =
                    section?.let { stringResource(R.string.shopping_in, it) }
                        ?: stringResource(R.string.shopping_section_none)
                Text(said.inPersianFont(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            leadingIcon = { LucideGlyph("store", size = 16.dp) },
            modifier = Modifier.testTag(SHOPPING_SECTION_TAG),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sections.forEach { name ->
                DropdownMenuItem(
                    text = { Text(name.inPersianFont(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        open = false
                        onChoose(name)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.shopping_section_new)) },
                onClick = {
                    open = false
                    naming = true
                },
            )
        }
    }
    if (naming) {
        NewSectionDialog(
            onDismiss = { naming = false },
            onName = {
                naming = false
                onChoose(it)
            },
        )
    }
}

/** Where [item] may go: every one of [sections] but its own, and a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoveSheet(
    item: String,
    sections: List<String>,
    onMove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) {
        NewSectionDialog(onDismiss = onDismiss, onName = onMove)
        return
    }
    ModalBottomSheet(onDismissRequest = onDismiss, properties = sheetProperties()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                item.inPersianFont(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                stringResource(R.string.reschedule_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            sections.forEach { name -> ListItem(onClick = { onMove(name) }) { Text(name.inPersianFont()) } }
            if (sections.isNotEmpty()) HorizontalDivider()
            ListItem(onClick = { naming = true }) { Text(stringResource(R.string.shopping_section_new)) }
        }
    }
}

/** A section that is not in the note yet. Its heading is written with the first item that goes under it. */
@Composable
private fun NewSectionDialog(
    onDismiss: () -> Unit,
    onName: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    // Only the marks of a heading are no name.
    val named = name.trim().trimStart('#').isNotBlank()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { ignoringFailure { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.shopping_section_name)) },
                singleLine = true,
                keyboardOptions =
                    KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                keyboardActions = KeyboardActions(onDone = { if (named) onName(name.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onName(name.trim()) }, enabled = named) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** [sections] with the [chosen] one, which has no heading yet when its name is new. */
internal fun withChosen(
    sections: List<String>,
    chosen: String?,
): List<String> = (sections + listOfNotNull(chosen)).distinct()

const val SHOPPING_SECTION_TAG = "shopping-section"

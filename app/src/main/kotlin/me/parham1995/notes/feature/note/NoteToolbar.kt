package me.parham1995.notes.feature.note

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.ui.CommandTitles
import me.parham1995.notes.ui.icon.LucideGlyph

/**
 * The note's toolbar, at the bottom where the thumb is (the redesign's wave 2
 * on the phone, `redesign.md` in daftar-linux's `docs/specs/`): Outline, Find,
 * the links when the note has backlinks, Edit and More, in that order.
 *
 * Every one of them sat in the top bar, a stretch away from the hand holding
 * the phone. It floats over the note and leaves with the first scroll down,
 * back on the first scroll up ([scrollBehavior]); with a screen reader on it
 * stays, as Material's floating toolbar does by itself. The note screen
 * hides the tab bar, so nothing else is at the bottom.
 *
 * [onEdit] null is a note that is not edited here (a week note the app
 * writes); [writes] false is a read-only vault, where Edit is shown and off.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NoteToolbar(
    enabled: Boolean,
    finding: Boolean,
    links: Int,
    onOutline: () -> Unit,
    onFind: () -> Unit,
    onLinks: () -> Unit,
    onEdit: (() -> Unit)?,
    writes: Boolean,
    modifier: Modifier = Modifier,
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    more: @Composable () -> Unit,
) {
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier.testTag(NOTE_TOOLBAR_TAG),
        colors = FloatingToolbarDefaults.standardFloatingToolbarColors(),
        scrollBehavior = scrollBehavior,
    ) {
        IconButton(onClick = onOutline, enabled = enabled) {
            Icon(Icons.AutoMirrored.Filled.List, contentDescription = stringResource(R.string.note_outline))
        }
        IconButton(onClick = onFind, enabled = enabled) {
            LucideGlyph(
                if (finding) "x" else "text-search",
                size = ICON,
                contentDescription = stringResource(if (finding) R.string.action_close else R.string.note_find),
            )
        }
        // The count is the useful part: it says whether opening the sheet is worth it.
        if (links > 0) {
            val said = pluralStringResource(R.plurals.note_links, links, links)
            IconButton(onClick = onLinks, enabled = enabled) {
                // A count, not an alarm: the accent, not the error red.
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) { Text("$links") }
                    },
                ) {
                    LucideGlyph("link", size = ICON, contentDescription = said)
                }
            }
        }
        // The one that changes the note, so it stands out as the toolbar's main action.
        if (onEdit != null) {
            FilledTonalIconButton(onClick = onEdit, enabled = writes && enabled) {
                LucideGlyph(
                    "square-pen",
                    size = ICON,
                    contentDescription = stringResource(CommandTitles.of("note.edit")),
                )
            }
        }
        more()
    }
}

/** The note's toolbar, for tests to find. */
const val NOTE_TOOLBAR_TAG = "note-toolbar"

private val ICON = 20.dp

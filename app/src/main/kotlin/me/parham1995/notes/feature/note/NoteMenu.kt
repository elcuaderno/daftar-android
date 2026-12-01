package me.parham1995.notes.feature.note

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.Pin
import me.parham1995.notes.data.PinStore
import me.parham1995.notes.ui.CommandTitles
import me.parham1995.notes.ui.icon.LucideGlyph
import javax.inject.Inject

/**
 * The things done to a note rather than in it, behind one button, in the
 * four groups of `redesign.md` in notes-linux's `docs/specs/`, section 9.4:
 * Write, Note, Share and Home screen, each led by a small label. Edit is the
 * bar's own button beside it, and Sync is the Notes tab's.
 *
 * [onSortTasks], [onAddTask] and [onProperties] are null where the note
 * cannot be written, which hides them; a group left with no item is not
 * drawn, its label with it.
 */
@Composable
fun NoteMenu(
    enabled: Boolean,
    pinned: Boolean,
    onShare: () -> Unit,
    onTogglePin: () -> Unit,
    speaking: Boolean = false,
    onReadAloud: () -> Unit = {},
    onAddWidget: () -> Unit = {},
    onSharePdf: () -> Unit = {},
    onPlaces: () -> Unit = {},
    onSortTasks: (() -> Unit)? = null,
    onAddTask: (() -> Unit)? = null,
    /**
     * False in a read-only vault: the items that write are shown, and off.
     * Properties stays on: it is where a note's properties and its Concept
     * row are read, and what it writes is refused like any other write.
     */
    writes: Boolean = true,
    onProperties: (() -> Unit)? = null,
    onHistory: () -> Unit = {},
    onGraph: () -> Unit = {},
    onCopyLink: () -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun item(
        @StringRes title: Int,
        icon: String,
        onClick: () -> Unit,
        on: Boolean = true,
        checked: Boolean? = null,
    ) = DropdownMenuItem(
        text = { Text(stringResource(title)) },
        leadingIcon = { LucideGlyph(icon, size = 18.dp) },
        trailingIcon = checked?.takeIf { it }?.let { { LucideGlyph("check", size = 18.dp) } },
        enabled = on,
        onClick = {
            open = false
            onClick()
        },
    )
    Box {
        IconButton(onClick = { open = true }, enabled = enabled) {
            LucideGlyph(
                "ellipsis-vertical",
                size = 20.dp,
                contentDescription = stringResource(R.string.note_more),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val write = listOfNotNull(onAddTask, onSortTasks, onProperties)
            if (write.isNotEmpty()) {
                GroupLabel(R.string.note_menu_write)
                onAddTask?.let { item(CommandTitles.of("note.add-task"), "list-plus", it, on = writes) }
                onSortTasks?.let { item(CommandTitles.of("structure.sort-tasks"), "list-checks", it, on = writes) }
                onProperties?.let { item(CommandTitles.of("note.properties"), "sliders-horizontal", it) }
                HorizontalDivider()
            }
            GroupLabel(R.string.note_menu_note)
            item(CommandTitles.of("note.places"), "map-pin", onPlaces)
            item(CommandTitles.of("note.history"), "history", onHistory)
            item(CommandTitles.of("note.graph"), "waypoints", onGraph)
            item(CommandTitles.of("edit.read-aloud"), "volume-2", onReadAloud, checked = speaking)
            HorizontalDivider()
            GroupLabel(R.string.note_menu_share)
            item(CommandTitles.of("note.share"), "share-2", onShare)
            item(CommandTitles.of("note.copy-link"), "link", onCopyLink)
            item(CommandTitles.of("note.export-pdf"), "file-text", onSharePdf)
            HorizontalDivider()
            GroupLabel(R.string.note_menu_home_screen)
            item(CommandTitles.of("note.pin"), "pin", onTogglePin, checked = pinned)
            item(CommandTitles.of("note.widget"), "sticky-note", onAddWidget)
        }
    }
}

/**
 * The note's primary action: Edit, beside the menu, off in a read-only vault.
 * [onEdit] null is a note that is not edited here (a week note the app writes).
 */
@Composable
fun EditButton(
    onEdit: (() -> Unit)?,
    writes: Boolean,
) {
    if (onEdit == null) return
    IconButton(onClick = onEdit, enabled = writes) {
        LucideGlyph("square-pen", size = 20.dp, contentDescription = stringResource(CommandTitles.of("note.edit")))
    }
}

/** A small label over a group of the menu. */
@Composable
private fun GroupLabel(
    @StringRes text: Int,
) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp).semantics { heading() },
    )
}

/**
 * Whether the note on screen is pinned to the home screen.
 *
 * Its own view model rather than more of [NoteViewModel]'s: the pin belongs to
 * the note's vault and path, which the note screen already has, and nothing
 * else about reading a note cares.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PinViewModel
    @Inject
    constructor(
        private val pins: PinStore,
    ) : ViewModel() {
        private val note = MutableStateFlow<Pin?>(null)

        val pinned: StateFlow<Boolean> =
            note
                .flatMapLatest { pin -> pin?.let { pins.isPinned(it.vaultId, it.path) } ?: flowOf(false) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

        /** Follows the note now on screen. */
        fun track(
            vaultId: Long,
            path: String,
        ) {
            note.value = Pin(vaultId, path)
        }

        /** The write, for a caller that has to know it is done; null with no note to pin. */
        fun toggle(): Job? {
            val pin = note.value ?: return null
            return viewModelScope.launch { pins.toggle(pin.vaultId, pin.path) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }

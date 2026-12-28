package me.parham1995.notes.feature.drawer

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.data.VaultItem
import me.parham1995.notes.feature.dates.DATES_ICON
import me.parham1995.notes.feature.note.rememberLinkOpener
import me.parham1995.notes.feature.review.REVIEW_ICON
import me.parham1995.notes.feature.shopping.SHOPPING_ICON
import me.parham1995.notes.feature.trackers.TRACKERS_ICON
import me.parham1995.notes.markdown.Areas
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.PlaceCounts
import me.parham1995.notes.obsidian.DrawerPlaces
import me.parham1995.notes.obsidian.DrawerSection
import me.parham1995.notes.obsidian.Place
import me.parham1995.notes.ui.BookmarkActions
import me.parham1995.notes.ui.ItemRow
import me.parham1995.notes.ui.bookmarkItems
import me.parham1995.notes.ui.bookmarkNodes
import me.parham1995.notes.ui.glyphOf
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.render.Attachments

/**
 * Somewhere else to go, without leaving where you are.
 *
 * The reader had one way to reach another file: back out to the browser, which
 * loses the note on screen and the place in it. That is fine for starting a
 * session and wrong for the thing this vault is actually used for -- following
 * a thought across four notes and back.
 *
 * What it offers, in the order the answer is usually in: type a name; the tabs
 * already open; the last few notes; and the folder this note sits in, walked a
 * level at a time. Nothing here is a second browser -- the browser is one tap
 * away and does the whole tree properly.
 */
@Composable
fun FileDrawerSheet(
    state: FileDrawerUiState,
    viewModel: FileDrawerViewModel,
    onOpenNote: (Long) -> Unit,
    onOpenNoteInNewTab: (Long) -> Unit,
    onBrowseFolder: (String) -> Unit,
    /** A bookmarked heading: the note, and where in it to land. */
    onOpenHeading: (Long, String) -> Unit,
    onSearch: (String) -> Unit,
    /** A file that is not a note, by its path: a PDF to read, anything else for another app. */
    onOpenFile: (String) -> Unit = {},
    /** The Epics board (`work-items.md`, section 5.4). */
    onOpenEpics: () -> Unit = {},
    /** A place by its id (`inbox`, `today`, `upcoming`, `tasks`), `redesign.md` section 3.1. */
    onOpenPlace: (String) -> Unit = {},
    /** Settings, the drawer's footer row; null draws none. */
    onOpenSettings: (() -> Unit)? = null,
) {
    val places by viewModel.places.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val noteMissing = stringResource(R.string.note_missing)
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    // Shut again on a vault switch: the keys are positions in one vault's tree.
    var openGroups by remember(bookmarks.vaultId) { mutableStateOf(emptySet<String>()) }
    val openLink = rememberLinkOpener()
    val bookmarkActions =
        BookmarkActions(
            onNote = { id, heading -> if (heading == null) onOpenNote(id) else onOpenHeading(id, heading) },
            // Walked here, like any other folder the drawer shows.
            onFolder = viewModel::openFolder,
            onSearch = onSearch,
            onUrl = openLink,
            onMissing = { Toast.makeText(context, noteMissing, Toast.LENGTH_SHORT).show() },
            onToggleGroup = { key -> openGroups = if (key in openGroups) openGroups - key else openGroups + key },
        )

    ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            VaultHeader(state, viewModel, onBrowseFolder)
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::setQuery,
                label = { Text(stringResource(R.string.drawer_filter)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                trailingIcon = {
                    if (state.filtering) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            LucideGlyph("x", size = 18.dp, contentDescription = stringResource(R.string.action_clear))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

        LazyColumn(Modifier.fillMaxWidth()) {
            if (state.filtering) {
                if (state.matches.isEmpty() && state.baseMatches.isEmpty()) {
                    item { Empty(stringResource(R.string.search_no_match)) }
                }
                items(state.matches, key = { "match-${it.id}" }) { note ->
                    NoteRow(note, onOpenNote, onOpenNoteInNewTab)
                }
                // A base is opened as the file it is, in a sheet over the note.
                items(state.baseMatches, key = { "base-$it" }) { path ->
                    ItemRow(
                        title = path.substringAfterLast('/').removeSuffix(".base"),
                        subtitle = path.substringBeforeLast('/', "").ifEmpty { null },
                        icon = null,
                        defaultIcon = Attachments.iconOf(path),
                        onClick = { onOpenFile(path) },
                    )
                }
                return@LazyColumn
            }

            placeRows(places, DrawerSection.NOW, onOpenPlace, onOpenEpics, viewModel::focus)
            placeRows(places, DrawerSection.WORK, onOpenPlace, onOpenEpics, viewModel::focus)
            placeRows(places, DrawerSection.AREAS, onOpenPlace, onOpenEpics, viewModel::focus)

            if (state.tabs.size > 1) {
                item { SectionLabel(stringResource(R.string.drawer_open)) }
                items(state.tabs, key = { "tab-${it.index}-${it.noteId}" }) { tab ->
                    TabRow(tab, viewModel)
                }
            }

            if (bookmarks.items.isNotEmpty() && DrawerPlaces.BOOKMARKS in places.rows(DrawerSection.NOTES)) {
                item { SectionLabel(stringResource(R.string.bookmarks_title)) }
                bookmarkItems(bookmarkNodes(bookmarks, openGroups), openGroups, bookmarkActions)
            }

            if (state.recent.isNotEmpty() && DrawerPlaces.RECENT in places.rows(DrawerSection.NOTES)) {
                item { SectionLabel(stringResource(R.string.drawer_recent)) }
                items(state.recent, key = { "recent-${it.id}" }) { note ->
                    NoteRow(note, onOpenNote, onOpenNoteInNewTab)
                }
            }

            if (DrawerPlaces.FILES in places.rows(DrawerSection.NOTES)) {
                folderRows(state, viewModel, onOpenNote, onOpenNoteInNewTab, onOpenFile)
            }
            onOpenSettings?.let { settings ->
                item(key = "settings") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    ItemRow(
                        title = stringResource(R.string.command_app_settings),
                        icon = null,
                        defaultIcon = "settings",
                        onClick = settings,
                    )
                }
            }
        }
    }
}

/** The folder being walked: its way up, its notes and folders, or that it is empty. */
private fun LazyListScope.folderRows(
    state: FileDrawerUiState,
    viewModel: FileDrawerViewModel,
    onOpenNote: (Long) -> Unit,
    onOpenNoteInNewTab: (Long) -> Unit,
    onOpenFile: (String) -> Unit,
) {
    item { SectionLabel(state.folder.ifEmpty { stringResource(R.string.drawer_root) }) }
    state.parent?.let { up ->
        item {
            ItemRow(
                title = up.substringAfterLast('/').ifEmpty { stringResource(R.string.drawer_root) },
                icon = null,
                defaultIcon = "corner-left-up",
                onClick = { viewModel.openFolder(up) },
            )
        }
    }
    items(state.items, key = { "item-${it.item.path}" }) { row ->
        val item = row.item
        ItemRow(
            title = item.name,
            icon = row.icon,
            logo = row.logo,
            defaultIcon =
                when {
                    item.isFolder -> "folder"
                    item.isAttachment -> Attachments.iconOf(item.path)
                    else -> "file-text"
                },
            // A folder opens in the drawer; its own note, when it has
            // one, is what holding it asks for. The browser is where
            // the whole tree lives, and it is one tap up in the header.
            onClick = {
                when (val tap = drawerTap(item)) {
                    is DrawerTap.Folder -> viewModel.openFolder(tap.path)
                    is DrawerTap.Note -> onOpenNote(tap.id)
                    is DrawerTap.File -> onOpenFile(tap.path)
                }
            },
            onLongClick = {
                item.noteId?.let { if (item.isFolder) onOpenNote(it) else onOpenNoteInNewTab(it) }
            },
            underline = item.isFolder && item.noteId != null,
        )
    }
    if (state.items.isEmpty()) {
        item { Empty(stringResource(R.string.drawer_folder_empty)) }
    }
}

/**
 * One section of the drawer's places, under its label: a row a place, with
 * its icon and its count (0 draws nothing); an area's row sets the focus to
 * it and shows Tasks, as the chips do.
 */
private fun LazyListScope.placeRows(
    places: DrawerPlacesState,
    section: DrawerSection,
    onOpenPlace: (String) -> Unit,
    onOpenEpics: () -> Unit,
    onFocus: (Focus?) -> Unit,
) {
    val rows = places.rows(section)
    if (rows.isEmpty()) return
    item(key = "section-${section.name}") { SectionLabel(stringResource(section.title)) }
    items(rows, key = { "place-$it" }, contentType = { "place" }) { id ->
        val area = DrawerPlaces.areaOf(id)
        val counts = places.counts
        val focus = area?.let { if (it == Areas.NONE) Focus.NoArea else Focus.On(it) }
        val selected = focus != null && focus == places.places.focus
        PlaceRow(
            id = id,
            title =
                when {
                    area == Areas.NONE -> stringResource(R.string.area_none)
                    area != null ->
                        places.places.areas
                            .area(area)
                            ?.name ?: area
                    else -> stringResource(placeTitle(id))
                },
            icon =
                if (area != null) {
                    places.places.areas
                        .area(area)
                        ?.icon ?: "dot"
                } else {
                    placeIcon(id)
                },
            count = (if (area != null) counts.areas[area] else countOf(id, counts)) ?: 0,
            focused = selected,
            onClick = {
                when {
                    // A second tap on the focused area clears the focus (section 3.2).
                    focus != null -> {
                        onFocus(if (selected) null else focus)
                        onOpenPlace(Place.TASKS.id)
                    }
                    id == Place.EPICS.id -> onOpenEpics()
                    else -> onOpenPlace(id)
                }
            },
        )
    }
}

/**
 * One place of the drawer: its icon, its name and its count (0 draws none),
 * washed when it is the focused area. To a screen reader it is one element
 * named in words with its count, as `redesign.md` section 3.8 has it --
 * "Today, 5 tasks", "Inbox, 4 items", "HatchUp, 7 open tasks, focused" --
 * where it was the name, then a bare number, read as two.
 */
@Composable
internal fun PlaceRow(
    id: String,
    title: String,
    icon: String,
    count: Int,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val spoken =
        when {
            count == 0 -> title
            id == Place.INBOX.id -> pluralStringResource(R.plurals.place_spoken_items, count, title, count)
            id == Place.JOB_SEARCH.id -> pluralStringResource(R.plurals.place_spoken_applications, count, title, count)
            DrawerPlaces.areaOf(
                id,
            ) != null -> pluralStringResource(R.plurals.place_spoken_open_tasks, count, title, count)
            else -> pluralStringResource(R.plurals.place_spoken_tasks, count, title, count)
        }
    val focusedWord = stringResource(R.string.area_focused)
    ItemRow(
        title = title,
        icon = null,
        defaultIcon = icon,
        onClick = onClick,
        trailing = count.takeIf { it > 0 }?.let { n -> { Text("$n", style = MaterialTheme.typography.labelMedium) } },
        modifier =
            Modifier
                .then(if (focused) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
                .semantics(mergeDescendants = true) {
                    contentDescription = spoken
                    if (focused) {
                        stateDescription = focusedWord
                        selected = true
                    }
                },
        // The name and the count are said once, in [spoken].
        spoken = true,
    )
}

/** The count a place's row shows (section 3.2); null for a place that counts nothing. */
private fun countOf(
    id: String,
    counts: PlaceCounts,
): Int? =
    when (id) {
        Place.INBOX.id -> counts.inbox
        Place.TODAY.id -> counts.today
        Place.TASKS.id -> counts.tasks
        Place.JOB_SEARCH.id -> counts.jobSearch
        else -> null
    }

@StringRes
private fun placeTitle(id: String): Int =
    when (id) {
        Place.INBOX.id -> R.string.place_inbox
        Place.TODAY.id -> R.string.tasks_view_today
        Place.UPCOMING.id -> R.string.upcoming_title
        Place.TASKS.id -> R.string.tasks_title
        Place.EPICS.id -> R.string.epics_title
        Place.JOB_SEARCH.id -> R.string.place_job_search
        Place.TRACKERS.id -> R.string.place_trackers
        Place.DATES_AHEAD.id -> R.string.place_dates_ahead
        Place.SHOPPING.id -> R.string.place_shopping
        DrawerPlaces.REVIEW_LATE -> R.string.review_late_title
        else -> R.string.place_review
    }

/** A place's icon (`redesign.md`, section 11.3), as the empty states draw it. */
private fun placeIcon(id: String): String =
    when (id) {
        Place.INBOX.id -> glyphOf("inbox")
        Place.TODAY.id -> glyphOf("today")
        Place.UPCOMING.id -> glyphOf("upcoming")
        Place.TASKS.id -> glyphOf("ready")
        Place.EPICS.id -> glyphOf("epics")
        Place.JOB_SEARCH.id -> glyphOf("jobs")
        Place.TRACKERS.id -> TRACKERS_ICON
        Place.DATES_AHEAD.id -> DATES_ICON
        Place.SHOPPING.id -> SHOPPING_ICON
        DrawerPlaces.REVIEW_LATE -> REVIEW_ICON
        else -> glyphOf("cards")
    }

private val DrawerSection.title: Int
    @StringRes get() =
        when (this) {
            DrawerSection.NOW -> R.string.drawer_now
            DrawerSection.WORK -> R.string.drawer_work
            DrawerSection.AREAS -> R.string.drawer_areas
            DrawerSection.NOTES -> R.string.drawer_notes
        }

/** Which vault this is, and a way into the browser for the whole tree. */
@Composable
private fun VaultHeader(
    state: FileDrawerUiState,
    viewModel: FileDrawerViewModel,
    onBrowseFolder: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box {
            TextButton(onClick = { open = true }, enabled = state.vaults.size > 1) {
                Text(
                    text = state.vaultLabel,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (state.vaults.size > 1) {
                    LucideGlyph("chevron-down", size = 16.dp, contentDescription = null)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                state.vaults.forEach { (id, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            viewModel.switchVault(id)
                            open = false
                        },
                    )
                }
            }
        }
        IconButton(onClick = { onBrowseFolder(state.folder) }) {
            LucideGlyph(
                "folder-tree",
                size = 20.dp,
                contentDescription = stringResource(R.string.drawer_browse_all),
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                .semantics { heading() },
    )
}

@Composable
private fun Empty(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun NoteRow(
    note: DrawerNote,
    onOpenNote: (Long) -> Unit,
    onOpenNoteInNewTab: (Long) -> Unit,
) {
    ItemRow(
        title = note.title,
        icon = note.icon,
        defaultIcon = "file-text",
        // The folder underneath, because this vault has 110 duplicated
        // basenames in it and a list of titles alone cannot be chosen from.
        subtitle = note.folder,
        onClick = { onOpenNote(note.id) },
        onLongClick = { onOpenNoteInNewTab(note.id) },
    )
}

/** One open tab: switch to it, or shut it. */
@Composable
private fun TabRow(
    tab: DrawerTab,
    viewModel: FileDrawerViewModel,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { viewModel.selectTab(tab.index) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LucideGlyph(
            name = if (tab.active) "dot" else "file-text",
            size = 20.dp,
            tint =
                if (tab.active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            contentDescription = null,
        )
        Text(
            text = tab.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (tab.active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { viewModel.closeTab(tab.index) }) {
            LucideGlyph("x", size = 16.dp, contentDescription = stringResource(R.string.action_close))
        }
    }
}

/** What a tap on a row of the drawer's folder listing asks for. */
internal sealed interface DrawerTap {
    data class Folder(
        val path: String,
    ) : DrawerTap

    data class Note(
        val id: Long,
    ) : DrawerTap

    data class File(
        val path: String,
    ) : DrawerTap
}

/**
 * A folder opens in the drawer, a note in the reader, and anything else -- a
 * PDF, a picture -- the way an attachment in a note does. That last one was
 * listed, drawn and inert: a tap on it did nothing at all.
 */
internal fun drawerTap(item: VaultItem): DrawerTap {
    val note = item.noteId
    return when {
        item.isFolder -> DrawerTap.Folder(item.path)
        note != null -> DrawerTap.Note(note)
        else -> DrawerTap.File(item.path)
    }
}

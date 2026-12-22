package me.parham1995.notes.feature.search

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBar
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSearchBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.feature.create.CreationViewModel
import me.parham1995.notes.feature.create.NewNoteSheet
import me.parham1995.notes.icons.IconSpec
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.icon.VaultIcon
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.noteTitleKey
import me.parham1995.notes.ui.sharedBoundsIn
import me.parham1995.notes.ui.text

@Composable
fun SearchScreen(
    onOpenNote: (Long) -> Unit,
    onOpenNoteInNewTab: (Long) -> Unit,
    initialQuery: String = "",
    /** A note just made from the empty state's New note, to open in the editor. */
    onOpenNew: (Long) -> Unit = onOpenNote,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val creation: CreationViewModel = hiltViewModel()
    val creating by creation.state.collectAsStateWithLifecycle()
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    // Why a note was not made (one of that name is there already, a write
    // refused): the screen has no snackbar, so the system says it.
    val context = LocalContext.current
    val made = creating.message?.text()
    LaunchedEffect(made) {
        made?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            creation.dismissMessage()
        }
    }
    naming?.let { name ->
        NewNoteSheet(
            folder = "",
            initialName = name,
            templateOf = creation::templateOf,
            onDismiss = { naming = null },
            onCreate = { typed ->
                naming = null
                creation.createNote("", typed, "", onOpenNew)
            },
        )
    }
    LaunchedEffect(initialQuery) { viewModel.start(initialQuery) }

    // The bar's own text, kept in step with the query the view model holds:
    // typed here it goes there, and a query set there (a link, Clear, a
    // recent search) comes back here.
    val text = rememberTextFieldState(state.query)
    val bar = rememberSearchBarState()
    LaunchedEffect(text) { snapshotFlow { text.text.toString() }.collect(viewModel::onQueryChange) }
    LaunchedEffect(state.query) {
        if (text.text.toString() != state.query) text.setTextAndPlaceCursorAtEnd(state.query)
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val opened = { id: Long ->
        viewModel.keep()
        onOpenNote(id)
    }
    val openedInNewTab = { id: Long ->
        viewModel.keep()
        onOpenNoteInNewTab(id)
    }

    Column(Modifier.fillMaxSize()) {
        // The status bar's height, once: on a phone the tab frame above has
        // applied and consumed it already, and beside the rail on a tablet
        // nothing has, so without this the field sat under the clock.
        SearchBar(
            state = bar,
            inputField = {
                SearchBarDefaults.InputField(
                    textFieldState = text,
                    searchBarState = bar,
                    onSearch = { query ->
                        viewModel.keep(query)
                        keyboard?.hide()
                    },
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = viewModel::clear) {
                                Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    modifier = Modifier.testTag(SEARCH_FIELD_TAG),
                )
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
        )

        if (state.searching) LinearProgressIndicator(Modifier.fillMaxWidth())

        LazyColumn(Modifier.fillMaxSize()) {
            // Jumping straight to a note by name is what most searches want,
            // so it sits above the full-text results rather than below them.
            if (state.quick.isNotEmpty()) {
                item(key = "notes", contentType = "label") { Label(stringResource(R.string.label_notes)) }
                items(state.quick, key = { "q-${it.note.id}" }, contentType = { "note" }) { row ->
                    ResultRow(
                        icon = row.icon,
                        onClick = { opened(row.note.id) },
                        onLongClick = { openedInNewTab(row.note.id) },
                        dimmed = row.note.deprecated,
                    ) {
                        Text(
                            row.note.title.ifBlank { row.note.name },
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.sharedBoundsIn(noteTitleKey(row.note.id)),
                        )
                        Text(
                            row.note.path,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    HorizontalDivider()
                }
            }

            if (state.hits.isNotEmpty()) {
                item(key = "hits", contentType = "label") { Label(stringResource(R.string.search_full_text)) }
                items(state.hits, key = { "h-${it.hit.noteId}" }, contentType = { "hit" }) { row ->
                    ResultRow(
                        icon = row.icon,
                        onClick = { opened(row.hit.noteId) },
                        onLongClick = { openedInNewTab(row.hit.noteId) },
                        spacing = 2.dp,
                        dimmed = row.hit.deprecated,
                    ) {
                        Text(row.hit.title, style = MaterialTheme.typography.bodyMedium)
                        // A folder searched on its own has no excerpt, only a
                        // place; an empty line where one would be says less.
                        if (row.hit.snippet.isBlank()) {
                            Text(
                                row.hit.path,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            AutoDirection(row.hit.snippet) {
                                Text(
                                    text =
                                        row.hit.snippet
                                            .highlighted()
                                            .inPersianFont(),
                                    style = MaterialTheme.typography.bodySmall.inScript(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }

            // What the box understands, where there is nothing else to show.
            // Operators nobody knows about are operators nobody uses.
            if (state.query.isBlank() && state.recent.isNotEmpty()) {
                item(key = "recent", contentType = "label") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Label(stringResource(R.string.search_recent)) }
                        TextButton(onClick = viewModel::forgetRecent, modifier = Modifier.padding(end = 8.dp)) {
                            Text(stringResource(R.string.action_clear))
                        }
                    }
                }
                items(state.recent, key = { "r-$it" }, contentType = { "recent" }) { query ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.onQueryChange(query) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LucideGlyph("history", size = 20.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            query,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (state.query.isBlank()) {
                item {
                    Text(
                        stringResource(R.string.search_syntax),
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.query.isNotBlank() && !state.searching && state.quick.isEmpty() && state.hits.isEmpty()) {
                item {
                    // The phone has no search by meaning: the action is a note of that name.
                    EmptyStateView(
                        EmptyStates.search(state.query, meaning = false, writable = creating.canWrite),
                        onAction = { action -> if (action is EmptyAction.NewNote) naming = action.name },
                    )
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * FTS5's `snippet()` marks matches with the delimiters it was given; this turns
 * those into real emphasis rather than leaving brackets in the excerpt.
 */
@Composable
private fun String.highlighted(): AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        var rest = this@highlighted
        while (true) {
            val open = rest.indexOf('[')
            val close = if (open >= 0) rest.indexOf(']', open) else -1
            if (open < 0 || close < 0) {
                append(rest)
                return@buildAnnotatedString
            }
            append(rest.substring(0, open))
            withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) {
                append(rest.substring(open + 1, close))
            }
            rest = rest.substring(close + 1)
        }
    }
}

/** A result line: the note's icon, then whatever the caller puts beside it. */
@Composable
internal fun ResultRow(
    icon: IconSpec?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    spacing: Dp = 0.dp,
    /** A deprecated concept of the Open Knowledge Format: still there, and plainly not the one to read. */
    dimmed: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(if (dimmed) DIMMED_ROW else PLAIN_ROW)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VaultIcon(spec = icon, default = "file-text")
        // Quieter by its colour, not by drawing less of it: a faded row could not be read.
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        CompositionLocalProvider(LocalContentColor provides if (dimmed) quiet else LocalContentColor.current) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
            if (dimmed) {
                Text(stringResource(R.string.okf_deprecated), style = MaterialTheme.typography.labelSmall.inScript())
            }
        }
    }
}

internal const val DIMMED_ROW = "search-row-dimmed"
internal const val PLAIN_ROW = "search-row"
internal const val SEARCH_FIELD_TAG = "search-field"

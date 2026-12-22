package me.parham1995.notes.feature.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.Inbox
import me.parham1995.notes.markdown.InboxItem
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.summaryOf
import javax.inject.Inject

data class InboxUiState(
    val loading: Boolean = true,
    /** The items, newest heading first, in the note's order under each. */
    val items: List<InboxItem> = emptyList(),
    /** The inbox note's vault path, and whether the vault has it. */
    val path: String = Inbox.NOTE,
    val exists: Boolean = false,
    val canWrite: Boolean = false,
)

/**
 * The Inbox place (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 3.4): the items of the inbox note, read with `Inbox::items`'s rules.
 * Nothing here writes the vault: a row opens the note in the editor, where
 * the item is moved, rewritten or deleted by hand.
 */
@HiltViewModel
class InboxViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        places: PlacesRepository,
        writes: VaultWriteRepository,
    ) : ViewModel() {
        val state: StateFlow<InboxUiState> =
            combine(places.places(repository.activeVaultId), writes.writable) { vault, writable ->
                InboxUiState(
                    loading = false,
                    items = vault.inbox?.let(Inbox::listed).orEmpty(),
                    path = vault.inboxPath,
                    exists = vault.inbox != null,
                    canWrite = vault.vaultId in writable,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), InboxUiState())

        /** Opens the inbox note through [open], when the vault has it. */
        fun openNote(open: (Long) -> Unit) =
            viewModelScope.launch {
                repository.resolve(repository.activeVaultId.first(), state.value.path)?.let { open(it.first) }
            }

        /** Opens the inbox note in the editor through [edit], at [item]'s first line. */
        fun editAt(
            item: InboxItem,
            edit: (Long, Int) -> Unit,
        ) = openNote { edit(it, item.line) }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/**
 * The Inbox screen, pushed above what opened it. [onOpenNote] opens the
 * inbox note to read and [onEditNote] in the editor at an item's first line
 * (from 0), where triage happens;
 * [onCapture] is the empty state's Capture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    onBack: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onEditNote: (id: Long, line: Int) -> Unit,
    onCapture: () -> Unit,
    viewModel: InboxViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        topBar = {
            PageTopBar(
                title = stringResource(R.string.place_inbox),
                summary = if (state.loading) null else summaryOf(PageHeader.Page.Inbox(state.items.size)),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (state.exists) {
                        TextButton(onClick = { viewModel.openNote(onOpenNote) }) {
                            Text(stringResource(R.string.inbox_open_scratchpad))
                        }
                    }
                },
                scrollBehavior = bar,
            )
        },
    ) { padding ->
        InboxList(
            state = state,
            onOpen = { viewModel.editAt(it, onEditNote) },
            onCapture = onCapture,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
}

/** The items, or the empty state; apart from the screen so a test can draw it from a state. */
@Composable
internal fun InboxList(
    state: InboxUiState,
    onOpen: (InboxItem) -> Unit,
    onCapture: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.loading) return
    if (state.items.isEmpty()) {
        Box(modifier.verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
            EmptyStateView(
                EmptyStates.inbox(state.exists, state.path, state.canWrite),
                onAction = { if (it == EmptyAction.Capture) onCapture() },
            )
        }
        return
    }
    // Grouped under the inbox note's headings, as `inbox.rs` groups them;
    // a heading is said once, over its items, not under each of them.
    val groups = remember(state.items) { state.items.groupByHeading() }
    LazyColumn(modifier.testTag(INBOX_LIST_TAG)) {
        groups.forEach { (heading, items) ->
            heading?.let { title ->
                stickyHeader(key = "heading-${items.first().line}", contentType = "header") {
                    SectionHeader(title, count = items.size)
                }
            }
            items(items, key = { it.line }, contentType = { "item" }) { item ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = stringResource(R.string.inbox_open_item)) { onOpen(item) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    AutoDirection(item.shown) {
                        Text(
                            item.shown.inPersianFont(),
                            style = MaterialTheme.typography.bodyLarge.inScript(),
                            maxLines = ITEM_LINES,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
        }
    }
}

/** The items in their order, as runs under the same heading; null for those above the first heading. */
private fun List<InboxItem>.groupByHeading(): List<Pair<String?, List<InboxItem>>> =
    fold(mutableListOf<Pair<String?, MutableList<InboxItem>>>()) { runs, item ->
        if (runs.lastOrNull()?.first == item.heading) {
            runs.last().second += item
        } else {
            runs += item.heading to mutableListOf(item)
        }
        runs
    }

/** An item is shown whole up to three lines: one cut a captured thought in half. */
private const val ITEM_LINES = 3

const val INBOX_LIST_TAG = "inbox-list"

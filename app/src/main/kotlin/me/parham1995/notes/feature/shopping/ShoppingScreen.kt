package me.parham1995.notes.feature.shopping

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.markdown.ParsedTask
import me.parham1995.notes.markdown.Sections
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.EmptyPage
import me.parham1995.notes.ui.KeepScreenOn
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.SaidEffect
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.theme.Accents

/**
 * The shopping list (`shopping-list.md` in daftar-linux's `docs/specs/`,
 * section 3): one hand, in a shop, so the rows are tall, the whole row is
 * the target, and the screen stays on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingScreen(
    onBack: () -> Unit,
    viewModel: ShoppingViewModel = hiltViewModel(),
) {
    KeepScreenOn()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    SaidEffect(
        state.said,
        snackbar,
        onUndo = viewModel::undo,
        onShown = viewModel::dismiss,
        onAction = viewModel::moveFound,
    )
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            val left = state.items.count { !it.bought }
            PageTopBar(
                title = stringResource(R.string.place_shopping),
                summary = if (state.list == null) null else pluralStringResource(R.plurals.shopping_to_buy, left, left),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                scrollBehavior = bar,
            )
        },
    ) { padding ->
        ShoppingPage(
            state = state,
            onToggle = viewModel::toggle,
            onAdd = viewModel::add,
            onSection = viewModel::choose,
            onMove = viewModel::move,
            modifier = Modifier.fillMaxSize().padding(padding).imePadding(),
        )
    }
}

/** The page under the header, apart from the screen so a test can draw it from a state. */
@Composable
internal fun ShoppingPage(
    state: ShoppingUiState,
    onToggle: (ShoppingItem) -> Unit,
    onAdd: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSection: (String) -> Unit = {},
    onMove: (ParsedTask, String) -> Unit = { _, _ -> },
) {
    // The held row's line and text, which outlive a turn of the phone with the name typed for a new shop.
    var held by rememberSaveable { mutableStateOf<Pair<Int, String>?>(null) }
    val holding = held?.let(state::holding)
    LaunchedEffect(state.loading, holding) { if (!state.loading && holding == null) held = null }
    holding?.let { task ->
        MoveSheet(
            item = task.text,
            sections = state.sections - Sections.plain(task.section),
            onMove = {
                held = null
                onMove(task, it)
            },
            onDismiss = { held = null },
        )
    }
    val beforeTitle = stringResource(R.string.shopping_before)
    Column(modifier) {
        // Over the list rather than in it: an item is added from anywhere in it.
        if (state.canWrite) {
            AddField(onAdd)
            SectionChip(state.section, state.sections, onSection, Modifier.padding(horizontal = 16.dp))
        }
        LazyColumn(Modifier.testTag(SHOPPING_PAGE_TAG)) {
            when {
                state.loading -> Unit
                // From a link or a shortcut, for a vault that names no note.
                state.list == null ->
                    item(key = "none") {
                        EmptyPage(stringResource(R.string.shopping_none), stringResource(R.string.shopping_none_line))
                    }
                state.items.isEmpty() ->
                    item(key = "empty") {
                        EmptyPage(stringResource(R.string.shopping_empty), stringResource(R.string.shopping_empty_line))
                    }
            }
            state.groups.forEach { (heading, items) ->
                if (state.groups.size > 1 && heading.isNotBlank()) {
                    item(key = "heading-$heading") { SectionHeader(heading, count = items.count { !it.bought }) }
                }
                itemsIndexed(items, key = { i, _ -> "item-$heading-$i" }) { _, item ->
                    ItemRow(
                        item,
                        onToggle = { onToggle(item) }.takeIf { state.canWrite },
                        onHold = { held = item.task.line to item.task.text }.takeIf { state.canWrite && !item.bought },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
            val before = state.list?.before.orEmpty()
            if (state.canWrite && before.isNotEmpty()) {
                item(key = "before") { SectionHeader(beforeTitle) }
                items(before, key = { "before-$it" }) { BeforeRow(it, onAdd = { onAdd(it) }) }
            }
        }
    }
}

@Composable
private fun AddField(onAdd: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    // The field is left empty and focused: a list is written one after another.
    val add = {
        if (typed.isNotBlank()) {
            onAdd(typed)
            typed = ""
        }
    }
    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it },
        singleLine = true,
        placeholder = { Text(stringResource(R.string.shopping_add)) },
        trailingIcon = {
            IconButton(onClick = add, enabled = typed.isNotBlank()) {
                LucideGlyph("plus", size = 22.dp, contentDescription = stringResource(R.string.shopping_add))
            }
        },
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { add() }),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag(SHOPPING_ADD_TAG),
    )
}

/**
 * Something to buy: the whole row ticks it, and takes the tick back while the
 * page is open. Holding it offers the other sections.
 */
@Composable
private fun ItemRow(
    item: ShoppingItem,
    onToggle: (() -> Unit)?,
    onHold: (() -> Unit)?,
) {
    val holdLabel = stringResource(R.string.shopping_hold)
    AutoDirection(item.task.text) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(
                    onToggle?.let {
                        Modifier
                            .combinedClickable(
                                role = Role.Checkbox,
                                onLongClickLabel = holdLabel,
                                onLongClick = onHold,
                                onClick = it,
                            ).semantics {
                                toggleableState = ToggleableState(item.bought)
                                onHold?.let { hold ->
                                    customActions =
                                        listOf(
                                            CustomAccessibilityAction(holdLabel) {
                                                hold()
                                                true
                                            },
                                        )
                                }
                            }
                    } ?: Modifier,
                ).heightIn(min = ROW)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LucideGlyph(
                if (item.bought) "circle-check" else "circle",
                size = 24.dp,
                tint = if (item.bought) Accents.springGreen else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                item.task.text.inPersianFont(),
                style = MaterialTheme.typography.titleMedium.inScript(),
                color = with(MaterialTheme.colorScheme) { if (item.bought) onSurfaceVariant else onBackground },
                textDecoration = if (item.bought) TextDecoration.LineThrough else null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BeforeRow(
    item: String,
    onAdd: () -> Unit,
) {
    AutoDirection(item) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    onClickLabel = stringResource(R.string.shopping_add_again),
                    role = Role.Button,
                    onClick = onAdd,
                ).heightIn(min = ROW)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            LucideGlyph("plus", size = 24.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                item.inPersianFont(),
                style = MaterialTheme.typography.titleMedium.inScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** A row's least height (section 3). */
private val ROW = 56.dp

const val SHOPPING_PAGE_TAG = "shopping-page"
const val SHOPPING_ADD_TAG = "shopping-add"
internal const val SHOPPING_ICON = "shopping-cart"

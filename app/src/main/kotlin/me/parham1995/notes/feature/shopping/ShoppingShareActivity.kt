package me.parham1995.notes.feature.shopping

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import me.parham1995.notes.R
import me.parham1995.notes.data.AppLock
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.VaultSettings
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.ui.LocalReading
import me.parham1995.notes.ui.icon.ProvideLucide
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.lock.AppLocked
import me.parham1995.notes.ui.text
import me.parham1995.notes.ui.theme.NotesTheme
import javax.inject.Inject

/**
 * A list shared from another app, on its way to the shopping list
 * (`shopping-list.md` in daftar-linux's `docs/specs/`, section 3). It shows
 * the items, the section they go in and what is on the list already, and
 * writes nothing before Add.
 *
 * Unlike the capture it shows something of the vault, so it is never drawn
 * over the lock screen, and with the app lock on it asks to unlock first.
 */
@AndroidEntryPoint
class ShoppingShareActivity : ComponentActivity() {
    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var appLock: AppLock

    internal val viewModel: ShoppingShareViewModel by viewModels()

    private val settings: Flow<VaultSettings?> by lazy {
        settingsStore.settings.map<VaultSettings, VaultSettings?> { it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreation is handed the same intent; its items are in the field already.
        if (savedInstanceState == null) viewModel.receive(ShoppingShare.items(intent))
        setContent {
            // Nothing is drawn until the settings are known: they say whether it is locked.
            val loaded by settings.collectAsStateWithLifecycle(initialValue = null)
            val current = loaded ?: return@setContent
            NotesTheme(
                theme = current.reading.theme,
                darkPalette = current.reading.darkPalette,
                lightPalette = current.reading.lightPalette,
                dynamic = current.reading.dynamicColor,
            ) {
                CompositionLocalProvider(LocalReading provides current.reading) {
                    ProvideLucide {
                        AppLocked(
                            activity = this,
                            on = current.privacy.appLock,
                            appLock = appLock,
                            onLeave = ::finish,
                        ) {
                            ShareToShopping(viewModel)
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun ShareToShopping(viewModel: ShoppingShareViewModel) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val finished = state.finished?.text()
        LaunchedEffect(finished) {
            if (finished == null) return@LaunchedEffect
            Toast.makeText(this@ShoppingShareActivity, finished, Toast.LENGTH_SHORT).show()
            finish()
        }
        ShoppingShareSheet(
            state = state,
            text = viewModel.text,
            onText = viewModel::edit,
            onSection = viewModel::choose,
            onMove = viewModel::move,
            onAdd = viewModel::add,
            onDismiss = ::finish,
        )
    }

    /** A second share while the sheet is open comes here, since the activity is singleTask. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.receive(ShoppingShare.items(intent))
    }

    override fun onStart() {
        super.onStart()
        appLock.shown()
    }

    override fun onStop() {
        super.onStop()
        appLock.hidden()
    }
}

@Composable
private fun ShoppingShareSheet(
    state: ShoppingShareUiState,
    text: String,
    onText: (String) -> Unit,
    onSection: (String) -> Unit,
    onMove: (Boolean) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.canWrite) {
        // Opened with nothing in it, it is opened to be typed in.
        if (state.canWrite && text.isBlank()) {
            ignoringFailure { focus.requestFocus() }
            keyboard?.show()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.place_shopping)) },
        text = {
            ShoppingShareForm(state, text, onText, onSection, onMove, fieldModifier = Modifier.focusRequester(focus))
        },
        confirmButton = {
            TextButton(onClick = onAdd, enabled = state.canAdd) { Text(stringResource(R.string.action_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * What the sheet asks, apart from its dialog: a text field in a dialog's
 * window never settles in a Robolectric test.
 */
@Composable
internal fun ShoppingShareForm(
    state: ShoppingShareUiState,
    text: String,
    onText: (String) -> Unit,
    onSection: (String) -> Unit,
    onMove: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
) {
    // Scrolls: with the keyboard up there is little room under the field.
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val problem =
            when {
                state.refused != null -> state.refused.text()
                state.loading || state.canWrite -> null
                state.list == null -> stringResource(R.string.shopping_none)
                else -> stringResource(R.string.shopping_read_only)
            }
        problem?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            label = { Text(stringResource(R.string.shopping_share_hint)) },
            // Not off: what cannot be added can still be copied.
            readOnly = !state.canWrite || state.saving,
            // Each line starts at the side its own script does.
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = LEAST_LINES,
            maxLines = MOST_LINES,
            modifier = fieldModifier.fillMaxWidth().testTag(SHOPPING_SHARE_ITEMS_TAG),
        )
        if (state.canWrite) {
            SectionChip(state.section, withChosen(state.list?.sections.orEmpty(), state.section), onSection)
        }
        There(state)
        if (state.offersMove) MoveThem(state.move, onMove)
    }
}

/** Which of the items are on the list already, and where. */
@Composable
private fun There(state: ShoppingShareUiState) {
    val there = state.look.elsewhere + state.look.here.map { it to state.section.orEmpty() }
    if (there.isEmpty()) return
    val named =
        there.take(MOST_NAMED).joinToString(stringResource(R.string.review_separator)) { (item, section) ->
            if (section.isEmpty()) apart(item) else "${apart(item)} (${apart(section)})"
        }
    Text(
        stringResource(
            R.string.shopping_share_there,
            if (there.size >
                MOST_NAMED
            ) {
                "$named…"
            } else {
                named
            },
        ).inPersianFont(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** [text] in an isolate, so that its script does not turn the brackets and the items beside it. */
private fun apart(text: String): String = "\u2068$text\u2069"

@Composable
private fun MoveThem(
    move: Boolean,
    onMove: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = move, role = Role.Checkbox, onValueChange = onMove)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = move, onCheckedChange = null)
        Text(stringResource(R.string.shopping_move_them))
    }
}

/** How many of the items on the list already are named; more would push Add off a small phone. */
private const val MOST_NAMED = 5
private const val LEAST_LINES = 3
private const val MOST_LINES = 8

const val SHOPPING_SHARE_ITEMS_TAG = "shopping-share-items"

package me.parham1995.notes.feature.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.SyncRepository
import me.parham1995.notes.data.SyncScheduler
import javax.inject.Inject

@HiltViewModel
class WelcomeViewModel
    @Inject
    constructor(
        private val repository: SyncRepository,
        private val settings: SettingsStore,
        private val scheduler: SyncScheduler,
    ) : ViewModel() {
        /** Whether there is no vault at all; null until that has been read. */
        val empty: StateFlow<Boolean?> =
            repository
                .vaults()
                .map { it.isEmpty() }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        /** Adds the sample notes and fetches them. */
        fun showDemo() =
            viewModelScope.launch {
                repository.addDemo()
                scheduler.syncNow(settings.current().syncOnWifiOnly)
            }
    }

/**
 * The app, or the welcome while there is no vault for it to show.
 *
 * In place of the app rather than over it, so nothing behind it is read out or
 * reached. [configured] is the usual answer and is known at once; only a phone
 * with no repository in its settings waits for the vaults to be read, which
 * is a fresh install or one with nothing but the demo.
 */
@Composable
internal fun WelcomeGate(
    configured: Boolean,
    onConnect: () -> Unit,
    app: @Composable () -> Unit,
) {
    // Once somebody has gone to add a vault, the app stays: the page that
    // adds one is inside it.
    var connecting by rememberSaveable { mutableStateOf(false) }
    val viewModel: WelcomeViewModel? = if (configured || connecting) null else hiltViewModel()
    val empty = viewModel?.empty?.collectAsStateWithLifecycle()?.value

    WelcomeOrApp(
        welcome = if (viewModel == null) false else empty,
        onDemo = { viewModel?.showDemo() },
        onConnect = {
            connecting = true
            onConnect()
        },
        app = app,
    )
}

/**
 * [welcome] is null until it is known. One call to [app], whatever the reason
 * to show it, so that adding a vault does not start the screen it was added
 * on again.
 */
@Composable
internal fun WelcomeOrApp(
    welcome: Boolean?,
    onDemo: () -> Unit,
    onConnect: () -> Unit,
    app: @Composable () -> Unit,
) {
    when (welcome) {
        false -> app()
        true -> WelcomeScreen(onDemo, onConnect)
        // Not read yet: a frame or two of the background.
        null -> Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    }
}

@Composable
internal fun WelcomeScreen(
    onDemo: () -> Unit,
    onConnect: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // For the eye only: the title says where this is.
            Icon(
                painterResource(R.drawable.panda_empty),
                contentDescription = null,
                modifier = Modifier.size(PANDA),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(R.string.welcome_line),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = WIDEST).padding(bottom = 20.dp),
            )
            Button(onClick = onDemo, modifier = Modifier.widthIn(max = WIDEST).fillMaxWidth()) {
                Text(stringResource(R.string.welcome_demo))
            }
            Help(stringResource(R.string.welcome_demo_help))
            OutlinedButton(onClick = onConnect, modifier = Modifier.widthIn(max = WIDEST).fillMaxWidth()) {
                Text(stringResource(R.string.welcome_connect))
            }
            Help(stringResource(R.string.welcome_connect_help))
        }
    }
}

@Composable
private fun Help(text: String) =
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = WIDEST).padding(bottom = 12.dp),
    )

private val PANDA = 96.dp
private val WIDEST = 420.dp

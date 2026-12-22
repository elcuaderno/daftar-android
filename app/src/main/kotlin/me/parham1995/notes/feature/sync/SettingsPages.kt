package me.parham1995.notes.feature.sync

import android.app.Activity
import android.view.WindowManager
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import me.parham1995.notes.R
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.SyncTransport
import me.parham1995.notes.data.VaultOverlay
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.feature.calendar.CalendarCards
import me.parham1995.notes.feature.home.HomePictureCard
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.TodayLayout
import me.parham1995.notes.obsidian.AreaConfig
import me.parham1995.notes.obsidian.SettingRow
import me.parham1995.notes.obsidian.SettingsGroup
import me.parham1995.notes.obsidian.SettingsPage
import me.parham1995.notes.obsidian.SettingsTable
import me.parham1995.notes.obsidian.SidebarConfig
import me.parham1995.notes.obsidian.TodayConfig
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.icon.LucideGlyph
import javax.inject.Inject

/** The vault's own tables the settings list: its areas, its `[sidebar]` and its Today layout. */
@HiltViewModel
class SettingsPagesViewModel
    @Inject
    constructor(
        repository: VaultRepository,
        places: PlacesRepository,
    ) : ViewModel() {
        val places: StateFlow<VaultPlaces> =
            places
                .places(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), VaultPlaces())

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/**
 * The settings' home (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 14.2): a search field, then the pages under their two groups, App and This
 * Vault, each a row with its icon and what it holds. A search lists the rows
 * it finds with where each is, and choosing one opens its page at the row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsHomeScreen(
    onOpenPage: (SettingsPage, String?) -> Unit,
    viewModel: SyncViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.settings_search)) },
                leadingIcon = { LucideGlyph("search", size = 18.dp) },
                singleLine = true,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = 16.dp,
                            vertical = 8.dp,
                        ).testTag(SETTINGS_SEARCH_TAG),
            )
            if (query.isNotBlank()) {
                SettingsResults(query, onOpenPage)
                return@Column
            }
            // Anything actively wrong is said here rather than hidden one level
            // down: a vault that cannot sync should not need exploring to find
            // out why.
            state.blocker()?.let { blocker ->
                Text(
                    text = blocker.text(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                HorizontalDivider()
            }
            SettingsGroup.entries.forEach { group ->
                Text(
                    stringResource(group.label),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                )
                SettingsTable.PAGES.filter { it.group == group }.forEach { page ->
                    ListItem(
                        onClick = { onOpenPage(page, null) },
                        supportingContent = { Text(stringResource(page.summary)) },
                        leadingContent = {
                            LucideGlyph(
                                page.icon,
                                size = 22.dp,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                    ) { Text(stringResource(page.label)) }
                }
            }
        }
    }
}

/** The rows [query] finds, in the table's order, each under its title with its page and section; or the empty state. */
@Composable
internal fun SettingsResults(
    query: String,
    onOpenPage: (SettingsPage, String?) -> Unit,
) {
    // The phone's words are searched too: a Persian phone types Persian.
    val resources = LocalResources.current
    val found =
        remember(query, resources) {
            SettingsTable.find(query) { row ->
                listOfNotNull(
                    SettingsWords.TITLES[row.key]?.let(resources::getString),
                    SettingsWords.SECTIONS[row.section]?.let(resources::getString),
                    resources.getString(row.page.label),
                )
            }
        }
    if (found.isEmpty()) {
        EmptyStateView(EmptyStates.settingsSearch(query), onAction = {})
        return
    }
    Column(Modifier.testTag(SETTINGS_RESULTS_TAG)) {
        found.forEach { row ->
            ListItem(
                onClick = { onOpenPage(row.page, row.key) },
                supportingContent = { Text(stringResource(row.page.label) + " › " + shownSection(row.section)) },
            ) { Text(row.shownTitle()) }
        }
    }
}

/**
 * One page of the settings: its sections in the table's order, each under
 * its title, and the This Vault header where the page is the vault's. The
 * row [highlight] names (a search's choice) is scrolled to and marked for two
 * seconds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    onBack: () -> Unit,
    highlight: String? = null,
    onManageSshKeys: () -> Unit = {},
    viewModel: SyncViewModel = hiltViewModel(),
    pages: SettingsPagesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val places by pages.places.collectAsStateWithLifecycle()
    // The access token is on screen here, so keep it out of the recents
    // thumbnail and out of screenshots.
    val context = LocalContext.current
    DisposableEffect(page) {
        val secret = page == SettingsPage.VAULTS
        val window = (context as? Activity)?.window
        if (secret) window?.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secret) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val scroll = rememberScrollState()
    var marked by remember { mutableStateOf(highlight) }
    var markedAt by remember { mutableIntStateOf(-1) }
    LaunchedEffect(markedAt) {
        if (markedAt >= 0) scroll.animateScrollTo(markedAt)
    }
    LaunchedEffect(highlight) {
        delay(MARK_MILLIS)
        marked = null
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(page.label)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        LucideGlyph(
                            "arrow-left",
                            size = 22.dp,
                            contentDescription = stringResource(R.string.action_back),
                            autoMirror = true,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (page.group == SettingsGroup.VAULT) VaultHeaderLine(state, places)
            SettingsTable.sections(page).forEach { section ->
                val rows = SettingsTable.rows(page).filter { it.section == section }
                val hit = rows.any { it.key == marked }
                val wash by animateColorAsState(
                    if (hit) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    label = "mark",
                )
                Column(
                    Modifier
                        .background(wash)
                        .then(
                            if (rows.any { it.key == highlight }) {
                                Modifier.onGloballyPositioned { markedAt = it.positionInParent().y.toInt() }
                            } else {
                                Modifier
                            },
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        shownSection(section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.semantics { heading() },
                    )
                    SectionContent(rows, state, viewModel, places, onManageSshKeys)
                }
            }
        }
    }
}

/** The This Vault header (section 14.2): where the vault's settings are kept, and whether this phone writes them. */
@Composable
private fun VaultHeaderLine(
    state: SyncUiState,
    places: VaultPlaces,
) {
    val vault = state.vaults.firstOrNull { it.id == places.vaultId } ?: state.vaults.firstOrNull() ?: return
    Text(
        vaultHeader(
            vault.label,
            readOnly = state.clones[vault.id]?.readOnly == true,
            hasFile = places.layout.hasFile,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * A section's controls: the reading controls in one card, the cards that
 * hold a setting whole once each, and the listed keys as their values.
 */
@Composable
private fun SectionContent(
    rows: List<SettingRow>,
    state: SyncUiState,
    viewModel: SyncViewModel,
    places: VaultPlaces,
    onManageSshKeys: () -> Unit,
) {
    val controls = rows.filter { it.key in READING_KEYS }
    if (controls.isNotEmpty()) {
        val titles = controls.map { it.shownTitle() }
        SectionCard(titles.joinToString(" · ")) {
            controls.forEach { ReadingControl(it.key, state, viewModel) }
        }
    }
    rows
        .filter { it.key !in READING_KEYS }
        .map { partOf(it) }
        .distinct()
        .forEach { part -> Part(part, state, viewModel, places, onManageSshKeys) }
}

/** What draws a row that is not a reading control: a card of the app's, or a listed key. */
private sealed interface SettingPart {
    data class Card(
        val id: String,
    ) : SettingPart

    data class Listed(
        val row: SettingRow,
    ) : SettingPart
}

private fun partOf(row: SettingRow): SettingPart =
    when (row.key) {
        "android.git.ssh_port_443", "android.transport" -> SettingPart.Card("transport")
        "git.name", "git.email" -> SettingPart.Card("author")
        "android.git.sync_interval", "android.git.wifi_only" -> SettingPart.Card("background")
        "notifications.digest", "notifications.digest_time" -> SettingPart.Card("digest")
        "android.calendar", "android.calendar.work_start", "android.calendar.work_end" -> SettingPart.Card("calendar")
        "android.privacy.lock", "android.privacy.recents" -> SettingPart.Card("privacy")
        "editor.live_preview", "editor.format_bar" -> SettingPart.Card("editor")
        "capture.target", "scratchpad.note" -> SettingPart.Card("scratchpad")
        else -> if (row.listed) SettingPart.Listed(row) else SettingPart.Card(row.key)
    }

@Composable
private fun Part(
    part: SettingPart,
    state: SyncUiState,
    viewModel: SyncViewModel,
    places: VaultPlaces,
    onManageSshKeys: () -> Unit,
) {
    when (part) {
        is SettingPart.Listed -> ListedRow(part.row, places)
        is SettingPart.Card ->
            when (part.id) {
                "android.tiles" -> TilesCard()
                "android.about.crash" -> state.lastCrash?.let { CrashCard(it, viewModel) }
                "android.about.journal" -> LogCard(viewModel)
                "android.about.build" -> AboutCard()
                "home.image" ->
                    HomePictureCard(
                        chosen =
                            state.settings.reading.homePicture
                                .isNotEmpty(),
                        fromVault = VaultOverlay.HOME_IMAGE in state.settings.fromVault,
                    )
                "editor" -> EditorCard(state, viewModel)
                "digest" -> TaskDigestCard(state, viewModel)
                "android.reminders" -> RemindersCard()
                "scratchpad" -> ScratchpadCard(state, viewModel)
                "privacy" -> PrivacyCard(state, viewModel)
                "android.vaults" -> RepositoryCard(state, viewModel)
                "transport" -> {
                    TransportCard(state, viewModel)
                    if (state.settings.transport == SyncTransport.REST) {
                        TokenCard(state, viewModel)
                    } else {
                        SshKeyCard(state, onManageSshKeys)
                    }
                }
                "android.clone" -> VaultGitCards(state, viewModel)
                "vault_settings" ->
                    VaultSettingsCard(
                        fromVault = state.settings.fromVault,
                        onFollow = viewModel::setFollowVault,
                        onDecline = viewModel::setVaultKeyDeclined,
                    )
                "background" -> BackgroundSyncCard(state, viewModel)
                "android.git.image_policy" -> ImagesCard(state, viewModel)
                "android.sync.status" -> {
                    StatusCard(state, viewModel)
                    if (state.queuedEdits.isNotEmpty()) QueuedEditsCard(state, viewModel)
                }
                "author" -> WritingCard(state, viewModel)
                TodayConfig.LAYOUT ->
                    SectionCard(stringResource(R.string.settings_today_layout)) {
                        SwitchRow(
                            title = stringResource(R.string.settings_today_layout),
                            help = stringResource(R.string.help_today_layout),
                            checked = places.layout.today == TodayLayout.FULL,
                            onCheckedChange = viewModel::setTodayFull,
                        )
                    }
                "calendar" -> CalendarCards()
                "okf.actor" -> VerifierCard(state, viewModel)
                else -> Unit
            }
    }
}

/** A key the phone has no control for: its value as the vault holds it, read-only; it is changed in `.daftar.toml`. */
@Composable
private fun ListedRow(
    row: SettingRow,
    places: VaultPlaces,
) {
    val value =
        when (row.key) {
            AreaConfig.SECTION -> places.areas.areas.joinToString(", ") { it.name }
            SidebarConfig.HIDDEN ->
                places.layout.sidebar.hidden
                    .joinToString(", ")
            else -> null
        }
    ListItem(
        onClick = {},
        enabled = false,
        supportingContent = {
            Text(value?.ifEmpty { null } ?: stringResource(R.string.settings_listed, row.key))
        },
    ) { Text(row.shownTitle()) }
}

@get:StringRes
private val SettingsGroup.label: Int
    get() =
        when (this) {
            SettingsGroup.APP -> R.string.settings_group_app
            SettingsGroup.VAULT -> R.string.settings_group_vault
        }

@get:StringRes
internal val SettingsPage.label: Int
    get() =
        when (this) {
            SettingsPage.GENERAL -> R.string.settings_page_general
            SettingsPage.APPEARANCE -> R.string.settings_page_appearance
            SettingsPage.READING -> R.string.settings_page_reading
            SettingsPage.EDITOR -> R.string.settings_page_editor
            SettingsPage.NOTIFICATIONS -> R.string.settings_section_notifications
            SettingsPage.CAPTURE -> R.string.settings_page_capture
            SettingsPage.PRIVACY -> R.string.settings_section_privacy
            SettingsPage.VAULTS -> R.string.settings_section_vaults
            SettingsPage.SYNC -> R.string.settings_section_sync
            SettingsPage.TASKS -> R.string.tasks_title
            SettingsPage.CALENDAR -> R.string.settings_section_calendar
            SettingsPage.FILES -> R.string.settings_page_files
            SettingsPage.HOME -> R.string.nav_home
            SettingsPage.CONCEPTS -> R.string.settings_page_concepts
        }

@get:StringRes
private val SettingsPage.summary: Int
    get() =
        when (this) {
            SettingsPage.GENERAL -> R.string.settings_page_general_summary
            SettingsPage.APPEARANCE -> R.string.settings_page_appearance_summary
            SettingsPage.READING -> R.string.settings_page_reading_summary
            SettingsPage.EDITOR -> R.string.settings_page_editor_summary
            SettingsPage.NOTIFICATIONS -> R.string.settings_section_notifications_summary
            SettingsPage.CAPTURE -> R.string.settings_page_capture_summary
            SettingsPage.PRIVACY -> R.string.settings_section_privacy_summary
            SettingsPage.VAULTS -> R.string.settings_section_vaults_summary
            SettingsPage.SYNC -> R.string.settings_section_sync_summary
            SettingsPage.TASKS -> R.string.settings_page_tasks_summary
            SettingsPage.CALENDAR -> R.string.settings_section_calendar_summary
            SettingsPage.FILES -> R.string.settings_page_files_summary
            SettingsPage.HOME -> R.string.settings_page_home_summary
            SettingsPage.CONCEPTS -> R.string.settings_page_concepts_summary
        }

private val SettingsPage.icon: String
    get() =
        when (this) {
            SettingsPage.GENERAL -> "wrench"
            SettingsPage.APPEARANCE -> "palette"
            SettingsPage.READING -> "book-open-text"
            SettingsPage.EDITOR -> "pencil"
            SettingsPage.NOTIFICATIONS -> "bell"
            SettingsPage.CAPTURE -> "inbox"
            SettingsPage.PRIVACY -> "lock"
            SettingsPage.VAULTS -> "library"
            SettingsPage.SYNC -> "refresh-cw"
            SettingsPage.TASKS -> "list-todo"
            SettingsPage.CALENDAR -> "calendar-days"
            SettingsPage.FILES -> "folder-tree"
            SettingsPage.HOME -> "house"
            SettingsPage.CONCEPTS -> "badge-check"
        }

/** How long a row a search chose stays marked. */
private const val MARK_MILLIS = 2_000L

const val SETTINGS_SEARCH_TAG = "settings-search"
const val SETTINGS_RESULTS_TAG = "settings-results"

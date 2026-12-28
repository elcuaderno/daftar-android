package me.parham1995.notes.feature.drawer

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.parham1995.notes.data.BaseAnswer
import me.parham1995.notes.data.BaseRepository
import me.parham1995.notes.data.IconStore
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.ObsidianConfigStore
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.VaultBookmarks
import me.parham1995.notes.data.VaultFileSource
import me.parham1995.notes.data.VaultIcons
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.database.NoteEntity
import me.parham1995.notes.feature.note.NoteTabs
import me.parham1995.notes.feature.search.settledIn
import me.parham1995.notes.icons.IconSpec
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.PlaceCounts
import me.parham1995.notes.obsidian.DrawerGroup
import me.parham1995.notes.obsidian.DrawerPlaces
import me.parham1995.notes.obsidian.DrawerSection
import me.parham1995.notes.obsidian.Place
import me.parham1995.notes.ui.VaultRowItem
import me.parham1995.notes.ui.folderListing
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

/** The [paths] of bases with every word of [query] in them, in any order and any case. */
internal fun basesMatching(
    query: String,
    paths: List<String>,
): List<String> {
    val words = query.lowercase().split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    return paths.filter { path -> words.all { it in path.lowercase() } }
}

/** One note, as the drawer lists it. */
data class DrawerNote(
    val id: Long,
    val title: String,
    /** The folder holding it, which is what tells two notes of a name apart. */
    val folder: String,
    val icon: IconSpec? = null,
)

/** One open tab. */
data class DrawerTab(
    val index: Int,
    val noteId: Long,
    val title: String,
    val active: Boolean,
)

/** The drawer's places: its sections' rows, their counts, and the areas they name. */
data class DrawerPlacesState(
    val groups: List<DrawerGroup> = emptyList(),
    val counts: PlaceCounts = PlaceCounts(),
    val places: VaultPlaces = VaultPlaces(),
) {
    /** Whether [section]'s rows are drawn at all: a section whose rows are all hidden is not. */
    fun shows(section: DrawerSection): Boolean = groups.any { it.section == section }

    fun rows(section: DrawerSection): List<String> = groups.firstOrNull { it.section == section }?.rows.orEmpty()
}

data class FileDrawerUiState(
    val vaultLabel: String = "",
    val vaults: List<Pair<Long, String>> = emptyList(),
    val activeVaultId: Long = 0,
    val query: String = "",
    val matches: List<DrawerNote> = emptyList(),
    /** The bases whose path has every word typed, after the notes. */
    val baseMatches: List<String> = emptyList(),
    val tabs: List<DrawerTab> = emptyList(),
    val recent: List<DrawerNote> = emptyList(),
    /** The folder being shown, relative to the vault root. */
    val folder: String = "",
    val items: List<VaultRowItem> = emptyList(),
) {
    val filtering: Boolean get() = query.isNotBlank()

    /** The folder one level up, or null at the root. */
    val parent: String? get() = folder.takeIf { it.isNotEmpty() }?.substringBeforeLast('/', "")
}

/**
 * What the drawer needs: what is open, what was read lately, and what is
 * nearby.
 *
 * The browser answers "show me the vault". This answers "take me to another
 * file without losing the one I am reading", which is a different question:
 * you are somewhere, and the useful destinations are the other tabs, the last
 * few notes, and the folder this note sits in. Hence a folder walked one level
 * at a time rather than an expandable tree -- a drawer is 320dp wide, and a
 * tree of 531 folders at depth seven is not something to put in it.
 */
@HiltViewModel
class FileDrawerViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val tabs: NoteTabs,
        private val files: VaultFileSource,
        icons: IconStore,
        configs: ObsidianConfigStore,
        private val savedState: SavedStateHandle,
        private val bases: BaseRepository,
        private val placesRepository: PlacesRepository,
        work: WorkRepository,
        life: LifeRepository,
        writes: VaultWriteRepository,
    ) : ViewModel() {
        /** The places a vault has only when it sets them, and the review where the tasks can be written. */
        private val offered =
            combine(
                repository.activeVaultId,
                life.settings(repository.activeVaultId),
                writes.writable,
            ) { vault, said, writable ->
                buildSet {
                    if (said.trackers.isNotEmpty()) add(Place.TRACKERS.id)
                    if (said.shoppingNote != null) add(Place.SHOPPING.id)
                    if (vault in writable) add(DrawerPlaces.REVIEW_LATE)
                }
            }

        /**
         * The drawer's places (`redesign.md` in daftar-linux's `docs/specs/`,
         * section 4.3): its rows by section, each with its count, and the
         * vault's areas, off the main thread.
         */
        val places: StateFlow<DrawerPlacesState> =
            combine(
                placesRepository.places(repository.activeVaultId),
                work.work(repository.activeVaultId),
                offered,
            ) { places, vault, offered ->
                DrawerPlacesState(
                    groups =
                        DrawerPlaces.groups(
                            places.areas.areas.map { it.id },
                            places.layout.sidebar.hidden,
                            offered = offered,
                        ),
                    counts =
                        PlaceCounts.of(
                            vault.items,
                            places.areas,
                            LocalDate.now(),
                            places.focus,
                            places.inbox,
                            places.jobs,
                        ),
                    places = places,
                )
            }.flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), DrawerPlacesState())

        /** An area row: the focus set to it, as the chips set it. */
        fun focus(focus: Focus?) =
            viewModelScope.launch { placesRepository.setFocus(repository.activeVaultId.first(), focus) }

        /**
         * A file the drawer lists that is not a note -- a PDF, a picture --
         * fetched first if the device has only ever recorded it. In the vault
         * the drawer shows, which is the one being read, not necessarily the
         * one the note on screen came from.
         */
        suspend fun attachment(path: String): File? = files.localFile(repository.activeVaultId.first(), path)

        /** A file in a named vault, for a picture already on screen that asks to leave the app. */
        suspend fun attachmentIn(
            vaultId: Long,
            path: String,
        ): File? = files.localFile(vaultId, path)

        /** The vault's bookmarks, the other thing kept within reach. */
        val bookmarks: StateFlow<VaultBookmarks> =
            configs
                .bookmarks(repository.activeVaultId)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MS), VaultBookmarks.EMPTY)

        private val _state = MutableStateFlow(FileDrawerUiState())
        val state: StateFlow<FileDrawerUiState> = _state.asStateFlow()

        private val queries = MutableStateFlow("")

        /** In saved state, so the drawer reopens where it was after process death. */
        private val folder: StateFlow<String> = savedState.getStateFlow(KEY_FOLDER, "")

        /**
         * Held rather than collected per row. The assignments change only when
         * the vault does, and every list here would otherwise wait on a flow to
         * draw an icon.
         */
        private val iconConfig: StateFlow<VaultIcons> =
            icons.config.stateIn(viewModelScope, SharingStarted.Eagerly, VaultIcons.EMPTY)

        init {
            viewModelScope.launch {
                combine(repository.vaults(), repository.activeVaultId) { all, id -> all to id }
                    .collect { (all, id) ->
                        _state.update { current ->
                            current.copy(
                                vaults = all.map { it.id to it.label },
                                activeVaultId = id,
                                vaultLabel = all.firstOrNull { it.id == id }?.label.orEmpty(),
                            )
                        }
                    }
            }

            viewModelScope.launch {
                repository.recentlyOpened(RECENT).collect { notes ->
                    val rows = notes.map { it.asDrawerNote() }
                    _state.update { it.copy(recent = rows) }
                }
            }

            viewModelScope.launch {
                tabs.state.collect { open ->
                    val rows =
                        open.tabs.mapIndexed { index, tab ->
                            DrawerTab(index, tab.noteId, tab.title, active = index == open.active)
                        }
                    _state.update { it.copy(tabs = rows) }
                }
            }

            viewModelScope.launch {
                repository.folderListing(folder, icons.config).collect { listing ->
                    _state.update { it.copy(folder = listing.folder, items = listing.rows) }
                }
            }

            viewModelScope.launch {
                // The same settling as the search screen, and for the same
                // reason asked again of a vault switched to.
                queries.settledIn(repository.activeVaultId, DEBOUNCE_MS).collectLatest { (query, _) ->
                    val found =
                        if (query.isBlank()) {
                            emptyList()
                        } else {
                            repository.quickSwitch(query).map { it.asDrawerNote() }
                        }
                    val bases = if (query.isBlank()) emptyList() else matchingBases(query)
                    _state.update { it.copy(matches = found, baseMatches = bases) }
                }
            }
        }

        /**
         * The bases the switcher offers for [query]: a `.base` file is no
         * note, so the notes' index does not know it, and a vault has a few.
         */
        private suspend fun matchingBases(query: String): List<String> =
            basesMatching(query, bases.paths(repository.activeVaultId.first())).take(BASE_LIMIT)

        /** The base at [path] in [vaultId], opened on its own: its own `this`. */
        suspend fun base(
            vaultId: Long,
            path: String,
        ): BaseAnswer? = bases.runFile(vaultId, path, "")

        fun setQuery(text: String) {
            _state.update { it.copy(query = text) }
            queries.value = text
        }

        /**
         * Puts the drawer on the folder holding [noteId].
         *
         * Called every time it opens rather than once: the note being read
         * changes underneath it, and a drawer still showing where you were
         * three notes ago is one you stop opening.
         */
        fun locate(noteId: Long) =
            viewModelScope.launch {
                setQuery("")
                savedState[KEY_FOLDER] =
                    repository
                        .locate(noteId)
                        ?.second
                        ?.substringBeforeLast('/', "")
                        .orEmpty()
            }

        fun openFolder(path: String) {
            savedState[KEY_FOLDER] = path
        }

        fun switchVault(id: Long) =
            viewModelScope.launch {
                repository.setActiveVault(id)
                openFolder("")
                setQuery("")
            }

        fun selectTab(index: Int) = tabs.select(index)

        fun closeTab(index: Int) = tabs.close(index)

        private fun NoteEntity.asDrawerNote() =
            DrawerNote(
                id = id,
                title = title,
                folder = parent,
                icon = iconConfig.value.forFile(vaultId, path),
            )

        private companion object {
            const val RECENT = 8
            const val BASE_LIMIT = 5
            const val DEBOUNCE_MS = 150L
            const val KEY_FOLDER = "drawer_folder"
            const val STOP_AFTER_MS = 5_000L
        }
    }

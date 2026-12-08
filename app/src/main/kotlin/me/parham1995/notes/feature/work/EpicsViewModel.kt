package me.parham1995.notes.feature.work

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.logoOf
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.markdown.EpicBoard
import me.parham1995.notes.markdown.EpicCard
import me.parham1995.notes.markdown.EpicColumn
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import javax.inject.Inject

data class EpicsUiState(
    val board: EpicBoard = EpicBoard(emptyList(), emptyList()),
    /** The closed statuses each a column, rather than folded into one. */
    val unfolded: Boolean = false,
    val vaultId: Long = 0,
    /** Each epic's note id, by its path, to open it. */
    val noteIds: Map<String, Long> = emptyMap(),
    /** Each epic's logo, its folder's or a parent folder's, by its path. */
    val logos: Map<String, String> = emptyMap(),
    /** The vault's epic statuses, in the board's order. */
    val statuses: List<String> = emptyList(),
    val canWrite: Boolean = false,
    val loading: Boolean = true,
    val said: Said? = null,
)

/**
 * The active vault's epics as a board (`work-items.md` in daftar-linux's
 * `docs/specs/`, section 5.4). A move writes the epic note's `status` through
 * [VaultWriteRepository], offered only where the vault can be written.
 */
@HiltViewModel
class EpicsViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val savedState: SavedStateHandle,
        work: WorkRepository,
        places: PlacesRepository,
    ) : ViewModel() {
        private val message = MutableStateFlow<Said?>(null)

        fun dismissMessage() {
            message.value = null
        }

        private val unfolded: StateFlow<Boolean> = savedState.getStateFlow(KEY_UNFOLDED, false)

        /** The Closed toggle: each closed status a column of its own, or folded into one again. */
        fun unfold(open: Boolean) {
            savedState[KEY_UNFOLDED] = open
        }

        /**
         * [card] moved to the column of [status]: its note's `status` line, as
         * the properties form writes it, refused when the note no longer says
         * the status the card showed. A move to its own column writes nothing.
         */
        fun move(
            card: EpicCard,
            status: String,
        ) {
            if (card.epic.status == status) return
            viewModelScope.launch {
                val vault = state.value
                message.value =
                    writes.undoable({ it.describe() }) {
                        writes.setEpicStatus(vault.vaultId, card.epic.path, card.epic.status, status, vault.statuses)
                    }
            }
        }

        /** Takes back the newest edit, the one the snackbar named. */
        fun undo() =
            viewModelScope.launch {
                message.value = writes.undoSaid(state.value.vaultId)
            }

        /**
         * The board and each epic's logo, worked out off the main thread and
         * only when the vault's work or its folders' logos change, not again
         * for a snackbar or the Closed toggle.
         */
        private val board =
            combine(
                work.work(repository.activeVaultId),
                work.logos(repository.activeVaultId),
                places.places(repository.activeVaultId),
            ) { vault: VaultWork, logos, places ->
                // The focus keeps the epics whose note is in its area (`redesign.md`, section 6.2).
                fun keep(column: EpicColumn) =
                    column.copy(cards = column.cards.filter { places.areas.shows(places.focus, it.epic.path) })
                val board = vault.items.board()
                EpicsUiState(
                    board = EpicBoard(board.columns.map(::keep), board.closed.map(::keep)),
                    vaultId = vault.vaultId,
                    noteIds = vault.noteIds,
                    logos =
                        vault.items.epics.keys
                            .mapNotNull { path ->
                                logoOf(path, logos)?.let { path to it }
                            }.toMap(),
                    statuses = vault.items.settings.epicStatuses,
                    loading = false,
                )
            }.flowOn(Dispatchers.Default)

        val state: StateFlow<EpicsUiState> =
            combine(board, unfolded, writes.writable, message) { built, open, writable, said ->
                built.copy(unfolded = open, canWrite = built.vaultId in writable, said = said)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), EpicsUiState())

        private companion object {
            const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
            const val KEY_UNFOLDED = "epics_unfolded"
        }
    }

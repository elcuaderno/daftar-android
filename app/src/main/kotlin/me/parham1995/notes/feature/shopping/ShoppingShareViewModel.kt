package me.parham1995.notes.feature.shopping

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.Shopping
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.feature.capture.mergeShared
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.markdown.SharedItems
import me.parham1995.notes.markdown.ShoppingList
import me.parham1995.notes.ui.UiText
import javax.inject.Inject

data class ShoppingShareUiState(
    val loading: Boolean = true,
    /** Null for a vault whose settings name no shopping note. */
    val list: Shopping? = null,
    val canWrite: Boolean = false,
    val section: String? = null,
    /** What the list has of the items, and what it has not. */
    val look: ShoppingList.Look = ShoppingList.Look(),
    /** Whether the items under another heading are moved to [section]. */
    val move: Boolean = true,
    val saving: Boolean = false,
    /** Why the last write was turned down; the sheet stays open with its text. */
    val refused: UiText? = null,
    /** Set once the items are written; the sheet closes on it. */
    val finished: UiText? = null,
) {
    val offersMove: Boolean get() = canWrite && section != null && look.elsewhere.isNotEmpty()

    val canAdd: Boolean
        get() = canWrite && !saving && (look.new.isNotEmpty() || (offersMove && move))
}

/** A list shared from another app, looked over before it goes on the shopping list of the vault being read. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ShoppingShareViewModel
    @Inject
    constructor(
        private val saved: SavedStateHandle,
        repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val life: LifeRepository,
    ) : ViewModel() {
        /** The field, one item a line. Compose state, so that the keyboard is never a frame ahead of it. */
        var text by mutableStateOf(saved[TEXT] ?: "")
            private set

        private val local = MutableStateFlow(ShoppingShareUiState())

        val state: StateFlow<ShoppingShareUiState> =
            combine(
                combine(
                    life.shopping(repository.activeVaultId),
                    writes.writable,
                    saved.getStateFlow(TEXT, ""),
                    saved.getStateFlow<String?>(SECTION, null),
                ) { list, writable, text, chosen ->
                    ShoppingShareUiState(
                        loading = false,
                        list = list,
                        canWrite = list != null && list.vaultId in writable,
                        section = chosen ?: list?.offered,
                    ) to text
                }.mapLatest { (state, text) -> state.copy(look = look(state, SharedItems.of(text))) },
                saved.getStateFlow(MOVE, true),
                local,
            ) { state, move, local ->
                state.copy(move = move, saving = local.saving, refused = local.refused, finished = local.finished)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ShoppingShareUiState())

        private suspend fun look(
            state: ShoppingShareUiState,
            items: List<String>,
        ): ShoppingList.Look = state.list?.let { life.look(it.vaultId, items, state.section) } ?: ShoppingList.Look()

        /** Puts [items], shared just now, under what is in the field: whatever was there is still wanted. */
        fun receive(items: List<String>) {
            if (items.isNotEmpty()) write(mergeShared(text, items.joinToString("\n")))
        }

        fun edit(typed: String) {
            write(typed)
            local.update { it.copy(refused = null) }
        }

        private fun write(typed: String) {
            text = typed
            saved[TEXT] = typed
        }

        fun choose(section: String) {
            saved[SECTION] = section
        }

        fun move(move: Boolean) {
            saved[MOVE] = move
        }

        fun add() {
            val now = state.value
            val list = now.list ?: return
            if (!now.canAdd) return
            val given = text
            local.update { it.copy(saving = true, refused = null) }
            viewModelScope.launch {
                // Read again: lines pasted into the field are a chat's as well.
                val items = SharedItems.of(given)
                val look = look(now, items)
                val move = now.move && now.section != null
                val result = writes.addToBuy(list.vaultId, list.path, items, now.section, move)
                val said =
                    when (result) {
                        WriteResult.Pushed -> {
                            val count = look.new.size + if (move) look.elsewhere.size else 0
                            UiText.Plural(R.plurals.shopping_added, count)
                        }
                        WriteResult.Unchanged ->
                            UiText.Resource(R.string.shopping_already, listOf(items.joinToString(", ")))
                        is WriteResult.Queued, is WriteResult.Refused -> result.describe()
                    }
                when {
                    result is WriteResult.Refused -> local.update { it.copy(saving = false, refused = said) }
                    // Shared while this was being written: still to be added.
                    text != given -> {
                        write(text.removePrefix(given.trimEnd()).trimStart())
                        local.update { it.copy(saving = false) }
                    }
                    else -> local.update { it.copy(finished = said) }
                }
            }
        }

        private companion object {
            const val STOP_MS = 5_000L
            const val TEXT = "text"
            const val SECTION = "section"
            const val MOVE = "move"
        }
    }

package me.parham1995.notes.feature.shopping

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.Shopping
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.markdown.ParsedTask
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.UiText
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.abs

/** A row of the list: something to buy, or something ticked since the page opened. */
data class ShoppingItem(
    val task: ParsedTask,
    val bought: Boolean = false,
)

data class ShoppingUiState(
    val loading: Boolean = true,
    /** Null for a vault whose settings name no shopping note. */
    val list: Shopping? = null,
    val items: List<ShoppingItem> = emptyList(),
    val canWrite: Boolean = false,
    val said: Said? = null,
    /** The headings an item may go under. */
    val sections: List<String> = emptyList(),
    /** The one what is added goes under; null when none is chosen. */
    val section: String? = null,
) {
    /** The rows under their headings: with one heading that has any, it says nothing and is not drawn. */
    val groups: List<Pair<String, List<ShoppingItem>>> get() = items.groupBy { it.task.section }.toList()

    /** The item to buy that was held on a line with its text, on that line or the nearest to it; null when it is gone. */
    fun holding(held: Pair<Int, String>): ParsedTask? =
        items
            .filter { !it.bought && it.task.text == held.second }
            .minByOrNull { abs(it.task.line - held.first) }
            ?.task
}

/** The shopping list of the vault being read (`shopping-list.md` in daftar-linux's `docs/specs/`). */
@HiltViewModel
class ShoppingViewModel
    @Inject
    constructor(
        repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val life: LifeRepository,
    ) : ViewModel() {
        /** What was ticked here, struck through where it stands until the page is closed. */
        private val ticked = MutableStateFlow<List<ParsedTask>>(emptyList())
        private val said = MutableStateFlow<Said?>(null)

        /** The section, kept from the first choice or add until the page is closed; before that it is the list's own. */
        private val chosen = MutableStateFlow<Chosen?>(null)

        /** The item the snackbar offers to move, and where to. */
        private var found: Pair<ParsedTask, String>? = null
        private val opened = LocalDate.now().toString()

        val state: StateFlow<ShoppingUiState> =
            combine(
                life.shopping(repository.activeVaultId),
                ticked,
                writes.writable,
                said,
                chosen,
            ) { list, ticked, writable, said, chosen ->
                val section = if (chosen == null) list?.offered else chosen.section
                ShoppingUiState(
                    loading = false,
                    list = list,
                    items = list?.let { rows(it, ticked, opened) }.orEmpty(),
                    canWrite = list != null && list.vaultId in writable,
                    said = said,
                    sections = withChosen(list?.sections.orEmpty(), section),
                    section = section,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), ShoppingUiState())

        /** A row, tapped anywhere: bought, or taken back while it is still struck through. */
        fun toggle(item: ShoppingItem) =
            viewModelScope.launch {
                val list = state.value.list ?: return@launch
                val row = item.task.row(list)
                if (item.bought) {
                    val day = item.task.done
                    val back = writes.undoable({ it.describe() }) { writes.setTaskStatus(row, TO_DO, closed = day) }
                    // What Undo gives back is the row as it was: said only when it failed.
                    said.value = back.takeIf { it.failure }
                    if (!back.failure) ticked.update { all -> all.filterNot { it.isSame(item.task) } }
                } else {
                    // Kept before the write: the row is struck where it stands, not gone for a moment.
                    ticked.update { all -> all.filterNot { it.isSame(item.task) } + item.task }
                    val done = writes.undoable({ it.describe() }) { writes.completeTask(row) }
                    said.value = done
                    if (done.failure) ticked.update { it - item.task }
                }
            }

        /** Adds [item] to the chosen section, or says where it is when it is to buy under another heading. */
        fun add(item: String) =
            viewModelScope.launch {
                val now = state.value
                val list = now.list ?: return@launch
                if (item.isBlank()) return@launch
                chosen.compareAndSet(null, Chosen(now.section))
                val look = life.look(list.vaultId, listOf(item), now.section)
                // In the section chosen, the chip under the field says already which one it is.
                val under =
                    if (now.section == null) {
                        look
                            ?.here
                            ?.firstOrNull()
                            ?.second
                            ?.ifEmpty { null }
                    } else {
                        look?.elsewhere?.firstOrNull()?.second
                    }
                val there = if (under == null) null else life.toBuy(list.vaultId, item)
                said.value =
                    if (there != null) {
                        found = now.section?.let { there to it }
                        Said(
                            alreadyUnder(there.text, under.orEmpty()),
                            action = found?.let { UiText.Resource(R.string.shopping_move_here) },
                        )
                    } else {
                        writes.undoable({ if (it is WriteResult.Unchanged) already(item.trim()) else it.describe() }) {
                            writes.addToBuy(list.vaultId, list.path, listOf(item), now.section)
                        }
                    }
            }

        private fun already(item: String) = UiText.Resource(R.string.shopping_already, listOf(item))

        /** [section] is empty for an item above every heading. */
        private fun alreadyUnder(
            item: String,
            section: String,
        ) = if (section.isEmpty()) {
            already(item)
        } else {
            UiText.Resource(R.string.shopping_already_under, listOf(item, section))
        }

        /** Puts what is added from now on under [section]. A new one gets its heading with its first item. */
        fun choose(section: String) {
            chosen.value = Chosen(section)
        }

        /** Moves [task] under [section]. */
        fun move(
            task: ParsedTask,
            section: String,
        ) = viewModelScope.launch {
            val list = state.value.list ?: return@launch
            said.value = writes.undoable({ it.describe() }) { writes.moveToBuy(list.vaultId, list.path, task, section) }
        }

        /** The snackbar's Move here. */
        fun moveFound() {
            found?.let { (task, section) -> move(task, section) }
        }

        fun undo() =
            viewModelScope.launch {
                val list = state.value.list ?: return@launch
                said.value = writes.undoSaid(list.vaultId)
            }

        fun dismiss() {
            said.value = null
        }

        private companion object {
            const val STOP_MS = 5_000L
            const val TO_DO = ' '
        }

        /** A choice of the page's: [section] may be none. */
        private class Chosen(
            val section: String?,
        )
    }

/**
 * The rows of [list] in its note's order: what is to buy, and each of
 * [ticked] as it is found among what was bought. One that is to buy again,
 * by Undo or by its repeat, is that row and no second one; what was bought
 * before the page opened, on [since], stays out of it.
 */
internal fun rows(
    list: Shopping,
    ticked: List<ParsedTask>,
    since: String,
): List<ShoppingItem> {
    val bought = list.bought.filter { it.done.orEmpty() >= since }.toMutableList()
    val struck =
        ticked.mapNotNull { was ->
            bought
                .filter { it.isSame(was) }
                .minByOrNull { abs(it.line - was.line) }
                ?.also { bought -= it }
        }
    return (
        list.toBuy.map {
            ShoppingItem(
                it,
            )
        } + struck.map { ShoppingItem(it, bought = true) }
    ).sortedBy { it.task.line }
}

private fun ParsedTask.isSame(other: ParsedTask) = text == other.text && section == other.section

/** The row the write path takes, to change this item of [list]. */
internal fun ParsedTask.row(list: Shopping) =
    TaskRow(
        id = 0,
        noteId = 0,
        text = text,
        state = state.name,
        section = section,
        blockIndex = blockIndex,
        line = line,
        actionableOn = null,
        recurring = recurring,
        notePath = list.path,
        noteTitle = "",
        vaultId = list.vaultId,
        status = status.toString(),
    )

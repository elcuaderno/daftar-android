package me.parham1995.notes.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.parham1995.notes.markdown.EditUndo
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One edit that can be taken back: the vault it was made in, its receipt,
 * and the queued edit that carries it ([pendingId]), which is still in the
 * queue while the edit has not been sent.
 */
data class UndoEntry(
    val vaultId: Long,
    val receipt: EditUndo,
    val pendingId: Long,
)

/** What an Undo did, as its snackbar says it. */
data class UndoOutcome(
    val said: String,
    val failed: Boolean,
)

/**
 * The receipts of the edits made outside an editor (`redesign.md` in
 * daftar-linux's `docs/specs/`, section 13.4): the newest [DEPTH] of them,
 * newest last, all of one vault. An edit in another vault empties the list,
 * as leaving the vault does; Undo takes the last, and the one before it
 * becomes the last.
 */
@Singleton
class EditUndos
    @Inject
    constructor() {
        private val entries = ArrayDeque<UndoEntry>()

        private val _newest = MutableStateFlow<UndoEntry?>(null)

        /** The edit an Undo would take back now; null when there is none. */
        val newest: StateFlow<UndoEntry?> = _newest.asStateFlow()

        fun push(entry: UndoEntry) =
            synchronized(entries) {
                if (entries.lastOrNull()?.vaultId?.let { it != entry.vaultId } == true) entries.clear()
                entries.addLast(entry)
                while (entries.size > DEPTH) entries.removeFirst()
                _newest.value = entries.lastOrNull()
            }

        /** Takes the newest entry off the list, when it is of [vaultId]; the list of any other vault is emptied. */
        fun pop(vaultId: Long): UndoEntry? =
            synchronized(entries) {
                val last = entries.lastOrNull()
                if (last != null && last.vaultId != vaultId) entries.clear()
                val taken = entries.removeLastOrNull()
                _newest.value = entries.lastOrNull()
                taken
            }

        /** Drops every receipt of the note at [path]: an undo there was refused, so what came before it cannot be found either. */
        fun dropNote(
            vaultId: Long,
            path: String,
        ) = synchronized(entries) {
            entries.removeAll { it.vaultId == vaultId && it.receipt.path == path }
            _newest.value = entries.lastOrNull()
        }

        /** Empties the list: the vault was left. */
        fun clear() =
            synchronized(entries) {
                entries.clear()
                _newest.value = null
            }

        val size: Int get() = synchronized(entries) { entries.size }

        companion object {
            /** How many edits are kept to take back. */
            const val DEPTH = 30
        }
    }

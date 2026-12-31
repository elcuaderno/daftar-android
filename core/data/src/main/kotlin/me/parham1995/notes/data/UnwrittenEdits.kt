package me.parham1995.notes.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** A queued edit, by its row's [pendingId], that the file on the phone does not have yet. */
class UnwrittenEdit(
    val pendingId: Long,
    val vaultId: Long,
    val path: String,
    /** The edit itself: the file's text to its new one, null when it says so already. */
    val transform: (String?) -> String?,
)

/**
 * The edits made while a push or a sync had the vault: in the queue, and not
 * in the file, which nothing else may write meanwhile. A page that reads the
 * file through [over] shows them at once; [VaultWriteRepository] writes them
 * as soon as it has the vault, and takes them off this list. In memory only,
 * since the queue is what keeps them.
 */
@Singleton
class UnwrittenEdits
    @Inject
    constructor() {
        private val edits = mutableListOf<UnwrittenEdit>()

        private val _version = MutableStateFlow(0)

        /** Moves with every change of the list, for a page to read again. */
        val version: StateFlow<Int> = _version.asStateFlow()

        fun add(edit: UnwrittenEdit) {
            synchronized(edits) { edits += edit }
            _version.update { it + 1 }
        }

        fun remove(pendingId: Long) {
            if (synchronized(edits) { edits.removeAll { it.pendingId == pendingId } }) _version.update { it + 1 }
        }

        /** Every one of them, in the order they were made. */
        fun all(): List<UnwrittenEdit> = synchronized(edits) { edits.toList() }

        /** [text], the file at [path] of [vaultId] as it is on the phone, with its edits; one that no longer fits is passed over. */
        fun over(
            vaultId: Long,
            path: String,
            text: String?,
        ): String? =
            all()
                .filter { it.vaultId == vaultId && it.path == path }
                .fold(text) { now, edit -> runCatching { edit.transform(now) }.getOrNull() ?: now }
    }

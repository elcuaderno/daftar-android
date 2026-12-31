package me.parham1995.notes.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * The shopping list's note of whichever vault a flow names, null for a vault
 * with none: what the task lists and their counts leave out
 * (`shopping-list.md` §1 in daftar-linux's `docs/specs/`).
 */
fun interface ShoppingNotes {
    fun of(vault: Flow<Long>): Flow<String?>

    companion object {
        /** No vault has one. */
        val NONE = ShoppingNotes { flowOf(null) }
    }
}

package me.parham1995.notes.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The searches made last, newest first, for each vault: what the search bar
 * offers before anything is typed. Device-local, as pins are, and kept in the
 * settings DataStore for the same reason: a list of a few words is not worth
 * a table.
 */
@Singleton
class RecentSearchStore
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        fun inVault(vaultId: Long): Flow<List<String>> =
            context.settingsDataStore.data
                .map { RecentSearches.decode(it[RECENT].orEmpty())[vaultId].orEmpty() }
                .distinctUntilChanged()

        /** Puts [query] first in [vaultId]'s list; a blank one is not kept. */
        suspend fun add(
            vaultId: Long,
            query: String,
        ) = update(vaultId) { RecentSearches.add(it, query) }

        suspend fun clear(vaultId: Long) = update(vaultId) { emptyList() }

        private suspend fun update(
            vaultId: Long,
            change: (List<String>) -> List<String>,
        ) {
            context.settingsDataStore.edit { preferences ->
                val all = RecentSearches.decode(preferences[RECENT].orEmpty()).toMutableMap()
                val next = change(all[vaultId].orEmpty())
                if (next.isEmpty()) all.remove(vaultId) else all[vaultId] = next
                if (all.isEmpty()) preferences.remove(RECENT) else preferences[RECENT] = RecentSearches.encode(all)
            }
        }

        private companion object {
            val RECENT = stringPreferencesKey("recent_searches")
        }
    }

/** The lists as text: one search per line, the vault id, a tab, then the search. */
internal object RecentSearches {
    const val KEPT = 8

    fun add(
        list: List<String>,
        query: String,
    ): List<String> {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return list
        return (listOf(q) + list.filterNot { it.equals(q, ignoreCase = true) }).take(KEPT)
    }

    fun encode(all: Map<Long, List<String>>): String =
        all.flatMap { (vault, list) -> list.map { "$vault\t$it" } }.joinToString("\n")

    fun decode(text: String): Map<Long, List<String>> =
        text
            .lines()
            .mapNotNull { line ->
                val tab = line.indexOf('\t')
                val vault = line.takeIf { tab > 0 }?.substring(0, tab)?.toLongOrNull() ?: return@mapNotNull null
                (vault to line.substring(tab + 1)).takeIf { it.second.isNotBlank() }
            }.groupBy({ it.first }, { it.second })
}

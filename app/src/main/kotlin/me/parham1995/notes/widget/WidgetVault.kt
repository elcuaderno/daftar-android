package me.parham1995.notes.widget

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.VaultWriteRepository

/** The vault being read, as the widgets and the share sheet's Shopping List depend on it. */
data class WidgetVault(
    val id: Long,
    /** Null for a vault whose settings name no shopping note. */
    val shoppingNote: String?,
    val writable: Boolean,
) {
    companion object {
        /** The vault [active] names, again whenever it or what is said of it changes. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun of(
            active: Flow<Long>,
            life: LifeRepository,
            writes: VaultWriteRepository,
        ): Flow<WidgetVault> =
            active
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    combine(life.of(flowOf(id)), writes.canWrite(id)) { note, writable ->
                        WidgetVault(id, note, writable)
                    }
                }.distinctUntilChanged()
    }
}

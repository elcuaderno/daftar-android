package me.parham1995.notes.data.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.SyncLog
import me.parham1995.notes.data.VaultFileStore
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.runCatchingUnlessCancelled
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.obsidian.BlockChanges
import me.parham1995.notes.obsidian.CalendarBlocks
import me.parham1995.notes.obsidian.SettingsFromVault
import me.parham1995.notes.sync.VaultFilter
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the blocks of planned tasks in step (`day-planning.md` §4.3): after
 * every change of the vault's tasks or areas (a sync, a write) and of the
 * setting, at most once a minute, for the vault the week notes go to, else
 * the one being read. Turned off, it deletes every block from today on.
 */
@Singleton
class CalendarBlocker
    @Inject
    constructor(
        private val settings: SettingsStore,
        private val vaults: VaultRepository,
        private val work: WorkRepository,
        private val places: PlacesRepository,
        private val files: VaultFileStore,
        private val store: PhoneCalendarBlocks,
        private val log: SyncLog,
    ) {
        private sealed interface Pass {
            data object Off : Pass

            data class On(
                val vaultId: Long,
                val items: WorkItems,
                val areas: AreaMap,
            ) : Pass
        }

        /** Runs for as long as the app does. */
        @OptIn(ExperimentalCoroutinesApi::class)
        suspend fun keep(clock: () -> Long = System::currentTimeMillis) {
            var last = 0L
            combine(settings.settings.map { it.calendar }, vaults.activeVaultId) { calendar, active ->
                calendar.block to (calendar.exportVaultId.takeIf { it != 0L } ?: active)
            }.distinctUntilChanged()
                .flatMapLatest { (on, vault) -> if (on && vault != 0L) passes(vault) else flowOf(Pass.Off) }
                .collectLatest { pass ->
                    // A new pass in the wait replaces this one: the last state is the one kept.
                    delay((last + MINUTE_MS - clock()).coerceAtLeast(0))
                    last = clock()
                    runCatchingUnlessCancelled { run(pass) }
                        .onSuccess {
                            if (it.any) {
                                log.info(
                                    "calendar blocks: ${it.made} made, ${it.changed} changed, ${it.deleted} deleted",
                                )
                            }
                        }.onFailure { log.warn("calendar blocks failed: ${it.message}") }
                }
        }

        private fun passes(vault: Long): Flow<Pass> =
            combine(work.work(flowOf(vault)), places.places(flowOf(vault))) { work, places ->
                Pass.On(vault, work.items, places.areas)
            }

        private suspend fun run(pass: Pass): BlockChanges =
            withContext(Dispatchers.IO) {
                if (!store.permitted()) return@withContext BlockChanges()
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now(zone)
                val from = CalendarBlocks.dayStart(today, zone)
                when (pass) {
                    Pass.Off -> CalendarBlocks.clear(store, from)
                    is Pass.On -> {
                        val said = SettingsFromVault.resolved(files.readText(pass.vaultId, VaultFilter.DAFTAR))
                        val wanted =
                            CalendarBlocks.wanted(
                                pass.items,
                                pass.areas,
                                CalendarBlocks.title(said.text(CalendarBlocks.TITLE)),
                                store.writable(),
                                today,
                                zone,
                            )
                        val until = CalendarBlocks.dayStart(today.plusDays(CalendarBlocks.DAYS + 1), zone)
                        CalendarBlocks.reconcile(store, wanted, from, until)
                    }
                }
            }

        private companion object {
            const val MINUTE_MS = 60_000L
        }
    }

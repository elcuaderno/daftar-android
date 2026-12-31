package me.parham1995.notes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import me.parham1995.notes.data.database.BlobDao
import me.parham1995.notes.data.database.DateDao
import me.parham1995.notes.markdown.DatesAhead
import me.parham1995.notes.markdown.MarkedDay
import me.parham1995.notes.markdown.ParsedTask
import me.parham1995.notes.markdown.ShoppingList
import me.parham1995.notes.obsidian.SettingsFromVault
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerEntry
import me.parham1995.notes.sync.VaultFilter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What a vault's `.daftar.toml` says of its logs, its shopping list and how far ahead its days are listed. */
data class LifeSettings(
    val trackers: List<Tracker> = emptyList(),
    /** The shopping list's note; null for a vault with none. */
    val shoppingNote: String? = null,
    val months: Int = DatesAhead.MONTHS,
)

/** A tracker with what its note has of the last [DAYS] days. */
data class TrackerLog(
    val tracker: Tracker,
    /** The days that have an entry, oldest first. */
    val entries: List<TrackerEntry> = emptyList(),
) {
    fun on(day: LocalDate): TrackerEntry? = entries.lastOrNull { it.day == day }

    /** The last entry before [day]: what a number's field hints at. */
    fun before(day: LocalDate): TrackerEntry? = entries.lastOrNull { it.day.isBefore(day) }

    /**
     * How many of the last [KEPT_OF] days up to [today] that it is asked for
     * have an entry: seven weeks of them for a tracker of one day a week.
     */
    fun kept(today: LocalDate): Int {
        val logged = entries.mapTo(HashSet()) { it.day }
        return (0L until DAYS)
            .map(today::minusDays)
            .filter(tracker::asksOn)
            .take(KEPT_OF)
            .count { it in logged }
    }

    companion object {
        /** How far back the pages look: a number's line is this long. */
        const val DAYS = 90

        const val KEPT_OF = 7
    }
}

/** The shopping list as it is in its note. */
data class Shopping(
    val vaultId: Long,
    val path: String,
    val toBuy: List<ParsedTask> = emptyList(),
    /** What the note says was bought, each time of it: a tick is found again here. */
    val bought: List<ParsedTask> = emptyList(),
    val before: List<String> = emptyList(),
    /** The headings an item may go under. */
    val sections: List<String> = emptyList(),
    /** The section chosen at first: where the last item was added. */
    val offered: String? = null,
)

/**
 * The parts of a vault that keep a life rather than its work: the trackers'
 * logs, the days marked in the notes and the shopping list (`trackers.md`,
 * `dates-ahead.md` and `shopping-list.md` in daftar-linux's `docs/specs/`).
 * It only reads; [VaultWriteRepository] writes.
 */
@Singleton
class LifeRepository
    @Inject
    constructor(
        private val files: VaultFileStore,
        private val blobs: BlobDao,
        private val dates: DateDao,
        private val config: VaultConfigStore,
        private val settings: SettingsStore,
        private val statuses: TaskStatusRules,
        /** The queued edits that are not in their files yet, which the shopping list shows all the same. */
        private val unwritten: UnwrittenEdits = UnwrittenEdits(),
    ) : ShoppingNotes {
        /** What the settings of whichever vault [vault] names say, again when its `.daftar.toml` moves. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun settings(vault: Flow<Long>): Flow<LifeSettings> =
            vault
                .distinctUntilChanged()
                .flatMapLatest { id ->
                    combine(settings.settings, blobs.shaOf(id, VaultFilter.DAFTAR)) { _, _ -> id }
                }.mapLatest { settings(it) }
                .distinctUntilChanged()
                .flowOn(Dispatchers.IO)

        suspend fun settings(vaultId: Long): LifeSettings {
            val file = config.of(vaultId)
            val decline = settings.current().fromVault.decline
            val said = SettingsFromVault.resolved(file.text, decline = decline, root = file.root)
            return LifeSettings(
                trackers = Tracker.all(said, file.root),
                shoppingNote = said.text(ShoppingList.NOTE)?.trim()?.takeIf { it.isNotEmpty() },
                months = said.whole(SettingsFromVault.AHEAD_MONTHS)?.toInt() ?: DatesAhead.MONTHS,
            )
        }

        /** The logs of whichever vault [vault] names on [day], in the trackers' order, kept as their notes change. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun trackers(
            vault: Flow<Long>,
            day: Flow<LocalDate>,
        ): Flow<List<TrackerLog>> =
            combine(vault.distinctUntilChanged(), settings(vault), day) { id, said, today ->
                Triple(id, said.trackers, today)
            }.flatMapLatest { (id, trackers, today) ->
                if (trackers.isEmpty()) return@flatMapLatest flowOf(emptyList())
                val notes = trackers.map { it.note }.distinct()
                combine(notes.map { blobs.shaOf(id, it) }) { it.toList() }
                    .distinctUntilChanged()
                    .mapLatest { logs(id, trackers, today) }
            }.flowOn(Dispatchers.IO)

        /** The logs of [vaultId] on [today]. */
        suspend fun trackers(
            vaultId: Long,
            today: LocalDate,
        ): List<TrackerLog> = logs(vaultId, settings(vaultId).trackers, today)

        private suspend fun logs(
            vaultId: Long,
            trackers: List<Tracker>,
            today: LocalDate,
        ): List<TrackerLog> {
            val texts = trackers.map { it.note }.distinct().associateWith { files.readText(vaultId, it) }
            return trackers.map { TrackerLog(it, it.entries(texts[it.note], today, TrackerLog.DAYS)) }
        }

        /** The marked days of whichever vault [vault] names as [day] sees them. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun ahead(
            vault: Flow<Long>,
            day: Flow<LocalDate>,
        ): Flow<DatesAhead> {
            val marked = vault.distinctUntilChanged().flatMapLatest { dates.marked(it) }
            return combine(marked, settings(vault), day) { rows, said, today ->
                DatesAhead.of(rows.map { it.toMarkedDay() }, today, said.months)
            }.flowOn(Dispatchers.Default)
        }

        /** The marked days of [vaultId], hidden notes' left out: what an `ahead` rule asks. */
        suspend fun marked(vaultId: Long): List<MarkedDay> = dates.markedNow(vaultId).map { it.toMarkedDay() }

        /** The shopping list of whichever vault [vault] names, kept as its note changes; null for a vault with none. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun shopping(vault: Flow<Long>): Flow<Shopping?> =
            combine(vault.distinctUntilChanged(), settings(vault)) { id, said -> id to said.shoppingNote }
                .distinctUntilChanged()
                .flatMapLatest { (id, path) ->
                    if (path == null) {
                        flowOf(null)
                    } else {
                        combine(blobs.shaOf(id, path).distinctUntilChanged(), unwritten.version) { _, _ -> }
                            .map { shopping(id, path) }
                    }
                }.distinctUntilChanged()
                .flowOn(Dispatchers.IO)

        /** The shopping list of [vaultId] as it is now; null for a vault with none. */
        suspend fun shopping(vaultId: Long): Shopping? = settings(vaultId).shoppingNote?.let { shopping(vaultId, it) }

        /**
         * What adding [items] to [section] of the shopping list of [vaultId]
         * would find ([ShoppingList.look]); null for a vault with none.
         */
        suspend fun look(
            vaultId: Long,
            items: List<String>,
            section: String?,
        ): ShoppingList.Look? =
            settings(vaultId).shoppingNote?.let { path ->
                ShoppingList.look(shoppingText(vaultId, path), items, section, statuses.forVault(vaultId))
            }

        /** The item to buy on the shopping list of [vaultId] that is [item] ([ShoppingList.find]). */
        suspend fun toBuy(
            vaultId: Long,
            item: String,
        ): ParsedTask? =
            settings(vaultId).shoppingNote?.let { path ->
                ShoppingList.find(shoppingText(vaultId, path), item, statuses.forVault(vaultId))
            }

        override fun of(vault: Flow<Long>): Flow<String?> =
            settings(vault).map { it.shoppingNote }.distinctUntilChanged()

        /** The shopping note as the person left it, with the edits that are still to be written. */
        private suspend fun shoppingText(
            vaultId: Long,
            path: String,
        ): String = unwritten.over(vaultId, path, files.readText(vaultId, path)).orEmpty()

        private suspend fun shopping(
            vaultId: Long,
            path: String,
        ): Shopping {
            val text = shoppingText(vaultId, path)
            val rules = statuses.forVault(vaultId)
            return Shopping(
                vaultId = vaultId,
                path = path,
                toBuy = ShoppingList.toBuy(text, rules),
                bought = ShoppingList.bought(text, rules),
                before = ShoppingList.boughtBefore(text, rules),
                sections = ShoppingList.sections(text),
                offered = ShoppingList.offered(text, rules),
            )
        }

        companion object {
            /**
             * The day it is, again when it turns over. Looked at each minute:
             * one long wait for midnight would stand still while the phone
             * sleeps.
             */
            fun days(clock: () -> LocalDateTime = LocalDateTime::now): Flow<LocalDate> =
                flow {
                    while (true) {
                        val now = clock()
                        emit(now.toLocalDate())
                        delay(ChronoUnit.MILLIS.between(now, now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)) + 1)
                    }
                }.distinctUntilChanged()
        }
    }

package me.parham1995.notes.data

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import me.parham1995.notes.data.database.NoteDao
import me.parham1995.notes.obsidian.SettingsFromVault
import me.parham1995.notes.obsidian.TonightsRead
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The note to read tonight, and how long it takes. */
data class TonightsNote(
    val noteId: Long,
    val path: String,
    val title: String,
    val minutes: Int,
) {
    /** The name of the folder the note is in; empty at the vault's root. */
    val folder: String get() = path.substringBeforeLast('/', "").substringAfterLast('/')
}

/**
 * Tonight's read of a vault (`tonights-read.md` in daftar-linux's
 * `docs/specs/`): [TonightsRead] names the order of the night, and this reads
 * the notes in that order until one is of a length to read before sleep.
 *
 * How many times another one was asked for is kept on this phone, per vault
 * and for the one night, so the home page and the notification name the same
 * note. Nothing is written to the vault.
 */
@Singleton
class TonightsReads
    @Inject
    constructor(
        @ApplicationContext context: Context,
        private val notes: NoteDao,
        private val files: VaultFileStore,
        private val config: VaultConfigStore,
        private val settings: SettingsStore,
        private val hidden: HiddenFileStore,
    ) {
        private val preferences = context.getSharedPreferences("tonights_read", Context.MODE_PRIVATE)
        private val asks = MutableStateFlow(0)

        /**
         * Tonight's note of whichever vault [vault] names, found again when
         * another is asked for, when the night turns over and after a sync,
         * which reads the settings again.
         */
        fun observe(
            vault: Flow<Long>,
            clock: () -> LocalDateTime = LocalDateTime::now,
        ): Flow<TonightsNote?> =
            combine(vault, settings.settings, asks, nights(clock)) { vaultId, _, _, _ -> of(vaultId, clock()) }

        /**
         * The night [clock] is in, looked at each minute: one long wait for
         * four o'clock would stand still while the phone sleeps.
         */
        private fun nights(clock: () -> LocalDateTime): Flow<LocalDate> =
            flow {
                while (true) {
                    val now = clock()
                    emit(TonightsRead.night(now))
                    val next = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
                    delay(ChronoUnit.MILLIS.between(now, next) + 1)
                }
            }.distinctUntilChanged()

        /** The note of the night [now] is in, or null when it is off or no note fits. */
        suspend fun of(
            vaultId: Long,
            now: LocalDateTime = LocalDateTime.now(),
        ): TonightsNote? {
            val file = config.of(vaultId)
            val decline = settings.current().fromVault.decline
            val said = TonightsRead.of(SettingsFromVault.resolved(file.text, decline = decline, root = file.root))
            if (!said.isOn) return null
            val night = TonightsRead.night(now)
            val asked = asked(vaultId, night)
            // Also with hidden files shown: every device names the same note.
            val rules = hidden.whenNotShown(vaultId)
            val shown = notes.shownPaths(vaultId).filter { said.takes(it) && !rules.hides(it) }
            val fitting = mutableListOf<Pair<String, Int>>()
            for (path in TonightsRead.order(shown, night)) {
                val words = textOf(vaultId, path)?.let(TonightsRead::words) ?: continue
                if (!said.fits(words)) continue
                fitting += path to words
                if (fitting.size > asked) break
            }
            if (fitting.isEmpty()) return null
            // Asked for more than there are: round to the first again.
            val (path, words) = fitting[asked % fitting.size]
            val note = notes.byPath(vaultId, path) ?: return null
            return TonightsNote(note.id, path, note.title.ifBlank { note.name }, TonightsRead.minutes(words))
        }

        /**
         * The text of the note at [path], or null when it has no length to go
         * by: the sync has not brought it yet, it cannot be read, or it is not
         * UTF-8, which `daftar-cli` passes over too.
         */
        private suspend fun textOf(
            vaultId: Long,
            path: String,
        ): String? =
            try {
                files.read(vaultId, path)?.decodeToString(throwOnInvalidSequence = true)
            } catch (_: IOException) {
                null
            }

        /** Passes over tonight's note of [vaultId] for the next one. */
        fun another(
            vaultId: Long,
            now: LocalDateTime = LocalDateTime.now(),
        ) {
            val night = TonightsRead.night(now)
            preferences.edit { putString(vaultId.toString(), "$night ${asked(vaultId, night) + 1}") }
            asks.update { it + 1 }
        }

        /** How many times another was asked for on [night]; an earlier night's count is over. */
        private fun asked(
            vaultId: Long,
            night: LocalDate,
        ): Int {
            val kept = preferences.getString(vaultId.toString(), null)?.split(' ') ?: return 0
            return if (kept.first() == night.toString()) kept.last().toIntOrNull() ?: 0 else 0
        }
    }

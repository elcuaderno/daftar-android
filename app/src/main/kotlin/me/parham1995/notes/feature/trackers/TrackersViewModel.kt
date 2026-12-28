package me.parham1995.notes.feature.trackers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import javax.inject.Inject

data class TrackersUiState(
    val loading: Boolean = true,
    /** Every tracker of the vault, in its order. */
    val logs: List<TrackerLog> = emptyList(),
    val today: LocalDate = LocalDate.now(),
    val canWrite: Boolean = false,
    val said: Said? = null,
) {
    /** The ones asked for today: what the card and the widget show. */
    val asked: List<TrackerLog> get() = logs.filter { it.tracker.asksOn(today) }
}

/** The trackers of the vault being read (`trackers.md`): the page's, and the card's on Home and Today. */
@HiltViewModel
class TrackersViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        life: LifeRepository,
    ) : ViewModel() {
        private val said = MutableStateFlow<Said?>(null)
        private val day = LifeRepository.days().stateIn(viewModelScope, SharingStarted.Lazily, LocalDate.now())

        val state: StateFlow<TrackersUiState> =
            combine(
                life.trackers(repository.activeVaultId, day),
                day,
                repository.activeVaultId,
                writes.writable,
                said,
            ) { logs, today, vault, writable, said ->
                TrackersUiState(loading = false, logs, today, canWrite = vault in writable, said)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), TrackersUiState())

        fun log(
            tracker: Tracker,
            day: LocalDate,
            value: String,
        ) = viewModelScope.launch {
            val vault = repository.activeVaultId.first()
            said.value = writes.undoable({ it.describe() }) { writes.logTracker(vault, tracker, day, value) }
        }

        fun undo() = viewModelScope.launch { said.value = writes.undoSaid(repository.activeVaultId.first()) }

        fun dismiss() {
            said.value = null
        }

        /** Opens the note of [tracker], at its heading, through [open]. */
        fun openNote(
            tracker: Tracker,
            open: (Long, String?) -> Unit,
        ) = viewModelScope.launch {
            repository.resolve(repository.activeVaultId.first(), tracker.note)?.let { open(it.first, tracker.heading) }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

package me.parham1995.notes.feature.dates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.markdown.DateAhead
import me.parham1995.notes.markdown.DatesAhead
import java.time.LocalDate
import javax.inject.Inject

data class DatesAheadUiState(
    val loading: Boolean = true,
    val dates: DatesAhead = DatesAhead(),
    val today: LocalDate = LocalDate.now(),
)

/** The days the notes of the vault being read mark (`dates-ahead.md`): the page's, and Today's lines. */
@HiltViewModel
class DatesAheadViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        life: LifeRepository,
    ) : ViewModel() {
        private val day = LifeRepository.days().stateIn(viewModelScope, SharingStarted.Lazily, LocalDate.now())

        val state: StateFlow<DatesAheadUiState> =
            combine(life.ahead(repository.activeVaultId, day), day) { dates, today ->
                DatesAheadUiState(loading = false, dates, today)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), DatesAheadUiState())

        /** Opens the note of [date], at the heading its field is under, through [open]. */
        fun open(
            date: DateAhead,
            open: (Long, String?) -> Unit,
        ) = viewModelScope.launch {
            repository
                .resolve(repository.activeVaultId.first(), date.path)
                ?.let { open(it.first, date.section.takeIf(String::isNotBlank)) }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

package me.parham1995.notes.feature.jobs

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.VaultFileStore
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.database.NoteDao
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.markdown.JobSearch
import me.parham1995.notes.markdown.PropertyFailure
import me.parham1995.notes.obsidian.JobBoard
import me.parham1995.notes.obsidian.JobCard
import me.parham1995.notes.obsidian.JobStages
import me.parham1995.notes.obsidian.QuietRules
import me.parham1995.notes.sync.VaultFilter
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.UiText
import java.time.LocalDate
import javax.inject.Inject

data class JobSearchUiState(
    val stages: JobStages = JobStages(emptyList(), emptyList()),
    /** The closed stages each a section, rather than folded into one row. */
    val unfolded: Boolean = false,
    val vaultId: Long = 0,
    val canWrite: Boolean = false,
    val loading: Boolean = true,
    val said: Said? = null,
) {
    /** The applications neither waiting nor closed, as the drawer counts them. */
    val going: Int get() = stages.going.sumOf { it.cards.size }
    val closed: Int get() = stages.closed.sumOf { it.cards.size }
}

/**
 * The active vault's job search by stage (`job-board.md` in daftar-linux's
 * `docs/specs/`): the applications from the index, the going ones read from
 * disk for `job_applied` and the gone-quiet rule, read again whenever the
 * index changes. A move writes the note's `job_stage` through
 * [VaultWriteRepository.setProperty], offered only where the vault can be
 * written. The focus does not narrow it (`redesign.md`, section 6.3).
 */
@HiltViewModel
class JobSearchViewModel
    @Inject
    constructor(
        repository: VaultRepository,
        places: PlacesRepository,
        private val files: VaultFileStore,
        private val notes: NoteDao,
        private val writes: VaultWriteRepository,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        private val message = MutableStateFlow<Said?>(null)

        fun dismissMessage() {
            message.value = null
        }

        private val unfolded: StateFlow<Boolean> = savedState.getStateFlow(KEY_UNFOLDED, false)

        /** The Closed row: each closed stage a section of its own, or folded into one row again. */
        fun unfold(open: Boolean) {
            savedState[KEY_UNFOLDED] = open
        }

        /** Opens the note of [card] with [open], by its id in this vault. */
        fun open(
            card: JobCard,
            open: (Long) -> Unit,
        ) {
            viewModelScope.launch {
                notes.idOf(state.value.vaultId, card.application.path)?.let(open)
            }
        }

        /**
         * [card] moved to [stage]: its note's `job_stage` line, as the
         * properties form writes it, anchored on the front matter read now
         * and refused when the note no longer says the stage the card showed.
         */
        fun move(
            card: JobCard,
            stage: String,
        ) {
            val from = card.application.stage
            if (from == stage) return
            viewModelScope.launch {
                val vaultId = state.value.vaultId
                val path = card.application.path
                val text = files.readText(vaultId, path)
                val change =
                    try {
                        text?.let { JobBoard.stageEdit(it, from, stage) }
                    } catch (refused: PropertyFailure) {
                        message.value = Said(UiText.Raw(refused.message.orEmpty()), failure = true)
                        return@launch
                    }
                if (change == null) {
                    message.value = Said(UiText.Resource(R.string.job_search_note_gone), failure = true)
                    return@launch
                }
                val (frontMatter, edit) = change
                val result = writes.setProperty(vaultId, path, frontMatter, edit)
                message.value =
                    Said(
                        when (result) {
                            WriteResult.Pushed ->
                                UiText.Resource(
                                    R.string.job_search_moved,
                                    listOf(card.application.company, stageTitle(stage)),
                                )
                            else -> result.describe()
                        },
                        failure = result is WriteResult.Refused,
                    )
            }
        }

        /** The stages, read off the main thread whenever the index or the vault's settings change. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private val board =
            places
                .places(repository.activeVaultId)
                .mapLatest { vault ->
                    val rules = QuietRules.read(files.readText(vault.vaultId, VaultFilter.DAFTAR))
                    val today = LocalDate.now(JobSearch.ZONE)
                    // Only the notes that are not closed are read (section 4).
                    val texts =
                        vault.jobs.applications
                            .filterNot { vault.jobs.isClosed(it.stage) }
                            .mapNotNull { application ->
                                files.readText(vault.vaultId, application.path)?.let { application.path to it }
                            }.toMap()
                    val cards = JobBoard.cards(vault.jobs, rules, today, texts::get)
                    JobSearchUiState(
                        stages = JobBoard.stages(vault.jobs, cards),
                        vaultId = vault.vaultId,
                        loading = false,
                    )
                }.flowOn(Dispatchers.IO)

        val state: StateFlow<JobSearchUiState> =
            combine(board, unfolded, writes.writable, message) { built, open, writable, said ->
                built.copy(unfolded = open, canWrite = built.vaultId in writable, said = said)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS), JobSearchUiState())

        private companion object {
            const val SUBSCRIPTION_TIMEOUT_MS = 5_000L
            const val KEY_UNFOLDED = "jobs_unfolded"
        }
    }

/** A stage as a section's title: `interviewing` as `Interviewing`. */
internal fun stageTitle(stage: String): String = stage.replaceFirstChar { it.uppercase() }

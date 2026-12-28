package me.parham1995.notes.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.PlacesRepository
import me.parham1995.notes.data.TaskAt
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.calendar.TodayCalendarSource
import me.parham1995.notes.data.calendar.WeekMeetings
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.feature.tasks.describeMove
import me.parham1995.notes.markdown.GuidedReview
import me.parham1995.notes.markdown.LateTask
import me.parham1995.notes.markdown.ReviewTally
import me.parham1995.notes.markdown.WorkTask
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.UiText
import me.parham1995.notes.ui.undoSaid
import me.parham1995.notes.ui.undoable
import java.time.LocalDate
import javax.inject.Inject

/** One late task as the review asks about it. */
data class ReviewCard(
    val late: LateTask,
    val row: TaskRow,
    /** Its place among the late tasks, from 1. */
    val at: Int,
)

/** A task of the week ahead, and whether it is one of its priorities. */
data class WeekTask(
    val task: WorkTask,
    val row: TaskRow,
) {
    val priority: Boolean get() = GuidedReview.isPriority(task)
}

data class ReviewDay(
    val day: LocalDate,
    val tasks: List<WeekTask>,
)

data class ReviewUiState(
    val loading: Boolean = true,
    val canWrite: Boolean = false,
    /** The task to answer for; null at the week ahead. */
    val card: ReviewCard? = null,
    val total: Int = 0,
    /** Where This week puts a task: worked out again after each answer. */
    val lightest: LocalDate? = null,
    val week: List<ReviewDay> = emptyList(),
    /** The week's meetings; null when the app reads no calendar. */
    val meetings: WeekMeetings? = null,
    val tally: ReviewTally = ReviewTally(),
    val said: Said? = null,
) {
    /** Whether another star may be given. */
    val mayChoose: Boolean get() = GuidedReview.mayChoose(week.flatMap { day -> day.tasks.map { it.task } })
}

/**
 * The guided review (`guided-review.md` in daftar-linux's `docs/specs/`): the
 * late tasks one at a time, then the week ahead. The list is read once at the
 * start, and each task is found again as its turn comes; nothing is stored.
 */
@HiltViewModel
class GuidedReviewViewModel
    @Inject
    constructor(
        private val repository: VaultRepository,
        private val writes: VaultWriteRepository,
        private val work: WorkRepository,
        private val places: PlacesRepository,
        private val life: LifeRepository,
        private val calendar: TodayCalendarSource,
    ) : ViewModel() {
        private val _state = MutableStateFlow(ReviewUiState())
        val state: StateFlow<ReviewUiState> = _state.asStateFlow()

        /** One answer at a time: a second tap waits for the first one's write, and answers the task it was on. */
        private val turn = Mutex()

        /** Where the review is, over the late tasks as they were read at the start; null until they are. */
        private var walk: ReviewWalk? = null
        private var vaultId = 0L

        /** Reads the vault again and shows the task whose turn it is: as the page opens, and coming back from a note. */
        fun refresh() = step { show() }

        fun done(card: ReviewCard) = answer(card, Answer.DONE) { writes.completeTask(card.row) }

        /** Today, This week and Pick a day…: the late day becomes [day]. */
        fun move(
            card: ReviewCard,
            day: LocalDate,
        ) = answer(card, Answer.MOVED, { it.describeMove(day.toString()) }) {
            writes.setLateDay(card.at(), card.late.day.toString(), day.toString())
        }

        fun someday(card: ReviewCard) =
            answer(card, Answer.SOMEDAY) { writes.setLateDay(card.at(), card.late.day.toString(), null) }

        fun cancel(
            card: ReviewCard,
            reason: String,
        ) = answer(card, Answer.DROPPED) { writes.setTaskStatus(card.row, CANCELLED, reason) }

        fun skip(card: ReviewCard) =
            step {
                if (isShown(card)) {
                    walk?.skip()
                    show()
                }
            }

        fun goToWeek() =
            step {
                walk?.toWeek()
                show()
            }

        /** The star of a task of the week: gives it the priority, or takes the one it has off. */
        fun star(task: WeekTask) =
            step {
                if (!task.priority && !_state.value.mayChoose) return@step
                val place = TaskAt(vaultId, task.task.path, task.task.line, task.task.text)
                val said =
                    writes.undoable({ it.describe() }) {
                        writes.setPriority(place, GuidedReview.PRIORITY.takeUnless { task.priority })
                    }
                walk?.forgetUndo()
                _state.update { it.copy(said = said) }
                show()
            }

        /** Takes back the newest edit: an answered task is the one shown again. */
        fun undo() =
            step {
                val said = writes.undoSaid(vaultId) ?: return@step
                if (!said.failure) walk?.undone()
                _state.update { it.copy(said = said) }
                show()
            }

        fun dismissSaid() = _state.update { it.copy(said = null) }

        private fun answer(
            card: ReviewCard,
            answer: Answer,
            describe: (WriteResult) -> UiText = { it.describe() },
            write: suspend () -> WriteResult,
        ) = step {
            if (!isShown(card)) return@step
            val said = writes.undoable(describe, write)
            // A refused one stays: it is asked about again, or passed over when its line changed.
            if (!said.failure) walk?.answered(answer, undoable = said.undo)
            _state.update { it.copy(said = said) }
            show()
        }

        private fun isShown(card: ReviewCard) = _state.value.card?.at == card.at

        private fun step(block: suspend () -> Unit) =
            viewModelScope.launch { turn.withLock { withContext(Dispatchers.Default) { block() } } }

        /** Shows the task at [at], or the first after it that is still late, else the week ahead. */
        private suspend fun show() {
            if (walk == null) vaultId = repository.activeVaultId.first()
            val today = LocalDate.now()
            val vault = work.work(vaultId)
            val shown = places.places(flowOf(vaultId)).first()

            fun inFocus(path: String) = shown.areas.shows(shown.focus, path)
            val now =
                GuidedReview.late(vault.items, today, life.settings(vaultId).shoppingNote) { inFocus(it.path) }
            val walk = walk ?: ReviewWalk(now).also { walk = it }
            val card =
                walk.shown(now)?.let { late ->
                    vault.rows[late.task.key]?.let { ReviewCard(late, it.toTaskRow(), walk.at + 1) }
                }
            val canWrite = vaultId in writes.writable.first()
            _state.update {
                it.copy(
                    loading = false,
                    canWrite = canWrite,
                    card = card,
                    total = walk.total,
                    tally = walk.tally,
                    lightest = GuidedReview.lightest(vault.items, today),
                    week = if (card == null) week(vault, today, ::inFocus) else emptyList(),
                    meetings = if (card == null) calendar.week(vaultId, today) else null,
                )
            }
        }

        private companion object {
            const val CANCELLED = '-'
        }
    }

/** The week ahead by day, narrowed to the notes [keep] keeps, as Upcoming is. */
internal fun week(
    vault: VaultWork,
    today: LocalDate,
    keep: (String) -> Boolean = { true },
): List<ReviewDay> =
    GuidedReview.week(vault.items, today).mapNotNull { day ->
        val tasks =
            day.tasks
                .filter { keep(vault.items.tasks[it].path) }
                .mapNotNull { i -> vault.row(i)?.let { WeekTask(vault.items.tasks[i], it.toTaskRow()) } }
        ReviewDay(day.day, tasks).takeIf { tasks.isNotEmpty() }
    }

private fun ReviewCard.at() = TaskAt(row.vaultId, late.task.path, late.task.line, late.task.text)

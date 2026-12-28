package me.parham1995.notes.feature.review

import me.parham1995.notes.markdown.GuidedReview
import me.parham1995.notes.markdown.LateTask
import me.parham1995.notes.markdown.ReviewTally

/** What a review's answer counts as, in the line it ends with. */
internal enum class Answer { MOVED, DONE, DROPPED, SOMEDAY }

/**
 * Where a review is among the late tasks it read at its start
 * (`guided-review.md`, section 2): which one is shown, what the answers came
 * to, and what Undo goes back to. It reads and writes no note.
 */
internal class ReviewWalk(
    private val queue: List<LateTask>,
) {
    val total: Int get() = queue.size

    /** The place in [queue] of the task shown; its size at the week ahead. */
    var at = 0
        private set

    var tally = ReviewTally()
        private set

    /** The place of the task answered last, and what it counted as: what Undo brings back. */
    private var undoes: Pair<Int, Answer>? = null

    /** The task to show, as [now] has it: one no longer late, or no longer there, is passed over. */
    fun shown(now: List<LateTask>): LateTask? {
        while (at < queue.size) {
            GuidedReview.again(queue[at], now)?.let { return it }
            at++
        }
        return null
    }

    /** The task shown was answered; [undoable] when its write can be taken back, which is when it counts. */
    fun answered(
        answer: Answer,
        undoable: Boolean,
    ) {
        undoes = (at to answer).takeIf { undoable }
        if (undoable) tally = tally.with(answer, 1)
        at++
    }

    fun skip() {
        at++
    }

    fun toWeek() {
        at = queue.size
    }

    /** Another edit is the newest now: Undo is its, and no answer's. */
    fun forgetUndo() {
        undoes = null
    }

    /** The newest edit was taken back: when it was an answer, its task is the one shown again. */
    fun undone() {
        undoes?.let { (place, answer) ->
            at = place
            tally = tally.with(answer, -1)
        }
        undoes = null
    }
}

private fun ReviewTally.with(
    answer: Answer,
    by: Int,
): ReviewTally =
    when (answer) {
        Answer.MOVED -> copy(moved = moved + by)
        Answer.DONE -> copy(done = done + by)
        Answer.DROPPED -> copy(dropped = dropped + by)
        Answer.SOMEDAY -> copy(someday = someday + by)
    }

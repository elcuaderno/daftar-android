package me.parham1995.notes.feature.review

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.GuidedReview
import me.parham1995.notes.markdown.LateTask
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.ReviewTally
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import org.junit.Test
import java.time.LocalDate

/** The steps of a guided review: what is shown after each answer, a skip and an undo. */
class ReviewWalkTest {
    private val today = LocalDate.of(2026, 12, 27)

    private fun late(vararg lines: String): List<LateTask> {
        val tasks =
            TaskExtractor
                .extract(MarkdownParser.parseNote(lines.joinToString("\n", postfix = "\n")))
                .mapIndexed { i, task -> WorkTask.of("Garden.md", task, key = i + 1L) }
        return GuidedReview.late(WorkItems(tasks, emptyList(), TaskStatuses.DEFAULT), today)
    }

    private val fence = "- [ ] Mend the fence ⏳ 2026-12-01"
    private val bulbs = "- [ ] Order bulbs 📅 2026-12-05"
    private val shed = "- [ ] Paint the shed ⏳ 2026-12-09"

    @Test
    fun `an answer goes on to the next, and the last one to the week`() {
        val walk = ReviewWalk(late(fence, bulbs))
        assertThat(walk.shown(late(fence, bulbs))?.task?.text).isEqualTo("Mend the fence")
        walk.answered(Answer.DONE, undoable = true)
        assertThat(walk.shown(late(bulbs))?.task?.text).isEqualTo("Order bulbs")
        walk.answered(Answer.MOVED, undoable = true)
        assertThat(walk.shown(emptyList())).isNull()
        assertThat(walk.tally).isEqualTo(ReviewTally(moved = 1, done = 1))
    }

    @Test
    fun `undo shows the answered task again and does not count it`() {
        val walk = ReviewWalk(late(fence, bulbs, shed))
        walk.answered(Answer.SOMEDAY, undoable = true)
        walk.skip()
        walk.undone()
        assertThat(walk.at).isEqualTo(0)
        assertThat(walk.tally.isEmpty).isTrue()
        // There is one Undo for one answer.
        walk.skip()
        walk.undone()
        assertThat(walk.at).isEqualTo(1)
    }

    @Test
    fun `a star given at the week is what Undo takes back, not the last answer`() {
        val walk = ReviewWalk(late(fence))
        walk.answered(Answer.DONE, undoable = true)
        walk.forgetUndo()
        walk.undone()
        assertThat(walk.at).isEqualTo(1)
        assertThat(walk.tally).isEqualTo(ReviewTally(done = 1))
    }

    @Test
    fun `a task that is no longer late is passed over`() {
        val walk = ReviewWalk(late(fence, bulbs, shed))
        assertThat(walk.shown(late(shed))?.task?.text).isEqualTo("Paint the shed")
        assertThat(walk.at).isEqualTo(2)
        assertThat(walk.total).isEqualTo(3)
    }

    @Test
    fun `an answer that changed nothing is not counted`() {
        val walk = ReviewWalk(late(fence))
        walk.answered(Answer.DONE, undoable = false)
        assertThat(walk.tally.isEmpty).isTrue()
    }
}

package me.parham1995.notes.feature.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.TaskStatus
import me.parham1995.notes.markdown.TaskStatuses
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Dragging a card to another column by its grip, through the real board
 * (the redesign's wave 2 board gestures on the phone): the drop hands back
 * that card and the column's move, a drop where it started moves nothing, a
 * card held near the side scrolls the next column in, and a hold on the
 * card still opens its menu.
 */
@RunWith(RobolectricTestRunner::class)
class BoardDragTest {
    @get:Rule
    val compose = createComposeRule()

    private val moved = mutableListOf<Pair<Int, TaskBoard.Drop>>()

    private fun show(canWrite: Boolean = true) {
        val columns = TaskBoard.columns(BoardFixture.rows, TaskBoard.Grouping.STATUS, BoardFixture.today) { it.facts() }
        compose.setContent {
            BoardColumns(
                columns = columns,
                canWrite = canWrite,
                today = BoardFixture.today,
                onMove = { row, drop -> moved += row.line to drop },
                onToggle = {},
                onOpen = {},
            )
        }
    }

    private val shears get() = BoardFixture.rows.single { it.text == "Sharpen the shears" }

    /** Drags the card's grip to [x] across the window, at its own height, and lets go if [release]. */
    private fun dragTo(
        x: Float,
        release: Boolean = true,
    ) {
        val grip = compose.onNodeWithTag(gripTag(shears), useUnmergedTree = true).getUnclippedBoundsInRoot()
        compose.onNodeWithTag(gripTag(shears), useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(viewConfiguration.touchSlop + 1f, 0f))
            moveTo(Offset((x.dp - grip.left).toPx(), center.y))
            if (release) up()
        }
    }

    @Test
    @Config(qualifiers = "w900dp-h891dp")
    fun `a card dropped on another column hands back that card and the column's move`() {
        show()
        // To Do is 12 to 352 dp, In Progress 364 to 704.
        dragTo(x = 500f)
        compose.waitForIdle()
        assertThat(moved).containsExactly(6 to TaskBoard.Drop.Status('/'))
    }

    @Test
    @Config(qualifiers = "w900dp-h891dp")
    fun `a card dropped on its own column moves nothing`() {
        show()
        dragTo(x = 200f)
        compose.waitForIdle()
        assertThat(moved).isEmpty()
    }

    @Test
    @Config(qualifiers = "w900dp-h891dp")
    fun `the card follows the finger while it is dragged, and goes when it is dropped`() {
        show()
        dragTo(x = 500f, release = false)
        compose.waitForIdle()
        compose.onNodeWithTag(DRAG_GHOST_TAG).assertExists()
        compose.onNodeWithTag(gripTag(shears), useUnmergedTree = true).performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithTag(DRAG_GHOST_TAG).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `a card held at the side scrolls the next column in`() {
        show()
        val before = compose.onNodeWithText("In Progress").getUnclippedBoundsInRoot().left
        val grip = compose.onNodeWithTag(gripTag(shears), useUnmergedTree = true)
        dragTo(x = 409f, release = false)
        // Held there: the board scrolls a step a frame, so it is never idle until the card is let go.
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(DRAG_MILLIS)
        grip.performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val after = compose.onNodeWithText("In Progress").getUnclippedBoundsInRoot().left
        assertThat(after).isLessThan(before - 40.dp)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `a vault that cannot be written has no grip`() {
        show(canWrite = false)
        compose.onNodeWithTag(gripTag(shears), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun `a cancel asks for the reason and an on-hold status for whom, wherever the card is dropped`() {
        val statuses =
            TaskStatuses.of(
                emptyList(),
                listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)),
            )
        val cancel = TaskBoard.Drop.Status('-')
        val hold = TaskBoard.Drop.Status('w')
        assertThat(askBeforeDrop(cancel, statuses, reasons = true, waiting = true)).isEqualTo(DropAsk.Reason('-'))
        assertThat(askBeforeDrop(hold, statuses, reasons = true, waiting = true)).isEqualTo(DropAsk.Waiting('w'))
        assertThat(askBeforeDrop(cancel, statuses, reasons = false, waiting = false)).isEqualTo(DropAsk.Move)
        assertThat(askBeforeDrop(TaskBoard.Drop.Status('/'), statuses, true, true)).isEqualTo(DropAsk.Move)
        assertThat(askBeforeDrop(TaskBoard.Drop.Day("2026-10-26"), statuses, true, true)).isEqualTo(DropAsk.Move)
    }

    private companion object {
        const val DRAG_MILLIS = 600L
    }
}

package me.parham1995.notes.feature.board

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.data.database.QueryTaskRow
import me.parham1995.notes.feature.tasks.TaskSource
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyKind
import me.parham1995.notes.markdown.TaskBoard
import org.junit.Test

/**
 * The board's empty states on the phone (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 11.2, tests 41 and 47): the ones a board with a
 * note menu and no filter field can reach, each with the action the screen
 * takes.
 */
class BoardEmptyStateTest {
    private val work = TaskSource("Tasks/Work.md", "Work", 0)
    private val empty = listOf(TaskBoard.Column<QueryTaskRow>("todo", "To do", emptyList(), null))

    @Test
    fun aBoardWithACardHasNoEmptyState() {
        val card =
            QueryTaskRow(
                id = 1,
                noteId = 1,
                text = "a",
                state = "UNCHECKED",
                section = "",
                blockIndex = 0,
                line = 0,
                actionableOn = null,
                recurring = null,
                scheduled = null,
                due = null,
                done = null,
                notePath = work.path,
                noteTitle = work.name,
                vaultId = 1,
            )
        val columns = empty + TaskBoard.Column("doing", "Doing", listOf(card), null)
        assertThat(BoardUiState(columns = columns, sources = listOf(work), open = 1).emptyState()).isNull()
    }

    @Test
    fun theOneNoteChosenHasNoOpenTask() {
        val state =
            BoardUiState(columns = empty, sources = listOf(work), selectedPath = work.path, canWrite = true)
        val shown = checkNotNull(state.emptyState())
        assertThat(shown.kind).isEqualTo(EmptyKind.BOARD_NOTE)
        assertThat(shown.title).isEqualTo("No open tasks in Work")
        assertThat(shown.action).isEqualTo(EmptyAction.ShowAllNotes)
    }

    @Test
    fun theVaultHasTasksAndNoneOpen() {
        val state = BoardUiState(columns = empty, sources = listOf(work), canWrite = true)
        val shown = checkNotNull(state.emptyState())
        assertThat(shown.title).isEqualTo("Nothing open")
        assertThat(shown.action).isEqualTo(EmptyAction.NewTask)
        assertThat(state.copy(canWrite = false).emptyState()?.action).isNull()
    }

    @Test
    fun aVaultWithNoTaskHasNoFileToAddOneTo() {
        val shown = checkNotNull(BoardUiState(columns = empty, canWrite = true).emptyState())
        assertThat(shown.title).isEqualTo("No tasks")
        assertThat(shown.action).isNull()
    }
}

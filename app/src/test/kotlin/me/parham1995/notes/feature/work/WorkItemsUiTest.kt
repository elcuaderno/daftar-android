package me.parham1995.notes.feature.work

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.data.TaskForm
import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.feature.board.BoardColumns
import me.parham1995.notes.feature.board.BoardFixture
import me.parham1995.notes.feature.board.facts
import me.parham1995.notes.markdown.BlockedMark
import me.parham1995.notes.markdown.Epic
import me.parham1995.notes.markdown.EpicCard
import me.parham1995.notes.markdown.InlineFields
import me.parham1995.notes.markdown.Progress
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.TaskStatus
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkNote
import me.parham1995.notes.ui.TaskWorkHandler
import me.parham1995.notes.ui.TaskWorkLine
import me.parham1995.notes.ui.TaskWorkSheet
import me.parham1995.notes.ui.WaitingForField
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The work items on the phone's screens (`work-items.md` in daftar-linux's
 * `docs/specs/`, sections 4 and 5.4), through the real composables: what
 * has shipped broken here before is a gesture drawn that reaches nothing,
 * or the wrong row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class WorkItemsUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    @Test
    fun aMoveToWaitingWritesNothingBeforeItAsksWho() {
        val held = mutableListOf<Triple<Int, Char, String>>()
        val moved = mutableListOf<TaskBoard.Drop>()
        val columns =
            TaskBoard.columns(BoardFixture.rows, TaskBoard.Grouping.STATUS, BoardFixture.today, statuses = statuses) {
                it.facts(statuses)
            }
        compose.setContent {
            BoardColumns(
                columns = columns,
                canWrite = true,
                today = BoardFixture.today,
                onMove = { _, drop -> moved += drop },
                onToggle = {},
                onOpen = {},
                statuses = statuses,
                onSetStatus = { _, _, _ -> },
                onHold = { row, status, who -> held += Triple(row.line, status, who) },
            )
        }

        compose.onNodeWithText("Sharpen the shears").performTouchInput { longClick() }
        // The column is there, and a drop on it is not a plain move: it asks first.
        compose.onNodeWithText("Move to Waiting").performClick()
        // Nothing more is asked of the screen: a field holding the keyboard
        // in a dialog never lets Robolectric settle.
        assertThat(moved).isEmpty()
        assertThat(held).isEmpty()
    }

    @Test
    fun waitingForHandsBackWhatWasTyped() {
        var done = 0
        compose.setContent {
            var who by remember { mutableStateOf("Ali") }
            WaitingForField(who, onWho = { who = it }, onDone = { done++ })
        }
        compose.onNodeWithText("Ali").performTextReplacement("Amir")
        compose.onNodeWithText("Amir").performImeAction()
        assertThat(done).isEqualTo(1)
    }

    @Test
    fun aBlockedRowNamesItsBlockerAndOpensIt() {
        val blocker =
            WorkTaskRow(
                id = 9,
                noteId = 3,
                text = "Pay the rent",
                state = "UNCHECKED",
                section = "Home",
                blockIndex = 0,
                line = 4,
                actionableOn = null,
                recurring = null,
                notePath = "Home.md",
                noteTitle = "Home",
                vaultId = 1,
                status = " ",
                reason = null,
                start = null,
                scheduled = null,
                due = null,
                priority = null,
                taskId = "h1",
                dependsOn = "",
                waiting = null,
                epic = null,
                parentLine = null,
                headingLinks = "",
            )
        val opened = mutableListOf<WorkTaskRow>()
        compose.setContent {
            TaskWorkLine(
                TaskMarks(
                    waiting = "Amir",
                    blocked = BlockedMark(0, "Pay the rent", 1),
                    blocker = blocker,
                    epic = "Launch",
                ),
                onOpenBlocker = { opened += it },
            )
        }

        compose.onNodeWithText("Amir").assertExists()
        compose.onNodeWithText("Launch").assertExists()
        compose.onNodeWithText("Pay the rent +1").performClick()
        assertThat(opened).containsExactly(blocker)
    }

    @Test
    fun theClosedEpicsFoldIntoOneColumnAndACardMoves() {
        val board =
            WorkItems(
                emptyList(),
                listOf(
                    WorkNote("A.md", "Alpha", type = "epic", status = "backlog"),
                    WorkNote("D.md", "Delta", type = "epic", status = "done"),
                ),
            ).board()
        val moves = mutableListOf<Pair<String, String>>()
        compose.setContent {
            EpicColumns(
                board = board,
                unfolded = false,
                statuses = listOf("backlog", "planned", "active", "done", "dropped"),
                today = BoardFixture.today,
                canWrite = true,
                onOpen = {},
                onMove = { card, status -> moves += card.epic.name to status },
                onUnfold = {},
            )
        }

        // Folded: the closed epic is counted, not shown.
        compose.onNodeWithText("Delta").assertDoesNotExist()
        compose.onNodeWithText("Alpha").performTouchInput { longClick() }
        compose.onNodeWithText("Move to backlog").assertDoesNotExist()
        compose.onNodeWithText("Move to done").performClick()
        assertThat(moves).containsExactly("Alpha" to "done")
    }

    @Test
    fun theFormKeepsWhatWasTypedWhenItsTaskIsIndexedAgain() {
        val task = TaskRow(7, 3, "Release", "UNCHECKED", "", 0, 4, null, null, "Tasks/T.md", "T", 1, " ")
        var form by mutableStateOf(TaskForm(task, waiting = "", epic = "", id = null, blockers = emptyList()))
        val saved = mutableListOf<Pair<String, String>>()
        val handler =
            object : TaskWorkHandler {
                override fun saveFields(
                    form: TaskForm,
                    waiting: String,
                    epic: String,
                ) {
                    saved += waiting to epic
                }

                override fun addId(form: TaskForm) = Unit

                override fun removeBlocker(
                    form: TaskForm,
                    id: String,
                ) = Unit

                override fun addBlocker(
                    form: TaskForm,
                    blocker: WorkTaskRow,
                ) = Unit

                override fun candidates(
                    form: TaskForm,
                    query: String,
                ): List<WorkTaskRow> = emptyList()
            }
        compose.setContent { TaskWorkSheet(form, handler, onDismiss = {}) }
        compose.onNodeWithText("Waiting for").performTextReplacement("Alireza")
        // Add ID wrote the note, which was indexed again: the same task, a new row id.
        form = form.copy(task = task.copy(id = 70), id = "hu-k3f9")
        compose.waitForIdle()
        compose.onNodeWithText("hu-k3f9").assertExists()
        compose.onNodeWithText("Save").performClick()
        assertThat(saved).containsExactly("Alireza" to "")
    }

    @Test
    fun saveWritesOnlyTheFieldThatChanged() {
        val task = TaskRow(7, 3, "T", "UNCHECKED", "", 0, 4, null, null, "Tasks/T.md", "T", 1, " ")
        val form = TaskForm(task, waiting = "_Legal_ team", epic = "[[Old]]", id = null, blockers = emptyList())
        assertThat(TaskWorkController.changes(form, "_Legal_ team", "[[New]]"))
            .containsExactly(InlineFields.EPIC, "[[New]]")
        assertThat(TaskWorkController.changes(form, "", "[[Old]]")).containsExactly(InlineFields.WAITING, "")
        assertThat(TaskWorkController.changes(form, "_Legal_ team", "[[Old]]")).isEmpty()
    }

    @Test
    fun aLargeEpicsPanelLeavesRoomForItsNote() {
        val rows =
            (0 until 40).map { n ->
                TaskRow(n.toLong(), 3, "task $n", "UNCHECKED", "", 0, n, null, null, "Tasks/T.md", "T", 1, " ")
            }
        val panel =
            EpicPanel(
                card = EpicCard(Epic("E.md", "E", "active"), Progress(open = 40)),
                groups = listOf(EpicPanelGroup("T", rows)),
            )
        compose.setContent {
            Column(Modifier.fillMaxSize()) {
                EpicPanelView(panel, folded = false, onFold = {}, onOpen = {})
                Box(Modifier.fillMaxWidth().weight(1f).testTag("note"))
            }
        }
        val note =
            compose
                .onNodeWithTag("note")
                .fetchSemanticsNode()
                .size.height
        assertThat(note).isGreaterThan(0)
        // The last task is still there, under the panel's own scroll.
        compose.onNodeWithText("task 39").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun aHeldTaskOfAnEpicsPanelOpensItsMenu() {
        val row = TaskRow(4, 3, "Order the parts", "UNCHECKED", "", 0, 4, null, null, "Tasks/T.md", "T", 1, " ")
        val panel =
            EpicPanel(
                card = EpicCard(Epic("E.md", "E", "active"), Progress(open = 1)),
                groups = listOf(EpicPanelGroup("T", listOf(row))),
            )
        val held = mutableListOf<TaskRow>()
        val opened = mutableListOf<TaskRow>()
        compose.setContent {
            EpicPanelView(panel, folded = false, onFold = {}, onOpen = { opened += it }, onHold = {
                held +=
                    it
            })
        }
        compose.onNodeWithText("Order the parts").performTouchInput { longClick() }
        assertThat(held).containsExactly(row)
        assertThat(opened).isEmpty()
    }
}

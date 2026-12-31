package me.parham1995.notes.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.TaskFields
import me.parham1995.notes.markdown.TaskLine
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * The New task form holds what it shows: the section it opened on and the
 * created day, today unless taken off; Done on the keyboard adds the task.
 * The form rather than the dialog, as `NewNoteDialogTest` does: a dialog is
 * a window of its own.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class AddTaskDialogTest {
    @get:Rule
    val compose = createComposeRule()

    private val form = AddTaskState("Tasks/Work.md", "Beta")
    private var done = 0

    private fun show() {
        compose.setContent {
            AddTaskForm(
                form = form,
                files = listOf("Work" to "Tasks/Work.md"),
                sectionsOf = { listOf("Alpha", "Beta") },
                onDone = { done++ },
            )
        }
    }

    @Test
    fun `a task is added where the form opened, created today`() {
        show()
        compose.onNodeWithText("Beta").assertExists()
        compose.onNodeWithText("What needs doing").performTextInput("Buy milk")
        compose.onNodeWithText("Buy milk").performImeAction()

        assertThat(done).isEqualTo(1)
        assertThat(listOf(form.path, form.section, form.text, form.created))
            .containsExactly("Tasks/Work.md", "Beta", "Buy milk", LocalDate.now())
            .inOrder()
    }

    @Test
    fun `the created day can be taken off`() {
        show()
        compose.onNodeWithText(LocalDate.now().toString()).assertExists()
        // The first Clear is the created day's; the scheduled day has its own.
        compose.onAllNodesWithText("Clear")[0].performClick()

        compose.onNodeWithText("No date").assertExists()
        assertThat(form.created).isNull()
        assertThat(form.scheduled).isNotNull()
    }

    /** `aNewTaskIsScheduled` of `more-vault-settings.md`: the form starts with ⏳ the vault's days after today. */
    @Test
    fun aNewTaskIsScheduled() {
        val today = LocalDate.of(2026, 11, 25)
        val scheduled = AddTaskState("Tasks/Work.md", today = today, scheduledDays = 3)
        assertThat(scheduled.created).isEqualTo(today)
        assertThat(scheduled.scheduled).isEqualTo(LocalDate.of(2026, 11, 28))
        assertThat(line(scheduled)).isEqualTo("- [ ] Call ➕ 2026-11-25 ⏳ 2026-11-28")

        val none = AddTaskState("Tasks/Work.md", today = today, scheduledDays = 0)
        assertThat(none.scheduled).isNull()
        assertThat(line(none)).isEqualTo("- [ ] Call ➕ 2026-11-25")
    }

    @Test
    fun `a task added on Today is for today, and a day in the line still wins`() {
        val today = LocalDate.of(2026, 11, 25)
        val form = AddTaskState("Tasks/Work.md", today = today, scheduledDays = 0, scheduledToday = true)
        assertThat(line(form)).isEqualTo("- [ ] Call ➕ 2026-11-25 ⏳ 2026-11-25")
        form.text = "Call tomorrow"
        assertThat(form.task(emptyList(), emptyList())?.scheduled).isEqualTo("2026-11-26")
    }

    @Test
    fun `the scheduled day can be taken off`() {
        show()
        compose.onNodeWithText(LocalDate.now().plusDays(3).toString()).assertExists()
        compose.onAllNodesWithText("Clear")[1].performClick()
        assertThat(form.scheduled).isNull()
    }

    private val areas = listOf(Area("hatchup", "HatchUp", tasks = listOf("Tasks/HatchUp.md")))
    private val files = listOf("Work" to "Tasks/Work.md", "HatchUp" to "Tasks/HatchUp.md")

    /** `quickAddWritesWhatItShows` of `quick-add.md`: the chips are the line written. */
    @Test
    fun quickAddWritesWhatItShows() {
        val today = LocalDate.of(2026, 12, 9)
        val quick = AddTaskState("Tasks/Work.md", "Beta", today = today, scheduledDays = 3)
        quick.text = "Call Sara tomorrow p2 @hatchup every week"
        val task = quick.task(areas, files)!!
        // The area's file, and the end of it: the section belonged to the other file.
        assertThat(task.path).isEqualTo("Tasks/HatchUp.md")
        assertThat(task.section).isEmpty()
        assertThat(task.text).isEqualTo("Call Sara")
        assertThat(task.scheduled).isEqualTo("2026-12-10")
        assertThat(task.priority).isEqualTo("⏫")
        assertThat(task.recurring).isEqualTo("every week")
    }

    @Test
    fun aFilePickedByHandWinsOverTheArea() {
        val quick = AddTaskState("Tasks/HatchUp.md")
        quick.pick("Tasks/Work.md")
        quick.text = "Call @hatchup"
        assertThat(quick.task(areas, files)!!.path).isEqualTo("Tasks/Work.md")
    }

    @Test
    fun theFormsScheduledDayStaysBeforeTheDueDay() {
        val today = LocalDate.of(2026, 12, 9)
        val quick = AddTaskState("Tasks/Work.md", today = today, scheduledDays = 3)
        quick.text = "Pay rent due tomorrow"
        val task = quick.task(areas, files)!!
        assertThat(task.due).isEqualTo("2026-12-10")
        assertThat(task.scheduled).isNull()
        quick.text = "Pay rent due dec 31"
        assertThat(quick.task(areas, files)!!.scheduled).isEqualTo("2026-12-12")
    }

    @Test
    fun aChipTurnedOffStaysOffWhileTheLineGrows() {
        val quick = AddTaskState("Tasks/Work.md", today = LocalDate.of(2026, 12, 9), scheduledDays = 0)
        quick.text = "Plan the monday meeting"
        quick.keep(quick.read(areas).pieces.single())
        quick.text = "Plan the monday meeting notes"
        val task = quick.task(areas, files)!!
        assertThat(task.text).isEqualTo("Plan the monday meeting notes")
        assertThat(task.scheduled).isNull()
        quick.next()
        assertThat(quick.text).isEmpty()
        assertThat(quick.task(areas, files)).isNull()
    }

    private fun line(form: AddTaskState): String? =
        TaskLine.written(
            TaskFields(text = "Call", created = form.created?.toString(), scheduled = form.scheduled?.toString()),
        )
}

package me.parham1995.notes.feature.today

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import me.parham1995.notes.feature.tasks.TaskSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The + on Today's bar. The sheet it opens is not drawn here, since a text
 * field in a window of its own never settles; what the sheet's form starts
 * with is `AddTaskDialogTest`'s.
 */
@RunWith(RobolectricTestRunner::class)
class NewTodayTaskTest {
    @get:Rule
    val compose = createComposeRule()

    private val writable =
        TodayUiState(loading = false, canWrite = true, sources = listOf(TaskSource("Home.md", "Home", 2)))

    private fun show(state: TodayUiState) = compose.setContent { NewTodayTask(state) {} }

    @Test
    fun `it is there on an empty day`() {
        show(writable)
        compose.onNodeWithContentDescription("Add a task").assertHasClickAction()
    }

    @Test
    fun `it is not there in a read-only vault`() {
        show(writable.copy(canWrite = false))
        compose.onNodeWithContentDescription("Add a task").assertDoesNotExist()
    }

    @Test
    fun `it is not there with no file to put a task in`() {
        show(writable.copy(sources = emptyList()))
        compose.onNodeWithContentDescription("Add a task").assertDoesNotExist()
    }
}

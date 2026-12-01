package me.parham1995.notes.feature.tasks

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A task row's swipe shows what it will do only while the row is swiped. At
 * rest its green wash showed through every row of Today and Upcoming, and a
 * screen reader read "Mark as done" after each one.
 */
@RunWith(RobolectricTestRunner::class)
class SwipeableTaskTest {
    @get:Rule
    val compose = createComposeRule()

    private fun row() {
        compose.setContent {
            NotesTheme {
                SwipeableTask(enabled = true, onComplete = {}, onPush = {}) {
                    Text("Water the seedlings", Modifier.fillMaxWidth())
                }
            }
        }
    }

    @Test
    fun `at rest the swipe's mark is not there`() {
        row()
        compose.onNodeWithContentDescription("Mark as done").assertDoesNotExist()
        compose.onNodeWithContentDescription("Tomorrow").assertDoesNotExist()
    }

    @Test
    fun `swiped towards the end, the row shows it will be done`() {
        row()
        compose.onNodeWithText("Water the seedlings").performTouchInput {
            down(centerLeft + Offset(10f, 0f))
            moveBy(Offset(viewConfiguration.touchSlop + 60f, 0f))
        }
        compose.onNodeWithContentDescription("Mark as done").assertExists()
    }
}

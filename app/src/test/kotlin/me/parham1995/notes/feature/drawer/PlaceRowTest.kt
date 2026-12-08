package me.parham1995.notes.feature.drawer

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A drawer place to a screen reader (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 3.8): one element, named in words with its count,
 * the focused area saying so -- the words Linux's sidebar says.
 */
@RunWith(RobolectricTestRunner::class)
class PlaceRowTest {
    @get:Rule
    val compose = createComposeRule()

    private var taps = 0

    private fun rows() {
        compose.setContent {
            Column {
                PlaceRow("inbox", "Inbox", "inbox", count = 1, focused = false) { taps++ }
                PlaceRow("today", "Today", "calendar", count = 5, focused = false) {}
                PlaceRow("upcoming", "Upcoming", "calendar-range", count = 0, focused = false) {}
                PlaceRow("area:h", "HatchUp", "dot", count = 7, focused = true) {}
            }
        }
    }

    @Test
    fun `each row is said as its name and its count, once`() {
        rows()
        compose.onNodeWithContentDescription("Inbox, 1 item").assertHasClickAction()
        compose.onNodeWithContentDescription("Today, 5 tasks").assertExists()
        compose.onNodeWithContentDescription("Upcoming").assertExists()
        // The count is not a second element read after the name.
        compose.onNodeWithText("5").assertDoesNotExist()
    }

    @Test
    fun `the focused area says it is focused, and is selected`() {
        rows()
        val area = compose.onNodeWithContentDescription("HatchUp, 7 open tasks")
        area.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "focused"))
        area.assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun `a tap on the row reaches its handler`() {
        rows()
        compose.onNodeWithContentDescription("Inbox, 1 item").performClick()
        assertThat(taps).isEqualTo(1)
    }
}

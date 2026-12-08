package me.parham1995.notes.feature.board

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.PageHeader
import me.parham1995.notes.markdown.TaskBoard
import me.parham1995.notes.ui.PAGE_SUMMARY_TAG
import me.parham1995.notes.ui.PAGE_TITLE_TAG
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.summaryOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * `redesign.md` in daftar-linux's `docs/specs/`, section 17.10, test 54 on
 * Android: the board has one title, "Board", its summary under it, and its
 * view switch under the bar, as a phone always places it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class BoardHeaderTest {
    @get:Rule
    val compose = createComposeRule()

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun theBoardHeaderHasOneTitle() {
        compose.setContent {
            Column {
                PageTopBar(title = "Board", summary = summaryOf(PageHeader.Page.Board(31, 6)))
                BoardControls(
                    grouping = TaskBoard.Grouping.STATUS,
                    allClosed = false,
                    onGroup = {},
                    onAllClosed = {},
                )
            }
        }

        assertThat(compose.onAllNodesWithText("Board").fetchSemanticsNodes()).hasSize(1)
        compose.onNodeWithText("31 open · 6 closed in 14 days").assertExists()
        val title = compose.onNodeWithTag(PAGE_TITLE_TAG).getBoundsInRoot()
        val summary = compose.onNodeWithTag(PAGE_SUMMARY_TAG).getBoundsInRoot()
        val status = compose.onNodeWithText("Status").getBoundsInRoot()
        assertThat(summary.top.value).isAtLeast(title.bottom.value)
        assertThat(status.top.value).isAtLeast(summary.bottom.value)
    }
}

package me.parham1995.notes.feature.tasks

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.markdown.EmptyAction
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.ui.EMPTY_STATE_TAG
import me.parham1995.notes.ui.EmptyStateView
import me.parham1995.notes.ui.icon.LocalLucide
import me.parham1995.notes.ui.icon.LucideSet
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * The empty state on the phone (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17.10, test 55): the Ready page of a vault with
 * nothing ready shows the one component, and its button opens Upcoming; and
 * each state the phone shows says, in English, the spec's words.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EmptyStateTest {
    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 1)

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    @Test
    fun theReadyPageShowsTheEmptyState() {
        var upcoming = 0
        compose.setContent {
            NotesTheme(ThemeChoice.LIGHT) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    Surface(Modifier.size(411.dp, 600.dp), color = MaterialTheme.colorScheme.background) {
                        WorkTaskList(
                            groups = emptyList(),
                            waiting = false,
                            canWrite = true,
                            today = today,
                            onComplete = {},
                            onReschedule = { _, _ -> },
                            onOpen = {},
                            empty = {
                                EmptyStateView(EmptyStates.ready(0, null, today), onAction = {
                                    if (it == EmptyAction.ShowUpcoming) upcoming++
                                })
                            },
                        )
                    }
                }
            }
        }

        compose.onNodeWithTag(EMPTY_STATE_TAG).assertExists()
        compose.onNodeWithText("All clear").assertExists()
        compose.onNodeWithText("No task can be started today.").assertExists()
        compose.onRoot().captureRoboImage(
            filePath = File(roborazziSystemPropertyOutputDirectory(), "empty_state_ready.png").path,
            roborazziOptions =
                RoborazziOptions(
                    compareOptions =
                        RoborazziOptions.CompareOptions(
                            changeThreshold = 0f,
                            imageComparator = SimpleImageComparator(maxDistance = MAX_PIXEL_DISTANCE),
                        ),
                ),
        )
        compose.onNodeWithText("Show upcoming").performClick()

        assertThat(upcoming).isEqualTo(1)
    }

    /** The panda says nothing the title does not. */
    @Test
    fun thePictureIsHiddenFromAScreenReader() {
        compose.setContent { EmptyStateView(EmptyStates.epics(), onAction = {}) }
        val described = SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)
        assertThat(compose.onAllNodes(described, useUnmergedTree = true).fetchSemanticsNodes()).isEmpty()
    }

    @Test
    fun theWordsAreTheSpecs() {
        val states =
            listOf(
                EmptyStates.doToday("Pay rent", LocalDate.of(2026, 12, 3), today),
                EmptyStates.doToday(null, null, today),
                EmptyStates.upcoming(),
                EmptyStates.ready(2, today.plusDays(1), today),
                EmptyStates.waiting('w'),
                EmptyStates.waiting(null),
                EmptyStates.epics(),
                EmptyStates.epics(closed = 9),
                EmptyStates.epics(closed = 1),
                EmptyStates.jobSearch(today),
                EmptyStates.board(note = "Work"),
                EmptyStates.board(anyOpen = false),
                EmptyStates.board(anyTask = false, anyOpen = false),
                EmptyStates.search("tram pass", meaning = false),
                EmptyStates.notSynced(),
            )
        var shown by mutableStateOf(states.first())
        compose.setContent { EmptyStateView(shown, onAction = {}) }
        states.forEach { state ->
            shown = state
            compose.waitForIdle()
            assertWithMessage(
                state.title,
            ).that(compose.onAllNodesWithText(state.title).fetchSemanticsNodes()).isNotEmpty()
            assertWithMessage(
                state.line,
            ).that(compose.onAllNodesWithText(state.line).fetchSemanticsNodes()).isNotEmpty()
        }
    }

    private companion object {
        const val MAX_PIXEL_DISTANCE = 0.1f
    }
}

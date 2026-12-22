package me.parham1995.notes.feature.jobs

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.obsidian.JobCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the Job Search's cards do: a tap opens the note, a hold offers the
 * other stages as chips and a chip moves the card there, and a vault that
 * cannot be written offers no move. The closed row unfolds.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class JobStageListTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<JobCard>()
    private val moved = mutableListOf<Pair<String, String>>()
    private val unfolds = mutableListOf<Boolean>()

    private fun show(canWrite: Boolean) {
        compose.setContent {
            JobStageList(
                stages = JobSearchFixture.stages,
                unfolded = false,
                now = JobSearchFixture.now,
                canWrite = canWrite,
                onOpen = { opened += it },
                onMove = { card, stage -> moved += card.application.company to stage },
                onUnfold = { unfolds += it },
            )
        }
    }

    @Test
    fun aTapOpensTheNote() {
        show(canWrite = true)
        compose.onNodeWithText("Acme").performClick()
        assertThat(opened.map { it.application.company }).containsExactly("Acme")
    }

    @Test
    fun aHoldMovesTheCardToTheChosenStage() {
        show(canWrite = true)
        compose.onNodeWithText("Globex").performTouchInput { longClick() }
        compose.onNodeWithText("Offer").performClick()
        assertThat(moved).containsExactly("Globex" to "offer")
    }

    /** The heading says the stage; a card under it does not repeat it. */
    @Test
    fun aStageIsSaidOnceForItsCards() {
        show(canWrite = true)
        listOf("Applied", "Screening", "Interviewing").forEach {
            assertThat(compose.onAllNodesWithText(it).fetchSemanticsNodes()).hasSize(1)
        }
    }

    @Test
    fun aVaultThatCannotWriteOffersNoMove() {
        show(canWrite = false)
        assertThat(compose.onAllNodesWithContentDescription("Move to another column").fetchSemanticsNodes()).isEmpty()
        compose.onNodeWithText("Globex").performTouchInput { longClick() }
        assertThat(compose.onAllNodesWithText("Offer").fetchSemanticsNodes()).isEmpty()
    }

    @Test
    fun theClosedAreFoldedIntoOneRow() {
        show(canWrite = true)
        assertThat(compose.onAllNodesWithText("Hooli").fetchSemanticsNodes()).isEmpty()
        compose.onNodeWithText("Closed").performClick()
        assertThat(unfolds).containsExactly(true)
    }
}

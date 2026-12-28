package me.parham1995.notes.feature.life

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.feature.dates.DatesAheadPage
import me.parham1995.notes.feature.dates.DatesAheadUiState
import me.parham1995.notes.feature.review.GuidedReviewPage
import me.parham1995.notes.feature.review.ReviewAnswers
import me.parham1995.notes.feature.review.ReviewUiState
import me.parham1995.notes.feature.review.said
import me.parham1995.notes.feature.shopping.SHOPPING_ADD_TAG
import me.parham1995.notes.feature.shopping.ShoppingPage
import me.parham1995.notes.feature.trackers.TRACKERS_CARD_TAG
import me.parham1995.notes.feature.trackers.TrackersCard
import me.parham1995.notes.feature.trackers.TrackersPage
import me.parham1995.notes.feature.trackers.TrackersUiState
import me.parham1995.notes.feature.trackers.gridWeeks
import me.parham1995.notes.markdown.ReviewTally
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** What the pages that keep a life hand back, and what they leave out of a vault that cannot be written. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h1700dp")
class LifePagesTest {
    @get:Rule
    val compose = createComposeRule()

    private val answered = mutableListOf<String>()

    private fun review(state: ReviewUiState) =
        compose.setContent {
            GuidedReviewPage(
                state = state,
                today = LifeFixture.today,
                onClose = {},
                onWeek = { answered += "week" },
                onFinish = { answered += "finish" },
                onOpen = { answered += "open" },
                answers =
                    ReviewAnswers(
                        onDone = { answered += "done" },
                        onMove = { _, day -> answered += "$day" },
                        onPick = { answered += "pick" },
                        onSomeday = { answered += "someday" },
                        onCancel = { answered += "cancel" },
                        onSkip = { answered += "skip" },
                    ),
                onStar = { answered += it.row.text },
            )
        }

    @Test
    fun `every answer of the review is handed back`() {
        review(LifeFixture.review())
        listOf(
            "Done",
            "Today",
            "This week",
            "Pick a day…",
            "Someday",
            "Cancel…",
            "Skip",
            "Go to the week",
            "Turn the compost",
        ).forEach { compose.onNodeWithText(it).performClick() }
        assertThat(answered)
            .containsExactly("done", "2026-12-27", "2026-12-30", "pick", "someday", "cancel", "skip", "week", "open")
            .inOrder()
        compose.onNodeWithText("1 of 4").assertExists()
        compose.onNodeWithText("Late for 55 days").assertExists()
    }

    @Test
    fun `a repeating task is offered no someday`() {
        review(LifeFixture.review(line = 2))
        compose.onNodeWithText("Someday").assertDoesNotExist()
        compose.onNodeWithText("Cancel…").assertExists()
    }

    @Test
    fun `a vault that cannot be written is only walked through`() {
        review(LifeFixture.review(canWrite = false))
        compose.onNodeWithText("Done").assertDoesNotExist()
        compose.onNodeWithText("Skip").performClick()
        assertThat(answered).containsExactly("skip")
    }

    @Test
    fun `with three priorities the other stars are off, and say why`() {
        review(LifeFixture.week())
        compose.onNodeWithContentDescription("Three priorities are chosen").assertIsNotEnabled()
        compose.onAllNodesWithContentDescription("Take the priority off")[0].performClick()
        compose.onNodeWithText("Finish").performClick()
        assertThat(answered).containsExactly("Order bulbs", "finish").inOrder()
    }

    @Test
    fun `the review ends with what it did, the zeros left out`() {
        val said = mutableListOf<String>()
        compose.setContent {
            said += ReviewTally(moved = 3, done = 1, someday = 2).said()
            said += ReviewTally().said()
        }
        compose.waitForIdle()
        assertThat(said.take(2)).containsExactly("3 moved, 1 done, 2 someday", "Nothing changed").inOrder()
    }

    @Test
    fun `the trackers card logs each kind in its place`() {
        val logged = mutableListOf<String>()
        compose.setContent {
            TrackersCard(LifeFixture.trackers(), {}, { tracker, value ->
                logged +=
                    "${tracker.id}=$value"
            })
        }
        compose.onNodeWithTag("tracker-box-water").assertIsOff().performClick()
        compose.onNodeWithText("South").performClick()
        compose.onNodeWithTag("tracker-field-rain").performTextInput("rain")
        compose.onNodeWithTag("tracker-field-rain").performImeAction()
        assertThat(logged).containsExactly("water=", "bed=South").inOrder()
    }

    @Test
    fun `a number is logged from the keyboard`() {
        val logged = mutableListOf<String>()
        compose.setContent {
            TrackersCard(LifeFixture.trackers(), {}, { tracker, value ->
                logged +=
                    "${tracker.id}=$value"
            })
        }
        compose.onNodeWithTag("tracker-field-rain").performTextInput("12.5")
        compose.onNodeWithTag("tracker-field-rain").performImeAction()
        assertThat(logged).containsExactly("rain=12.5")
    }

    @Test
    fun `a logged tracker shows its value, and one not asked for today is not on the card`() {
        compose.setContent { TrackersCard(LifeFixture.trackers(logged = true), {}, { _, _ -> }) }
        compose.onNodeWithTag("tracker-box-water").assertIsOn()
        compose.onNodeWithTag("tracker-field-rain").assertDoesNotExist()
        compose.onNodeWithText("South").assertExists()
        compose.onNodeWithText("پرنده‌ها").assertDoesNotExist()
    }

    @Test
    fun `a vault that cannot be written shows the trackers and logs nothing`() {
        compose.setContent { TrackersCard(LifeFixture.trackers(canWrite = false), {}, { _, _ -> }) }
        compose.onNodeWithTag("tracker-box-water").assertDoesNotExist()
        compose.onNodeWithTag("tracker-field-rain").assertDoesNotExist()
        compose.onNodeWithText("Greenhouse").assertDoesNotExist()
    }

    @Test
    fun `no tracker is no card`() {
        compose.setContent { TrackersCard(TrackersUiState(loading = false), {}, { _, _ -> }) }
        compose.onNodeWithTag(TRACKERS_CARD_TAG).assertDoesNotExist()
    }

    @Test
    fun `a day of the grid is logged for that day`() {
        val logged = mutableListOf<Pair<String, LocalDate>>()
        compose.setContent {
            TrackersPage(LifeFixture.trackers(), { tracker, day, _ -> logged += tracker.id to day }, {})
        }
        compose.onAllNodesWithContentDescription("Thursday 24 December, Not logged")[0].performClick()
        assertThat(logged).containsExactly("water" to LocalDate.of(2026, 12, 24))
        compose.onNodeWithContentDescription("Saturday 26 December, North").assertExists()
    }

    @Test
    fun `the grid is five weeks from Monday, the last one today's`() {
        val weeks = gridWeeks(LocalDate.of(2026, 12, 30))
        assertThat(weeks).hasSize(5)
        assertThat(weeks.first().first()).isEqualTo(LocalDate.of(2026, 11, 30))
        assertThat(weeks.last().first()).isEqualTo(LocalDate.of(2026, 12, 28))
    }

    @Test
    fun `an empty dates page says how to write a day`() {
        compose.setContent { DatesAheadPage(DatesAheadUiState(loading = false), {}) }
        compose.onNodeWithText("[expires:: 2030-02-10 Passport]", substring = true).assertExists()
    }

    @Test
    fun `a day opens its own note`() {
        val opened = mutableListOf<String>()
        compose.setContent { DatesAheadPage(LifeFixture.dates(), { opened += it.path }) }
        compose.onNodeWithText("Sara's birthday · 36 years").performClick()
        compose.onNodeWithText("17 days ago").assertExists()
        assertThat(opened).containsExactly("People/Sara.md")
    }

    @Test
    fun `the whole row of an item ticks it, and it is tall enough for a thumb`() {
        val toggled = mutableListOf<Pair<String, Boolean>>()
        val added = mutableListOf<String>()
        compose.setContent {
            ShoppingPage(LifeFixture.shopping(), { toggled += it.task.text to it.bought }, { added += it })
        }
        compose
            .onNodeWithText("Bread")
            .assertHeightIsAtLeast(56.dp)
            .assertIsOff()
            .performClick()
        compose.onNodeWithText("Milk").assertIsOn().performClick()
        compose.onNodeWithTag(SHOPPING_ADD_TAG).performTextInput("Eggs")
        compose.onNodeWithTag(SHOPPING_ADD_TAG).performImeAction()
        compose.onNodeWithText("Rice").performClick()
        assertThat(toggled).containsExactly("Bread" to false, "Milk" to true).inOrder()
        assertThat(added).containsExactly("Eggs", "Rice").inOrder()
    }

    @Test
    fun `a list that cannot be written is only read`() {
        compose.setContent { ShoppingPage(LifeFixture.shopping(canWrite = false), {}, {}) }
        compose.onNodeWithTag(SHOPPING_ADD_TAG).assertDoesNotExist()
        compose.onNodeWithText("Bread").assertExists()
        compose.onNodeWithText("Bought before").assertDoesNotExist()
    }
}

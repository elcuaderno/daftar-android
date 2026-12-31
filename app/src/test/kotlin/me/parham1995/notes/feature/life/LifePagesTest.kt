package me.parham1995.notes.feature.life

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.feature.dates.DatesAheadPage
import me.parham1995.notes.feature.dates.DatesAheadUiState
import me.parham1995.notes.feature.review.GuidedReviewPage
import me.parham1995.notes.feature.review.ReviewAnswers
import me.parham1995.notes.feature.review.ReviewUiState
import me.parham1995.notes.feature.review.said
import me.parham1995.notes.feature.shopping.SHOPPING_ADD_TAG
import me.parham1995.notes.feature.shopping.SHOPPING_SECTION_TAG
import me.parham1995.notes.feature.shopping.SHOPPING_SHARE_ITEMS_TAG
import me.parham1995.notes.feature.shopping.ShoppingPage
import me.parham1995.notes.feature.shopping.ShoppingShareForm
import me.parham1995.notes.feature.shopping.ShoppingShareUiState
import me.parham1995.notes.feature.shopping.ShoppingUiState
import me.parham1995.notes.feature.trackers.TRACKERS_CARD_TAG
import me.parham1995.notes.feature.trackers.TrackersCard
import me.parham1995.notes.feature.trackers.TrackersPage
import me.parham1995.notes.feature.trackers.TrackersUiState
import me.parham1995.notes.feature.trackers.gridWeeks
import me.parham1995.notes.markdown.ReviewTally
import me.parham1995.notes.markdown.ShoppingList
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

    private fun shoppingPage(
        state: ShoppingUiState,
        done: MutableList<String>,
    ) = compose.setContent {
        ShoppingPage(
            state,
            onToggle = { done += "tick ${it.task.text}" },
            onAdd = {},
            onSection = { done += "in $it" },
            onMove = { task, section -> done += "${task.text} to $section" },
        )
    }

    @Test
    fun `the section is named and changed under the field`() {
        val done = mutableListOf<String>()
        shoppingPage(LifeFixture.shopping(), done)
        compose.onNodeWithText("In Food").performClick()
        compose.onAllNodesWithText("House").onLast().performClick()
        compose.onNodeWithTag(SHOPPING_SECTION_TAG).performClick()
        // Naming one is a dialog with a field, which never settles here.
        compose.onNodeWithText("New shop…").assertExists()
        assertThat(done).containsExactly("in House")
    }

    @Test
    fun `turning the phone keeps the row that is held, and one that is gone is let go`() {
        val restored = StateRestorationTester(compose)
        val moved = mutableListOf<String>()
        var state by mutableStateOf(LifeFixture.shopping())
        restored.setContent {
            ShoppingPage(state, {}, {}, onMove = { task, section -> moved += "${task.line} ${task.text} to $section" })
        }
        val bread = checkNotNull(state.items.find { it.task.text == "Bread" })
        compose.onNodeWithText("Bread").performTouchInput { longClick() }
        compose.onNodeWithText("Move to").assertExists()
        restored.emulateSavedInstanceStateRestore()
        compose.onNodeWithText("Move to").assertExists()
        // The note grew above it meanwhile.
        val lower = bread.task.copy(line = bread.task.line + 2)
        state = state.copy(items = state.items.map { if (it == bread) it.copy(task = lower) else it })
        compose.onNodeWithText("New shop…").assertExists()
        state = state.copy(items = state.items.filterNot { it.task.text == "Bread" })
        compose.onNodeWithText("Move to").assertDoesNotExist()
        assertThat(moved).isEmpty()
    }

    @Test
    fun `holding a row offers the other sections and moves it, and does not tick it`() {
        val done = mutableListOf<String>()
        shoppingPage(LifeFixture.shopping(), done)
        compose.onNodeWithText("Bread").performTouchInput { longClick() }
        compose.onNodeWithText("Move to").assertExists()
        // Its own is only the heading of its group.
        compose.onAllNodesWithText("Food").assertCountEquals(1)
        compose.onAllNodesWithText("House").onLast().performClick()
        compose.onNodeWithText("Move to").assertDoesNotExist()

        val actions = compose.onNodeWithText("Bread").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.single { it.label == "Move to another shop" }.action() }
        compose.onNodeWithText("New shop…").assertExists()
        assertThat(done).containsExactly("Bread to House")
    }

    @Test
    fun `a struck row is not held`() {
        shoppingPage(LifeFixture.shopping(), mutableListOf())
        compose.onNodeWithText("Milk").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.CustomActions))
        compose.onNodeWithText("Milk").performTouchInput { longClick() }
        compose.onNodeWithText("Move to").assertDoesNotExist()
    }

    private fun shared(
        state: ShoppingShareUiState,
        done: MutableList<String> = mutableListOf(),
    ) = compose.setContent {
        ShoppingShareForm(state, "Eggs", { done += it }, { done += "in $it" }, { done += "move $it" })
    }

    /** What is on the list already, each item apart from the direction of the others. */
    private fun there(vararg items: Pair<String, String>) =
        "On the list already: " +
            items.joinToString(", ") { (item, section) ->
                "\u2068$item\u2069" + if (section.isEmpty()) "" else " (\u2068$section\u2069)"
            }

    @Test
    fun `a shared list says what is there already, and offers to move what is under another heading`() {
        val done = mutableListOf<String>()
        shared(LifeFixture.share(), done)
        compose
            .onNodeWithText(there("Bread" to "Food", "نان سنگک" to "Food", "Lamp for the greenhouse" to "House"))
            .assertExists()
        compose.onNodeWithText("Move them here").assertIsOn().performClick()
        compose.onNodeWithText("In House").performClick()
        compose.onNodeWithText("Food").performClick()
        compose.onNodeWithTag(SHOPPING_SHARE_ITEMS_TAG).performTextReplacement("Eggs\nTea")
        assertThat(done).containsExactly("move false", "in Food", "Eggs\nTea").inOrder()
    }

    @Test
    fun `at most five of what is there are named, and with no shop chosen nothing is moved`() {
        val there = listOf("Bread", "Eggs", "Milk", "Rice", "Soap", "Tea")
        shared(LifeFixture.share(section = null).copy(look = ShoppingList.Look(here = there.map { it to "Food" })))
        compose
            .onNodeWithText(
                there(*there.take(5).map { it to "Food" }.toTypedArray()) + "…",
            ).assertExists()
        compose.onNodeWithText("No shop chosen").assertExists()
        compose.onNodeWithText("Move them here").assertDoesNotExist()
    }

    @Test
    fun `a shared list that cannot be added says why and keeps its text`() {
        var state by mutableStateOf(LifeFixture.share().copy(canWrite = false))
        compose.setContent { ShoppingShareForm(state, "Eggs", {}, {}, {}) }
        compose.onNodeWithText("This vault is read-only here, so nothing can be added.").assertExists()
        compose.onNodeWithText("Eggs").assertExists()
        compose.onNodeWithTag(SHOPPING_SECTION_TAG).assertDoesNotExist()
        compose.onNodeWithText("Move them here").assertDoesNotExist()

        state = ShoppingShareUiState(loading = false)
        compose.onNodeWithText("No shopping list").assertExists()
        compose.onNodeWithText("Eggs").assertExists()
    }

    @Test
    fun `a list that cannot be written is only read`() {
        compose.setContent { ShoppingPage(LifeFixture.shopping(canWrite = false), {}, {}) }
        compose.onNodeWithTag(SHOPPING_ADD_TAG).assertDoesNotExist()
        compose.onNodeWithText("Bread").assertExists()
        compose.onNodeWithText("Bought before").assertDoesNotExist()
        compose.onNodeWithTag(SHOPPING_SECTION_TAG).assertDoesNotExist()
        compose.onNodeWithText("Bread").performTouchInput { longClick() }
        compose.onNodeWithText("Move to").assertDoesNotExist()
    }
}

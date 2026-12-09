package me.parham1995.notes.feature.today

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.WorkTask
import me.parham1995.notes.obsidian.DayPlan
import me.parham1995.notes.obsidian.PlannedTask
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Plan day's preview (`day-planning.md` §3.5): a length chip offers the
 * phone's lengths, a check box leaves a task out, Postpone names the next
 * working day, and Apply is off when nothing is left to write.
 *
 * Every fixture here is made up. The repository is public; the vault is not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h891dp")
class PlanDayFormTest {
    @get:Rule
    val compose = createComposeRule()

    private val day = LocalDate.of(2026, 12, 9)

    private fun task(
        key: Long,
        text: String,
    ) = WorkTask(path = "Tasks/Home.md", line = key.toInt(), text = text, status = ' ', key = key)

    private val review = task(1, "Write the review")
    private val bank = task(2, "Call the bank")
    private val garden = task(3, "Dig the garden")

    private fun preview(skipped: Set<Long> = emptySet()) =
        PlanPreview(
            day = day,
            plan =
                DayPlan(
                    listOf(PlannedTask(review, null, 540, 570), PlannedTask(bank, null, 570, 600)),
                    listOf(garden),
                ),
            skipped = skipped,
            next = LocalDate.of(2026, 12, 10),
            unfitRows =
                mapOf(
                    3L to
                        TaskRow(
                            id = 3,
                            noteId = 30,
                            text = garden.text,
                            state = "UNCHECKED",
                            section = "",
                            blockIndex = 0,
                            line = 3,
                            actionableOn = day.toString(),
                            recurring = null,
                            notePath = "Tasks/Home.md",
                            noteTitle = "Home",
                            vaultId = 1,
                        ),
                ),
        )

    @Test
    fun theFormSaysThePlanAndHandsBackEachChoice() {
        val lengths = mutableListOf<Pair<Long, Int>>()
        val toggled = mutableListOf<Long>()
        val postponed = mutableListOf<List<Long>>()
        var applied = 0
        compose.setContent {
            PlanDayForm(
                preview = preview(),
                areas = AreaMap(emptyList()),
                onLength = { key, minutes -> lengths += key to minutes },
                onToggle = { toggled += it },
                onPostpone = { postponed += it },
                onApply = { applied++ },
            )
        }
        compose.onNodeWithText("09:00–09:30").assertExists()
        compose.onNodeWithText("Does not fit").assertExists()
        compose.onNodeWithTag("plan-length-2").performClick()
        compose.onNodeWithText("1h 30m").performClick()
        compose.onNodeWithTag("plan-skip-1").performClick()
        compose.onNodeWithText("Postpone to Thursday 10 December").performClick()
        compose.onNodeWithTag(PLAN_APPLY_TAG).assertIsEnabled().performClick()
        assertThat(lengths).containsExactly(2L to 90)
        assertThat(toggled).containsExactly(1L)
        assertThat(postponed).containsExactly(listOf(3L))
        assertThat(applied).isEqualTo(1)
    }

    @Test
    fun applyIsOffWithEveryTaskLeftOut() {
        compose.setContent {
            PlanDayForm(preview(skipped = setOf(1, 2)), AreaMap(emptyList()), { _, _ -> }, {}, {}, {})
        }
        compose.onNodeWithTag(PLAN_APPLY_TAG).assertIsNotEnabled()
    }
}

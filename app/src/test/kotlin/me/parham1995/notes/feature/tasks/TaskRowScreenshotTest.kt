package me.parham1995.notes.feature.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.data.database.TaskRow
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
 * A task's row as the lists draw it: its day in words at the end of the
 * title's line, the red only for a due day that passed, a Persian task from
 * the right in Persian words, a Jalali rule's day as its Jalali date, and
 * all of it again at a large text size. Made-up tasks on one fixed day.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskRowScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    private val today = LocalDate.of(2026, 12, 1)

    private fun row(
        text: String,
        day: String?,
        due: Boolean = true,
        recurring: String? = null,
    ) = TaskRow(
        id = text.hashCode().toLong(),
        noteId = 1,
        text = text,
        state = "UNCHECKED",
        section = "Beds",
        blockIndex = 0,
        line = 3,
        actionableOn = day,
        recurring = recurring,
        notePath = "Garden.md",
        noteTitle = "Garden",
        vaultId = 1,
        due = day?.takeIf { due },
    )

    private val rows =
        listOf(
            row("Water the seedlings", "2026-11-28"),
            row("Order the bulbs", "2026-11-27", due = false),
            row("Sharpen the shears and oil the hinges of the old greenhouse door before the frost", "2026-12-02"),
            row("Rake the leaves", "2026-12-12"),
            row("Prune the pear tree", "2027-02-03"),
            row("کتاب باغبانی را برگردان", "2026-11-28"),
            row("بذرها را بکار", "2026-12-25"),
            row("Pay the garden's rent", "2026-12-22", recurring = "every jalali month"),
            row("Mend the fence", null),
        )

    private fun show(
        rows: List<TaskRow>,
        fontScale: Float = 1f,
        theme: ThemeChoice = ThemeChoice.LIGHT,
    ) {
        compose.setContent {
            NotesTheme(theme) {
                CompositionLocalProvider(
                    LocalLucide provides lucide,
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                ) {
                    Surface(Modifier.testTag(PAGE).width(411.dp), color = MaterialTheme.colorScheme.background) {
                        Column {
                            rows.forEach {
                                TaskRowView(row = it, today = today, onComplete = {}, onReschedule = {}, onClick = {})
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `the rows, light`() {
        show(rows)
        capture("task_rows_light")
    }

    @Test
    fun `the rows at twice the text size, dark`() {
        // The ones that wrap, that have the longest days, and the Persian one.
        show(listOf(0, 2, 4, 5).map(rows::get), fontScale = 2f, theme = ThemeChoice.DARK)
        capture("task_rows_large")
    }

    @Test
    fun `a screen reader hears the words and the day as written`() {
        show(rows)
        compose.onNodeWithContentDescription("3 days late, 2026-11-28").assertExists()
        compose.onNodeWithContentDescription("4 days ago, 2026-11-27").assertExists()
        compose.onNodeWithContentDescription("Tomorrow, 2026-12-02").assertExists()
        compose.onNodeWithContentDescription("12 Dec, 2026-12-12").assertExists()
        compose.onNodeWithContentDescription("3 Feb 2027, 2027-02-03").assertExists()
        // A task in Persian says its day in Persian, with Persian digits.
        compose.onNodeWithContentDescription("۳ روز تأخیر, 2026-11-28").assertExists()
        // A far one is its Jalali day.
        compose.onNodeWithContentDescription("۴ دی, 2026-12-25").assertExists()
        // A Jalali rule's day is shown as its Jalali date.
        compose.onNodeWithText("۱ دی ۱۴۰۵").assertExists()
    }

    @Test
    fun `a Persian row's box is on the right and its day on the left`() {
        show(listOf(row("کتاب باغبانی را برگردان", "2026-11-28")))
        val box = compose.onNode(isToggleable(), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val text =
            compose.onNodeWithText("کتاب باغبانی را برگردان", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val day =
            compose
                .onNodeWithContentDescription("۳ روز تأخیر, 2026-11-28", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        assertThat(box.left).isAtLeast(text.right)
        assertThat(day.right).isAtMost(text.left)
    }

    @Test
    fun `the row and its box are large enough to touch`() {
        show(listOf(row("Mend the fence", null)))
        compose.onNodeWithTag(PAGE).assertHeightIsAtLeast(48.dp)
        compose
            .onNode(isToggleable(), useUnmergedTree = true)
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun `the held task's sheet says the exact day`() {
        compose.setContent {
            WorkTaskList(
                groups = listOf(WorkListGroup("Beds", "Beds", rows = rows.take(1))),
                waiting = false,
                canWrite = true,
                today = today,
                onComplete = {},
                onReschedule = { _, _ -> },
                onOpen = {},
            )
        }
        compose.onNodeWithText("Water the seedlings").performTouchInput { longClick() }
        compose.onNodeWithText("Due \u20662026-11-28\u2069").assertExists()
    }

    private fun capture(name: String) {
        compose.waitForIdle()

        compose.onNodeWithTag(PAGE).captureRoboImage(
            filePath = File(roborazziSystemPropertyOutputDirectory(), "$name.png").path,
            roborazziOptions =
                RoborazziOptions(
                    compareOptions =
                        RoborazziOptions.CompareOptions(
                            changeThreshold = 0f,
                            imageComparator = SimpleImageComparator(maxDistance = MAX_PIXEL_DISTANCE),
                        ),
                ),
        )
    }

    private companion object {
        const val PAGE = "page"

        /** The renderer's tolerance, for another OS's anti-aliasing. */
        const val MAX_PIXEL_DISTANCE = 0.1f
    }
}

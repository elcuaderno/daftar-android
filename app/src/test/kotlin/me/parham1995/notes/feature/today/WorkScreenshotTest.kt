package me.parham1995.notes.feature.today

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.feature.inbox.InboxList
import me.parham1995.notes.feature.inbox.InboxUiState
import me.parham1995.notes.feature.tasks.WorkListGroup
import me.parham1995.notes.feature.tasks.WorkTaskList
import me.parham1995.notes.markdown.Inbox
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.TaskStatus
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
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
 * The redesign's new work pages as drawn, in both themes: Today, the
 * Upcoming list and the Inbox, from made-up tasks on one fixed day, so the
 * pictures do not move with the calendar.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorkScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    private val today = LocalDate.of(2026, 12, 1)

    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    /** A garden's tasks as a vault's work: overdue, due, in progress, slipped and waiting. */
    private fun work(): VaultWork {
        val text =
            "- [ ] Water the seedlings 📅 2026-11-28\n- [ ] Turn the compost ⏳ 2026-12-01\n- [/] Mend the fence\n" +
                "- [/] Paint the shed ⏳ 2026-11-25\n- [ ] Order bulbs ⏳ 2026-11-27\n" +
                "- [w] Borrow the ladder [waiting:: Arian] ⏳ 2026-11-20\n" +
                "- [ ] Plant the tulips [reason:: frost first] ⏳ 2026-11-26\n" +
                "- [ ] Rake the leaves 📅 2026-12-03\n- [ ] Sharpen the shears ⏳ 2026-12-02\n"
        val parsed = TaskExtractor.extract(MarkdownParser.parseNote(text))
        val tasks = parsed.mapIndexed { i, task -> WorkTask.of("Garden.md", task, key = i + 1L) }
        val rows =
            parsed.mapIndexed { i, task ->
                WorkTaskRow(
                    id = i + 1L,
                    noteId = 1,
                    text = task.text,
                    state = task.state.name,
                    section = "",
                    blockIndex = 0,
                    line = task.line,
                    actionableOn = task.due ?: task.scheduled,
                    recurring = null,
                    notePath = "Garden.md",
                    noteTitle = "Garden",
                    vaultId = 1,
                    status = task.status.toString(),
                    reason = task.reason,
                    start = task.start,
                    scheduled = task.scheduled,
                    due = task.due,
                    priority = null,
                    taskId = null,
                    dependsOn = "",
                    waiting = task.waiting,
                    epic = null,
                    parentLine = null,
                    headingLinks = "",
                )
            }
        return VaultWork(1, WorkItems(tasks, emptyList(), statuses), rows.associateBy { it.id })
    }

    @Test
    fun `today, dark`() = todayPage(ThemeChoice.DARK, "today_dark")

    @Test
    fun `today, light`() = todayPage(ThemeChoice.LIGHT, "today_light")

    @Test
    fun `upcoming, dark`() = upcoming(ThemeChoice.DARK, "upcoming_dark")

    @Test
    fun `upcoming, light`() = upcoming(ThemeChoice.LIGHT, "upcoming_light")

    @Test
    fun `the inbox, dark`() = inbox(ThemeChoice.DARK, "inbox_dark")

    @Test
    fun `the inbox, light`() = inbox(ThemeChoice.LIGHT, "inbox_light")

    private fun todayPage(
        theme: ThemeChoice,
        name: String,
    ) {
        val state = build(work(), VaultPlaces(vaultId = 1), TodayCalendar(), today, canWrite = true)
        page(theme) {
            TodayPage(
                state = state,
                calendar = TodayCalendar(),
                onComplete = {},
                onReschedule = { _, _ -> },
                onMoveToToday = {},
                onOpen = {},
                onOpenUpcoming = {},
                onOpenPath = {},
                onFocus = {},
                today = today,
            )
        }
        capture(name)
    }

    private fun upcoming(
        theme: ThemeChoice,
        name: String,
    ) {
        val rows =
            build(
                work(),
                VaultPlaces(vaultId = 1),
                TodayCalendar(),
                today,
                canWrite = true,
            ).doToday.map { it.row }
        page(theme) {
            WorkTaskList(
                groups =
                    listOf(
                        WorkListGroup(key = "tomorrow", title = "Tomorrow", rows = rows.take(2)),
                        WorkListGroup(key = "thursday", title = "Thursday, 3 December", rows = rows.drop(2)),
                    ),
                waiting = false,
                canWrite = true,
                today = today,
                onComplete = {},
                onReschedule = { _, _ -> },
                onOpen = {},
            )
        }
        capture(name)
    }

    private fun inbox(
        theme: ThemeChoice,
        name: String,
    ) {
        val text =
            "## Ideas\n\n- Ask about the allotment\n- A book on compost,\n  the one the library had\n\n## Calls\n\n- Call the nursery\n"
        page(theme) {
            InboxList(
                InboxUiState(loading = false, items = Inbox.listed(text), exists = true),
                onOpen = {},
                onCapture = {},
            )
        }
        capture(name)
    }

    private fun page(
        theme: ThemeChoice,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            NotesTheme(theme) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    Surface(
                        Modifier.testTag(PAGE).width(411.dp).height(PAGE_HEIGHT),
                        color = MaterialTheme.colorScheme.background,
                    ) { content() }
                }
            }
        }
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
        val PAGE_HEIGHT = 640.dp

        /** The renderer's tolerance, for another OS's anti-aliasing. */
        const val MAX_PIXEL_DISTANCE = 0.1f
    }
}

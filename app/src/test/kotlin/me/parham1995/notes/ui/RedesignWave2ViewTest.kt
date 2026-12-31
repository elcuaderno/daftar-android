package me.parham1995.notes.ui

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.data.VaultPlaces
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.feature.home.TODAY_COUNTS_TAG
import me.parham1995.notes.feature.home.TodayHomeCard
import me.parham1995.notes.feature.inbox.InboxList
import me.parham1995.notes.feature.inbox.InboxUiState
import me.parham1995.notes.feature.sync.SettingsResults
import me.parham1995.notes.feature.tasks.TaskView
import me.parham1995.notes.feature.tasks.TasksSegments
import me.parham1995.notes.feature.today.build
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.EmptyStates
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.Inbox
import me.parham1995.notes.markdown.InboxItem
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.TaskStatus
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import me.parham1995.notes.obsidian.SettingsPage
import me.parham1995.notes.ui.icon.LocalLucide
import me.parham1995.notes.ui.icon.LucideSet
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * The redesign's wave 2 on the phone, drawn (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17): Undo's snackbar (56), the settings' search
 * (57), Home's Today card (22), the Inbox (14), the Tasks segments, the
 * focus chips, and the new empty states in the spec's words.
 */
@RunWith(RobolectricTestRunner::class)
class RedesignWave2ViewTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    @Test
    fun aTickShowsAnUndoToast() {
        var undone = 0
        var said by mutableStateOf<Said?>(null)
        compose.setContent {
            val snackbar = remember { SnackbarHostState() }
            SaidEffect(said, snackbar, onUndo = { undone++ }, onShown = { said = null })
            SnackbarHost(snackbar)
        }
        said = Said(UiText.Raw("Completed: Book the train"), undo = true)
        compose.waitForIdle()
        compose.onNodeWithText("Completed: Book the train").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertThat(undone).isEqualTo(1)
        assertThat(said).isNull()
    }

    @Test
    fun aSaidWithNoUndoOffersNone() {
        compose.setContent {
            val snackbar = remember { SnackbarHostState() }
            SaidEffect(Said(UiText.Raw("Saved")), snackbar, onUndo = {}, onShown = {})
            SnackbarHost(snackbar)
        }
        compose.onNodeWithText("Saved").assertExists()
        compose.onNodeWithText("Undo").assertDoesNotExist()
    }

    @Test
    fun aSaidWithAnActionOffersThatAndNotUndo() {
        var acted = 0
        var undone = 0
        var said by mutableStateOf<Said?>(
            Said(UiText.Raw("Bread is already under Food"), action = UiText.Raw("Move here")),
        )
        compose.setContent {
            val snackbar = remember { SnackbarHostState() }
            SaidEffect(said, snackbar, onUndo = { undone++ }, onShown = { said = null }, onAction = { acted++ })
            SnackbarHost(snackbar)
        }
        compose.onNodeWithText("Undo").assertDoesNotExist()
        compose.onNodeWithText("Move here").performClick()
        compose.waitForIdle()
        assertThat(acted).isEqualTo(1)
        assertThat(undone).isEqualTo(0)
        assertThat(said).isNull()
    }

    @Test
    fun searchingZoomFindsTheTextSize() {
        var opened: Pair<SettingsPage, String?>? = null
        compose.setContent { SettingsResults("zoom") { page, key -> opened = page to key } }
        compose.onNodeWithText("Text size").assertExists()
        compose.onNodeWithText("Appearance › Text").assertExists()
        compose.onNodeWithText("Text size").performClick()
        assertThat(opened).isEqualTo(SettingsPage.APPEARANCE to "android.appearance.text_scale")
    }

    @Test
    fun aSearchThatFindsNothingSaysSo() {
        compose.setContent { SettingsResults("zzz") { _, _ -> } }
        compose.onNodeWithText("No setting matches “zzz”").assertExists()
    }

    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    /** The tasks of test 17 as a vault's work, each a row the write path could take. */
    private fun work(): VaultWork {
        val text =
            "- [ ] A 📅 2026-11-28\n- [ ] B ⏳ 2026-12-01\n- [/] C\n- [/] D ⏳ 2026-11-25\n- [ ] E ⏳ 2026-11-27\n" +
                "- [w] F [waiting:: Arian] ⏳ 2026-11-20\n- [ ] G [reason:: visa first] ⏳ 2026-11-26\n" +
                "- [ ] H 📅 2026-12-03\n- [w] I ⏳ 2026-12-10\n- [ ] J\n"
        val parsed = TaskExtractor.extract(MarkdownParser.parseNote(text))
        val tasks = parsed.mapIndexed { i, task -> WorkTask.of("Tasks/Personal.md", task, key = i + 1L) }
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
                    notePath = "Tasks/Personal.md",
                    noteTitle = "Personal",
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
    fun theHomeCardShowsThreeRows() {
        val today = LocalDate.of(2026, 12, 1)
        val state = build(work(), VaultPlaces(vaultId = 1), TodayCalendar(), today, canWrite = true)
        val ticked = mutableListOf<TaskRow>()
        compose.setContent {
            NotesTheme(ThemeChoice.LIGHT) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    TodayHomeCard(state, TodayCalendar(), 0, onOpen = {}, onComplete = { ticked += it }, onFocus = {})
                }
            }
        }
        // The card is one button, so its words are read in the tree it merges.
        compose.onNodeWithTag(TODAY_COUNTS_TAG, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("1 overdue · 1 due · 2 in progress", useUnmergedTree = true).assertExists()
        listOf("A", "B", "D").forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }
        compose.onNodeWithText("C", useUnmergedTree = true).assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Mark as done", useUnmergedTree = true)[1].performClick()
        assertThat(ticked.map { it.text }).containsExactly("B")
    }

    @Test
    fun theInboxListsItsItemsAndOpensTheNote() {
        val text =
            "## 2026-11-30\n\n- Call the bank\n    - about the card\n- Book the dentist\n\n" +
                "A loose paragraph.\n\n## 2026-12-01\n"
        val opened = mutableListOf<InboxItem>()
        compose.setContent {
            InboxList(
                InboxUiState(loading = false, items = Inbox.listed(text), exists = true),
                onOpen = { opened += it },
                onCapture = {},
            )
        }
        compose.onNodeWithText("Call the bank about the card").assertExists()
        compose.onNodeWithText("Book the dentist").performClick()
        compose.onNodeWithText("A loose paragraph.").assertExists()
        assertThat(opened.single().line).isEqualTo(4)
    }

    @Test
    fun theSegmentsAreTheFourViews() {
        var shown by mutableStateOf(TaskView.READY)
        compose.setContent { TasksSegments(shown, onShow = { shown = it }) }
        listOf("Ready", "Waiting", "Board", "Epics").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Board").performClick()
        assertThat(shown).isEqualTo(TaskView.BOARD)
    }

    @Test
    fun theChipsSetAndClearTheFocus() {
        val areas = listOf(Area("hatchup", "HatchUp", tasks = listOf("Tasks/HatchUp.md")))
        var focus by mutableStateOf<Focus?>(null)
        compose.setContent {
            CompositionLocalProvider(LocalLucide provides lucide) { FocusChips(areas, focus, onFocus = { focus = it }) }
        }
        compose.onNodeWithText("HatchUp").performClick()
        assertThat(focus).isEqualTo(Focus.On("hatchup"))
        compose.onNodeWithText("HatchUp").performClick()
        assertThat(focus).isNull()
        compose.onNodeWithText("No area").performClick()
        assertThat(focus).isEqualTo(Focus.NoArea)
    }

    @Test
    fun theFocusChipSaysWhatItClears() {
        compose.setContent {
            CompositionLocalProvider(LocalLucide provides lucide) {
                FocusChip(area = null, name = "HatchUp", onClear = {})
            }
        }
        compose.onNodeWithContentDescription("Focus: HatchUp, clears the focus").assertExists()
    }

    @Test
    fun theNewEmptyStatesSayTheSpecsWords() {
        val states =
            listOf(
                EmptyStates.inbox(true, "Scratchpad.md"),
                EmptyStates.inbox(false, "Scratchpad.md"),
                EmptyStates.narrowed("HatchUp", unfocusedEmpty = false)!!,
                EmptyStates.settingsSearch("zzz"),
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

    /** Today's page groups the work by the core's rule; the focus empties a list the vault does not. */
    @Test
    fun theFocusNarrowsToday() {
        val today = LocalDate.of(2026, 12, 1)
        val areas = AreaMap(listOf(Area("hatchup", "HatchUp", tasks = listOf("Tasks/HatchUp.md"))))
        val focused =
            build(
                work(),
                VaultPlaces(vaultId = 1, areas = areas, focus = Focus.On("hatchup")),
                TodayCalendar(),
                today,
                true,
            )
        assertThat(focused.doToday).isEmpty()
        assertThat(focused.places.focusName).isEqualTo("HatchUp")
        val all = build(work(), VaultPlaces(vaultId = 1, areas = areas), TodayCalendar(), today, true)
        assertThat(all.doToday.map { it.row.text }).containsExactly("A", "B", "D", "C").inOrder()
    }
}

package me.parham1995.notes.feature.tasks

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.parham1995.notes.feature.shopping.ShoppingVault
import me.parham1995.notes.ui.NewTask
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * The shopping list's items are in none of the pages of tasks
 * (`shopping-list.md`, section 1), whatever days they have: each page asked
 * through its own view model, over a vault as a sync leaves it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ShoppingLeftOutTest {
    private lateinit var vault: ShoppingVault

    private val today = LocalDate.now()
    private val shopping = "- [ ] Lamp ⏳ $today\n- [ ] Rope 📅 ${today.plusDays(1)}\n- [/] Paint\n- [ ] Soap\n"
    private val home = "## Garden\n\n- [ ] Water the beds ⏳ $today\n- [ ] Rake 📅 ${today.plusDays(2)}\n"

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        vault = ShoppingVault()
    }

    @After
    fun tearDown() {
        runBlocking { vault.close() }
        Dispatchers.resetMain()
    }

    private suspend fun read(canWrite: Boolean = true) {
        vault.add(1, shopping, canWrite)
        vault.index(1, mapOf("Home.md" to home))
    }

    private suspend fun <T> CoroutineScope.settled(
        state: StateFlow<T>,
        ready: (T) -> Boolean,
    ): T {
        launch(Dispatchers.Main) { state.collect {} }
        return state.first(ready)
    }

    @Test
    fun `the board has no card and no file of it`() =
        runTest {
            read()
            val board = backgroundScope.settled(vault.board().state) { !it.loading }
            assertThat(board.columns.flatMap { it.tasks }.map { it.text }).containsExactly("Water the beds", "Rake")
            assertThat(board.sources.map { it.path }).containsExactly("Home.md")
            assertThat(board.open).isEqualTo(2)
        }

    @Test
    fun `the calendar has none of it on its days`() =
        runTest {
            read()
            val agenda = backgroundScope.settled(vault.agenda().state) { !it.loading }
            assertThat(agenda.days.flatMap { it.tasks }.map { it.text }).containsExactly("Water the beds", "Rake")
        }

    @Test
    fun `Upcoming has none of it, and New Task does not offer its note`() =
        runTest {
            read()
            val upcoming = backgroundScope.settled(vault.upcoming().state) { !it.loading }
            assertThat(upcoming.days.flatMap { it.rows }.map { it.text }).containsExactly("Rake")
            assertThat(upcoming.sources.map { it.path }).containsExactly("Home.md")
        }

    @Test
    fun `Today, its next day and Plan day pass it over`() =
        runTest {
            read()
            val model = vault.today()
            val page = backgroundScope.settled(model.state) { !it.loading }
            assertThat(page.doToday.map { it.row.text }).containsExactly("Water the beds")
            assertThat(page.nextDated).isEqualTo("Rake" to today.plusDays(2))
            model.openPlan().join()
            val plan = checkNotNull(model.plan.value).plan
            assertThat(plan.planned.map { it.task.text } + plan.unfit.map { it.text })
                .containsExactly("Water the beds")
        }

    @Test
    fun `a new task on Today goes in a task file, and is offered only where it can be written`() =
        runTest {
            read()
            val model = vault.today()
            val page = backgroundScope.settled(model.state) { it.canAdd }
            assertThat(page.sources.map { it.path }).containsExactly("Home.md")
            assertThat(page.sectionsByPath).containsExactly("Home.md", listOf("Garden"))

            vault.remote.content = home
            model.addTask(NewTask("Home.md", "Garden", "Prune", created = "$today", scheduled = "$today")).join()
            val after = model.state.first { it.doToday.size == 2 }
            assertThat(after.doToday.map { it.row.text }).containsExactly("Water the beds", "Prune")
        }

    @Test
    fun `a vault that cannot be written offers no new task on Today`() =
        runTest {
            read(canWrite = false)
            val page = backgroundScope.settled(vault.today().state) { !it.loading }
            assertThat(page.sources).isNotEmpty()
            assertThat(page.canAdd).isFalse()
        }
}

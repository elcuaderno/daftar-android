package me.parham1995.notes.feature.shopping

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import me.parham1995.notes.R
import me.parham1995.notes.ui.UiText
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** Where the page puts what is added and moved (`shopping-list.md`, sections 2 and 3). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ShoppingViewModelTest {
    private lateinit var vault: ShoppingVault

    private val note = "## Food\n\n- [ ] Bread ➕ 2026-12-20\n\n## House\n\n- [ ] Lamp ➕ 2026-12-24\n"
    private val today = LocalDate.now().toString()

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

    private suspend fun TestScope.open(text: String): ShoppingViewModel {
        vault.add(1, text)
        val model = ShoppingViewModel(vault.repository, vault.writes, vault.life)
        backgroundScope.launch(Dispatchers.Main) { model.state.collect {} }
        model.state.first { it.canWrite }
        return model
    }

    @Test
    fun `the section is the list's until the first add, and does not jump after it`() =
        runTest {
            val model = open("## House\n\n- [ ] Lamp ➕ 2026-12-24\n\n## Food\n\n- [ ] Bread ➕ 2026-12-20\n")
            assertThat(model.state.value.section).isEqualTo("House")
            model.add("Eggs").join()
            assertThat(vault.note()).startsWith("## House\n\n- [ ] Lamp ➕ 2026-12-24\n- [ ] Eggs ➕ $today\n")

            // From somewhere else, to the other section.
            vault.writes.addToBuy(1, ShoppingVault.NOTE, listOf("Rice"), "Food")
            assertThat(model.state.first { it.list?.offered == "Food" }.section).isEqualTo("House")
        }

    @Test
    fun `an item under another heading is said, and moved only when asked`() =
        runTest {
            val model = open(note)
            model.add("bread").join()
            val said = model.state.first { it.said != null }.said
            assertThat(said?.text).isEqualTo(UiText.Resource(R.string.shopping_already_under, listOf("Bread", "Food")))
            assertThat(said?.action).isEqualTo(UiText.Resource(R.string.shopping_move_here))
            assertThat(vault.note()).isEqualTo(note)

            model.moveFound()
            model.state.first { state -> state.items.all { it.task.section == "House" } }
            assertThat(vault.note())
                .isEqualTo("## Food\n\n## House\n\n- [ ] Lamp ➕ 2026-12-24\n- [ ] Bread ➕ 2026-12-20\n")
        }

    @Test
    fun `an item in the section, or anywhere with none chosen, is to buy already`() =
        runTest {
            val model = open(note)
            model.add(" lamp ").join()
            assertThat(
                model.state
                    .first { it.said != null }
                    .said
                    ?.text,
            ).isEqualTo(UiText.Resource(R.string.shopping_already, listOf("lamp")))
            assertThat(vault.remote.messages).isEmpty()
        }

    @Test
    fun `with no shop chosen an item there already is said with its heading`() =
        runTest {
            val model = open("## Food\n\n- [x] Rice ✅ 2026-12-20\n")
            assertThat(model.state.value.section).isNull()
            model.add("Eggs").join()
            model.state.first { it.items.isNotEmpty() }
            val written = vault.note()
            model.add("eggs").join()
            // What the first add said offers Undo, and can still be there.
            val said = model.state.first { it.said?.undo == false }.said
            assertThat(said?.text).isEqualTo(UiText.Resource(R.string.shopping_already_under, listOf("Eggs", "Food")))
            assertThat(vault.note()).isEqualTo(written)
        }

    @Test
    fun `with no shop to offer an item is added all the same, and a new shop is made with its first item`() =
        runTest {
            val model = open("- [ ] Bread\n")
            assertThat(model.state.value.section).isNull()
            model.add("bread").join()
            assertThat(
                model.state
                    .first { it.said != null }
                    .said
                    ?.text,
            ).isEqualTo(UiText.Resource(R.string.shopping_already, listOf("bread")))
            model.add("Eggs").join()
            model.choose("Corner shop")
            assertThat(model.state.first { it.section != null }.sections).containsExactly("Corner shop")
            assertThat(vault.note()).isEqualTo("- [ ] Bread\n- [ ] Eggs ➕ $today\n")
            model.add("Tea").join()
            assertThat(vault.note())
                .isEqualTo("- [ ] Bread\n- [ ] Eggs ➕ $today\n\n## Corner shop\n\n- [ ] Tea ➕ $today\n")
        }
}

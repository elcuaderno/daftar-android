package me.parham1995.notes.feature.shopping

import android.content.Context
import android.content.Intent
import android.text.SpannableString
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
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

/** The share sheet's Shopping List (`shopping-list.md`, section 3): when it is offered, what it reads and what Add writes. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ShoppingShareTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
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

    private fun share(
        text: CharSequence? = null,
        html: String? = null,
        subject: String? = null,
    ) = Intent(Intent.ACTION_SEND).setType("text/plain").apply {
        text?.let { putExtra(Intent.EXTRA_TEXT, it) }
        html?.let { putExtra(Intent.EXTRA_HTML_TEXT, it) }
        subject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
    }

    /** The view model with its state kept warm, as the open sheet keeps it. */
    private fun TestScope.open(saved: SavedStateHandle = SavedStateHandle()): ShoppingShareViewModel {
        val model = ShoppingShareViewModel(saved, vault.repository, vault.writes, vault.life)
        backgroundScope.launch(Dispatchers.Main) { model.state.collect {} }
        return model
    }

    private suspend fun ShoppingShareViewModel.until(ready: (ShoppingShareUiState) -> Boolean) = state.first(ready)

    private fun targets(): List<String> =
        context.packageManager
            .queryIntentActivities(share("Eggs"), 0)
            .map { it.activityInfo.name }

    @Test
    fun `the target is off until it is offered, and goes off again`() {
        val name = ShoppingShareActivity::class.java.name
        assertThat(targets()).doesNotContain(name)
        ShoppingShare.offer(context, true)
        assertThat(targets()).contains(name)
        ShoppingShare.offer(context, false)
        assertThat(targets()).doesNotContain(name)
    }

    @Test
    fun `it is offered for a vault that names a note and can be written`() =
        runTest {
            vault.add(1, note)
            vault.add(2, note, canWrite = false)
            vault.add(3, null)
            val offered = (1L..3L).map { ShoppingShare.offered(flowOf(it), vault.life, vault.writes).first() }
            assertThat(offered).containsExactly(true, false, false).inOrder()
        }

    @Test
    fun `a chat is one item a line, and the subject is not read`() {
        val chat =
            "[11:58, 30/12/2026] Sara Example: Eggs\nSoap (jabón)\n[11:59, 30/12/2026] Sara Example: Milk: 2 bottles"
        assertThat(ShoppingShare.items(share(SpannableString(chat), subject = "From the chat")))
            .containsExactly("Eggs", "Soap (jabón)", "Milk: 2 bottles")
            .inOrder()
        assertThat(ShoppingShare.items(share(subject = "From the chat"))).isEmpty()
        assertThat(ShoppingShare.items(Intent(Intent.ACTION_MAIN).putExtra(Intent.EXTRA_TEXT, "Eggs"))).isEmpty()
    }

    @Test
    fun `HTML is read only when there is no plain text`() {
        val list = "<ul><li>Eggs</li><li>Milk</li></ul>"
        assertThat(ShoppingShare.items(share("Rice", html = list))).containsExactly("Rice")
        assertThat(ShoppingShare.items(share(" ", html = list))).containsExactly("Eggs", "Milk").inOrder()
        assertThat(ShoppingShare.items(share(html = "<div>Eggs</div><div>Milk<br>Rice</div>")))
            .containsExactly("Eggs", "Milk", "Rice")
            .inOrder()
    }

    @Test
    fun `Add is one write in the section, with what is under another heading moved to it`() =
        runTest {
            vault.add(1, note)
            val model = open()
            model.receive(listOf("Eggs", "bread", "lamp"))
            val state = model.until { it.look.new.isNotEmpty() }
            // Where the last item was added.
            assertThat(state.section).isEqualTo("House")
            assertThat(state.look.here).containsExactly("lamp" to "House")
            assertThat(state.look.elsewhere).containsExactly("bread" to "Food")
            assertThat(state.offersMove).isTrue()

            model.add()
            assertThat(model.until { it.finished != null }.finished)
                .isEqualTo(UiText.Plural(R.plurals.shopping_added, 2))
            assertThat(vault.remote.messages).hasSize(1)
            assertThat(vault.note())
                .isEqualTo(
                    "## Food\n\n## House\n\n- [ ] Lamp ➕ 2026-12-24\n- [ ] Eggs ➕ $today\n- [ ] Bread ➕ 2026-12-20\n",
                )
        }

    @Test
    fun `without the move they stay, and alone there is nothing to add`() =
        runTest {
            vault.add(1, note)
            val model = open()
            model.receive(listOf("Bread"))
            assertThat(model.until { it.look.elsewhere.isNotEmpty() }.canAdd).isTrue()
            model.move(false)
            assertThat(model.until { !it.move }.canAdd).isFalse()

            // In its own section there is nothing to move.
            model.move(true)
            model.choose("Food")
            val there = model.until { it.look.here.isNotEmpty() }
            assertThat(there.offersMove).isFalse()
            assertThat(there.canAdd).isFalse()

            model.move(false)
            model.edit("Bread\n[11:58, 30/12/2026] Sara: Tea")
            model.choose("Corner shop")
            model.until { it.look.new == listOf("Tea") && it.section == "Corner shop" }
            model.add()
            model.until { it.finished != null }
            assertThat(vault.note()).isEqualTo("$note\n## Corner shop\n\n- [ ] Tea ➕ $today\n")
        }

    @Test
    fun `a write with no signal says it is kept here`() =
        runTest {
            vault.add(1, note)
            vault.remote.offline = true
            val model = open()
            model.receive(listOf("Eggs"))
            model.until { it.canAdd }
            model.add()
            val said = model.until { it.finished != null }.finished as UiText.Resource
            assertThat(said.id).isEqualTo(R.string.write_queued)
            assertThat(vault.note()).contains("- [ ] Eggs")
        }

    @Test
    fun `a refusal keeps the sheet and its text`() =
        runTest {
            vault.add(1, "```text\n")
            val model = open()
            model.receive(listOf("Eggs"))
            model.until { it.canAdd }
            model.add()
            val state = model.until { it.refused != null }
            assertThat(state.refused).isEqualTo(UiText.Raw("A code block in Shopping.md is not closed"))
            assertThat(state.finished).isNull()
            assertThat(model.text).isEqualTo("Eggs")
            model.edit("Eggs\nMilk")
            assertThat(model.until { it.refused == null }.canAdd).isTrue()
        }

    @Test
    fun `what is shared while the first is written is still to be added`() =
        runTest {
            vault.add(1, note)
            val model = open()
            model.receive(listOf("Eggs"))
            model.until { it.canAdd }
            vault.remote.during = { model.receive(listOf("Milk")) }
            model.add()
            val state = model.until { !it.saving && it.look.new == listOf("Milk") }
            assertThat(state.finished).isNull()
            assertThat(model.text).isEqualTo("Milk")
            assertThat(vault.note()).contains("- [ ] Eggs")
        }

    @Test
    fun `a vault that cannot be written, or names no note, keeps the text and adds nothing`() =
        runTest {
            vault.add(1, note, canWrite = false)
            vault.add(2, null)
            val model = open()
            model.receive(listOf("Eggs"))
            val state = model.until { !it.loading }
            assertThat(state.canWrite).isFalse()
            assertThat(state.canAdd).isFalse()

            vault.repository.setActiveVault(2)
            val none = model.until { it.list == null }
            assertThat(none.canAdd).isFalse()
            model.add()
            assertThat(model.text).isEqualTo("Eggs")
            assertThat(vault.remote.messages).isEmpty()
            vault.repository.setActiveVault(1)
        }

    @Test
    fun `the text, the section and the choice to move are there when the sheet is made again`() =
        runTest {
            vault.add(1, note)
            val saved = SavedStateHandle()
            val first = open(saved)
            first.receive(listOf("Bread"))
            first.edit("Bread\nEggs")
            first.choose("Corner shop")
            first.move(false)

            val again = open(SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
            assertThat(again.text).isEqualTo("Bread\nEggs")
            val state = again.until { it.look.new.isNotEmpty() }
            assertThat(state.section).isEqualTo("Corner shop")
            assertThat(state.move).isFalse()
        }
}

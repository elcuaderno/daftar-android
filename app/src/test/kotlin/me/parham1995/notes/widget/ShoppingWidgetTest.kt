package me.parham1995.notes.widget

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.view.children
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.runComposition
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.assertHasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.assertHasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.assertHasTextEqualTo
import androidx.glance.testing.unit.hasAnyDescendant
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import me.parham1995.notes.R
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.PinnedNotes
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.Shopping
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.feature.shopping.ShoppingVault
import me.parham1995.notes.markdown.ShoppingList
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * The shopping widget: what it lists and under what, what a tap on a row
 * writes, and that a widget already drawn follows its note.
 */
@RunWith(RobolectricTestRunner::class)
class ShoppingWidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 27)
    private val note =
        "## Food\n\n- [ ] Bread ➕ 2026-12-20\n- [x] Milk ✅ 2026-12-27\n- [x] Rice ✅ 2026-12-26\n\n" +
            "## House\n\n- [ ] Lamp\n"

    private fun list(text: String) =
        Shopping(1, "Shopping.md", toBuy = ShoppingList.toBuy(text), bought = ShoppingList.bought(text))

    private fun model(
        text: String,
        writable: Boolean = true,
    ) = ShoppingModel(list(text), today, writable)

    private fun GlanceAppWidgetUnitTest.draw(content: @Composable () -> Unit) {
        setContext(context)
        setAppWidgetSize(DpSize(250.dp, 300.dp))
        provideComposable { GlanceTheme(widgetColors(ThemeChoice.DARK)) { content() } }
    }

    private fun GlanceAppWidgetUnitTest.draw(model: ShoppingModel) = draw { ShoppingContent(model) }

    private fun tick(item: String) = context.getString(R.string.widget_shopping_tick, item)

    private fun untick(item: String) = context.getString(R.string.widget_shopping_untick, item)

    /** What the row reading [item] carries. */
    private fun ShoppingModel.tap(item: String): ActionParameters =
        ToggleBought.parametersOf(checkNotNull(list), groups.flatMap { it.second }.first { it.task.text == item })

    @Test
    fun `the items are under their headings when more than one has any`() =
        runGlanceAppWidgetUnitTest {
            draw(model(note))
            onNode(hasText(context.resources.getQuantityString(R.plurals.shopping_to_buy, 2, 2))).assertExists()
            onNode(hasText("Food")).assertExists()
            onNode(hasText("House")).assertExists()
        }

    @Test
    fun `one heading with items says nothing`() =
        runGlanceAppWidgetUnitTest {
            draw(model("## Food\n\n- [ ] Bread\n\n## House\n\n- [x] Lamp ✅ 2026-12-26\n"))
            onNode(hasText("Bread")).assertExists()
            onNode(hasText("Food")).assertDoesNotExist()
            onNode(hasText("House")).assertDoesNotExist()
        }

    @Test
    fun `the whole row ticks its own item`() =
        runGlanceAppWidgetUnitTest {
            val model = model(note)
            draw(model)
            listOf("Bread", "Lamp").forEach { item ->
                onNode(hasContentDescription(tick(item)))
                    .assert(hasAnyDescendant(hasText(item)))
                    .assertHasRunCallbackClickAction<ToggleBought>(model.tap(item))
            }
        }

    @Test
    fun `what was bought today stays and a tap takes it back, what was bought before is gone`() =
        runGlanceAppWidgetUnitTest {
            val model = model(note)
            draw(model)
            onNode(hasContentDescription(untick("Milk")))
                .assert(hasAnyDescendant(hasText(context.getString(R.string.widget_tracker_done_glyph))))
                .assertHasRunCallbackClickAction<ToggleBought>(model.tap("Milk"))
            onNode(hasText("Rice")).assertDoesNotExist()
        }

    @Test
    fun `the plus opens the sheet and the head the page`() =
        runGlanceAppWidgetUnitTest {
            draw(model(note))
            onNode(hasContentDescription(context.getString(R.string.shopping_add)))
                .assertHasStartActivityClickAction(WidgetIntents.addToBuy(context))
            onAllNodes(hasStartActivityClickAction(checkNotNull(WidgetIntents.openShopping(context))))
                .assertCountEquals(1)
        }

    @Test
    fun `a read-only vault is a list whose rows open the page`() =
        runGlanceAppWidgetUnitTest {
            draw(model(note, writable = false))
            onNode(hasContentDescription(context.getString(R.string.shopping_add))).assertDoesNotExist()
            onNode(hasText(context.getString(R.string.widget_task_box_glyph))).assertDoesNotExist()
            onNode(hasContentDescription(tick("Bread"))).assertDoesNotExist()
            onNode(hasContentDescription(context.getString(R.string.widget_shopping_bought, "Milk"))).assertExists()
            onNode(hasContentDescription(context.getString(R.string.widget_shopping_bought, "Bread")))
                .assertDoesNotExist()
            // The head and the three rows.
            onAllNodes(hasStartActivityClickAction(checkNotNull(WidgetIntents.openShopping(context))))
                .assertCountEquals(4)
        }

    @Test
    fun `a vault with no shopping note says so and offers nothing to add`() =
        runGlanceAppWidgetUnitTest {
            draw(ShoppingModel(today = today))
            onNode(hasText(context.getString(R.string.shopping_none))).assertExists()
            onNode(hasContentDescription(context.getString(R.string.shopping_add))).assertDoesNotExist()
        }

    @Test
    fun `with nothing to buy it says so and can still be added to`() =
        runGlanceAppWidgetUnitTest {
            draw(model("- [x] Rice ✅ 2026-12-26\n"))
            onNode(hasText(context.getString(R.string.shopping_empty))).assertExists()
            onNode(hasContentDescription(context.getString(R.string.shopping_add))).assertExists()
        }

    @Test
    fun `a long list says how many more there are`() =
        runGlanceAppWidgetUnitTest {
            draw(model((1..MOST_ITEMS + 12).joinToString("") { "- [ ] Item $it\n" }))
            onNode(hasContentDescription(tick("Item $MOST_ITEMS"))).assertExists()
            onNode(hasContentDescription(tick("Item ${MOST_ITEMS + 1}"))).assertDoesNotExist()
            onNode(hasText(context.resources.getQuantityString(R.plurals.widget_shopping_more, 12, 12))).assertExists()
        }

    @Test
    fun `a Persian item reads from its own side`() =
        runGlanceAppWidgetUnitTest {
            draw(model("- [ ] نان\n"))
            onNode(hasText("نان")).assertHasTextEqualTo(directed("نان").text)
            assertThat(directed("نان").rtl).isTrue()
        }

    /** What the widget reads, from [vault]. */
    private class Entry(
        private val vault: ShoppingVault,
    ) : WidgetEntryPoint {
        override fun vaultRepository(): VaultRepository = vault.repository

        override fun vaultWriteRepository(): VaultWriteRepository = vault.writes

        override fun lifeRepository(): LifeRepository = vault.life

        override fun workRepository(): WorkRepository = vault.work

        override fun settingsStore(): SettingsStore = vault.settings

        override fun pinnedNotes(): PinnedNotes = error("the shopping widget reads no pins")
    }

    /** What each view of a drawn widget says to a screen reader. */
    private fun View.said(): List<String> =
        listOfNotNull(contentDescription?.toString()) +
            (
                (this as? ViewGroup)
                    ?.children
                    ?.flatMap { it.said() }
                    ?.toList()
                    .orEmpty()
            )

    /** This drawing as the launcher shows it; a list has rows in a widget's own host view alone. */
    private fun RemoteViews.shown(): View {
        val view = apply(context, AppWidgetHostView(context))
        view.measure(
            View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, WIDTH, HEIGHT)
        return view
    }

    private fun ShoppingVault.toggle(parameters: ActionParameters) =
        runBlocking { ToggleBought.toggle(parameters, life, writes, LocalDate.now()) }

    /** In a session of Glance's own, which runs `provideGlance` once and then only draws again. */
    @OptIn(ExperimentalGlanceApi::class)
    @Test
    fun `a widget already drawn follows its ticks, one after another and with no signal`() {
        val vault = ShoppingVault()
        val job = Job()
        try {
            runBlocking { vault.add(1, note) }
            vault.remote.offline = true
            var starts = 0
            val widget =
                object : GlanceAppWidget() {
                    override suspend fun provideGlance(
                        context: Context,
                        id: GlanceId,
                    ) {
                        starts++
                        provideShopping(Entry(vault))
                    }
                }
            val drawn = MutableStateFlow<RemoteViews?>(null)
            CoroutineScope(job + Dispatchers.Default).launch {
                widget.runComposition(context, sizes = listOf(DpSize(WIDTH.dp, HEIGHT.dp))).collect { drawn.value = it }
            }

            fun redrawnWith(vararg rows: String) =
                runBlocking {
                    withTimeout(
                        20_000,
                    ) {
                        drawn.first {
                            it
                                ?.shown()
                                ?.said()
                                .orEmpty()
                                .containsAll(rows.toList())
                        }
                    }
                }

            val first = model(note)
            redrawnWith(tick("Bread"), tick("Lamp"))
            // Both rows as they were drawn first: the second tap does not wait for a new drawing.
            assertThat(vault.toggle(first.tap("Bread"))).isTrue()
            assertThat(vault.toggle(first.tap("Lamp"))).isTrue()
            redrawnWith(untick("Bread"), untick("Lamp"))
            val bread =
                first.groups
                    .first()
                    .second
                    .first()
                    .copy(bought = true)
            assertThat(vault.toggle(ToggleBought.parametersOf(checkNotNull(first.list), bread))).isTrue()
            redrawnWith(tick("Bread"), untick("Lamp"))
            assertThat(starts).isEqualTo(1)
        } finally {
            runBlocking {
                job.cancelAndJoin()
                vault.close()
            }
        }
    }

    @Test
    fun `a tap finds its item after the note grew, and one with nothing to do or to find writes nothing`() {
        val vault = ShoppingVault()
        try {
            runBlocking { vault.add(1, note) }
            val drawn = model(note)
            runBlocking { vault.writes.addToBuy(1, ShoppingVault.NOTE, listOf("Eggs"), "Food") }
            assertThat(vault.toggle(drawn.tap("Lamp"))).isTrue()
            val ticked = runBlocking { vault.note() }
            assertThat(ticked).contains("- [x] Lamp ✅ ${LocalDate.now()}")
            // Tapped again where it now is, before it was drawn again.
            val line = checkNotNull(ticked).lines().indexOfFirst { "Lamp" in it }
            val again =
                ShoppingModel.Item(
                    drawn.list!!
                        .toBuy
                        .last()
                        .copy(line = line),
                    bought = false,
                )
            assertThat(vault.toggle(ToggleBought.parametersOf(drawn.list, again))).isTrue()
            // Rice was bought on another day, and tea is not in the note.
            val rice =
                ShoppingModel.Item(
                    drawn.list.bought
                        .last()
                        .copy(line = 0),
                    bought = true,
                )
            assertThat(vault.toggle(ToggleBought.parametersOf(drawn.list, rice))).isFalse()
            val tea =
                ShoppingModel.Item(
                    drawn.list.toBuy
                        .first()
                        .copy(text = "Tea"),
                    bought = false,
                )
            assertThat(vault.toggle(ToggleBought.parametersOf(drawn.list, tea))).isFalse()
            assertThat(runBlocking { vault.note() }).isEqualTo(ticked)
        } finally {
            runBlocking { vault.close() }
        }
    }

    @Test
    fun `a tap drawn before the vault was changed writes to the vault it was drawn from`() {
        val vault = ShoppingVault()
        try {
            runBlocking {
                vault.add(1, note)
                vault.add(2, note)
                vault.repository.setActiveVault(2)
            }
            assertThat(vault.toggle(model(note).tap("Bread"))).isTrue()
            assertThat(runBlocking { vault.note(1) }).contains("- [x] Bread")
            assertThat(runBlocking { vault.note(2) }).isEqualTo(note)
        } finally {
            runBlocking { vault.close() }
        }
    }

    @Test
    fun `the widgets hear of another vault, and of what the plus depends on`() =
        runTest {
            val vault = ShoppingVault()
            try {
                vault.add(1, note)
                vault.add(2, null)
                vault.add(3, note, canWrite = false)
                val active = MutableStateFlow(1L)
                val seen = Channel<WidgetVault>(Channel.UNLIMITED)
                val reading = launch { WidgetVault.of(active, vault.life, vault.writes).collect { seen.send(it) } }
                assertThat(seen.receive()).isEqualTo(WidgetVault(1, ShoppingVault.NOTE, writable = true))
                active.value = 2
                assertThat(seen.receive()).isEqualTo(WidgetVault(2, null, writable = true))
                active.value = 3
                assertThat(seen.receive()).isEqualTo(WidgetVault(3, ShoppingVault.NOTE, writable = false))
                reading.cancelAndJoin()
            } finally {
                vault.close()
            }
        }

    private companion object {
        const val WIDTH = 250
        const val HEIGHT = 400
    }
}

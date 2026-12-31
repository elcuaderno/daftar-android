package me.parham1995.notes.feature.shopping

import android.app.Application
import android.content.Intent
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.internal.modules.ApplicationContextModule
import dagger.hilt.internal.GeneratedComponentManager
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.DaggerNotesApplication_HiltComponents_SingletonC
import me.parham1995.notes.widget.widgetEntryPoint
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The app's own objects, without what NotesApplication starts at launch and never stops. */
class QuietApplication :
    Application(),
    GeneratedComponentManager<Any> {
    private val component by lazy {
        DaggerNotesApplication_HiltComponents_SingletonC
            .builder()
            .applicationContextModule(ApplicationContextModule(this))
            .build()
    }

    override fun generatedComponent(): Any = component
}

/** The activity a share opens, with no vault connected: a second share, a recreation and the app lock. */
@RunWith(RobolectricTestRunner::class)
@Config(application = QuietApplication::class, qualifiers = "en-w411dp-h891dp")
class ShoppingShareActivityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val settings = app.widgetEntryPoint().settingsStore()

    private fun share(text: String) =
        Intent(app, ShoppingShareActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)

    @After
    fun tearDown() = runBlocking { settings.setAppLock(false) }

    @Before
    fun setUp() = ShoppingShare.offer(app, true)

    @Test
    fun `a second share is added under the first, and a recreation adds neither again`() {
        ActivityScenario.launch<ShoppingShareActivity>(share("- Eggs\n- Milk")).use { scenario ->
            scenario.onActivity {
                assertThat(it.viewModel.text).isEqualTo("Eggs\nMilk")
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, share("Rice"))
                assertThat(it.viewModel.text).isEqualTo("Eggs\nMilk\nRice")
            }
            scenario.recreate()
            scenario.onActivity { assertThat(it.viewModel.text).isEqualTo("Eggs\nMilk\nRice") }
        }
    }

    @Test
    fun `with the app lock on it asks to unlock, and opens no sheet`() {
        runBlocking { settings.setAppLock(true) }
        ActivityScenario.launch<ShoppingShareActivity>(share("Eggs")).use {
            compose.waitUntil(WAIT_MS) { compose.onAllNodesWithText("Unlock").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Eggs").assertDoesNotExist()
            // The sheet would be a window over the activity's.
            assertThat(WindowInspector.getGlobalWindowViews()).hasSize(1)
        }
    }

    private companion object {
        const val WAIT_MS = 10_000L
    }
}

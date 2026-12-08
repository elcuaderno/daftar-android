package me.parham1995.notes.feature.create

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
import me.parham1995.notes.obsidian.Creation
import me.parham1995.notes.obsidian.Period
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

/**
 * The creation menu on Home (`redesign.md` in daftar-linux's `docs/specs/`,
 * section 17.7, test 39): it opens to its four items, New note opens the
 * sheet in the root, and a read-only vault with no today's note has no
 * button at all.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FabMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    private val chosen = mutableListOf<Creation.Item>()

    private fun menu(
        items: List<Creation.Item>,
        theme: ThemeChoice = ThemeChoice.LIGHT,
    ) {
        compose.setContent {
            NotesTheme(theme) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    Surface(Modifier.size(411.dp, 600.dp), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize()) {
                            CreateMenu(
                                items = items,
                                period = Period.DAY,
                                onItem = { chosen += it },
                                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theFabMenuOpensToFourItems() {
        menu(Creation.offered(writable = true, todaysNoteExists = true))

        compose.onNodeWithContentDescription("Create").performClick()
        listOf("Capture", "New task", "New note", "Today's note").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("New note").performClick()

        assertThat(chosen).containsExactly(Creation.Item.NEW_NOTE)
    }

    @Test
    fun newNoteOpensTheSheetInTheRoot() {
        var made: String? = null
        compose.setContent { NewNoteSheetForm(folder = "", template = null, onCreate = { made = it }) }

        compose.onNodeWithTag(NEW_NOTE_SHEET_TAG).assertExists()
        compose.onNodeWithText("Vault").assertExists()
        compose.onNodeWithText("Create").assertExists()
        assertThat(made).isNull()
    }

    @Test
    fun aReadOnlyVaultWithNoTodaysNoteHasNoButton() {
        menu(Creation.offered(writable = false, todaysNoteExists = false))

        compose.onNodeWithTag(CREATE_MENU_TAG).assertDoesNotExist()
        compose.onNodeWithContentDescription("Create").assertDoesNotExist()
    }

    @Test
    fun aReadOnlyVaultOffersOnlyTodaysNote() {
        menu(Creation.offered(writable = false, todaysNoteExists = true))

        compose.onNodeWithContentDescription("Create").performClick()
        compose.onNodeWithText("Today's note").assertExists()
        compose.onNodeWithText("New note").assertDoesNotExist()
    }

    @Test
    fun fabMenuOpenLight() = shot(ThemeChoice.LIGHT, "fab_menu_open_light")

    @Test
    fun fabMenuOpenDark() = shot(ThemeChoice.DARK, "fab_menu_open_dark")

    private fun shot(
        theme: ThemeChoice,
        name: String,
    ) {
        menu(Creation.Item.entries, theme)
        compose.onNodeWithContentDescription("Create").performClick()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage(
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
        /** The renderer's tolerance, for another OS's anti-aliasing. */
        const val MAX_PIXEL_DISTANCE = 0.1f

        /** Long enough for the menu's staggered opening to finish. */
        const val SETTLE_MS = 2_000L
    }
}

package me.parham1995.notes.feature.note

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.ui.icon.LocalLucide
import me.parham1995.notes.ui.icon.LucideSet
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The note's toolbar at the bottom: Outline, Find, the links, Edit and More,
 * each reaching its handler, and none drawn over another.
 * `NoteToolbarScreenshotTest` has its pictures.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class NoteToolbarTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    private var outlines = 0
    private var finds = 0
    private var linkSheets = 0
    private var edits = 0
    private var finding by mutableStateOf(false)

    private fun toolbar(
        links: Int = 3,
        theme: ThemeChoice = ThemeChoice.DARK,
    ) {
        compose.setContent {
            NotesTheme(theme) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    Surface(
                        Modifier.testTag(PAGE).width(411.dp).height(120.dp),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            NoteToolbar(
                                enabled = true,
                                finding = finding,
                                links = links,
                                onOutline = { outlines++ },
                                onFind = {
                                    finds++
                                    finding = !finding
                                },
                                onLinks = { linkSheets++ },
                                onEdit = { edits++ },
                                writes = true,
                            ) { NoteMenu(enabled = true, pinned = false, onShare = {}, onTogglePin = {}) }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `each button reaches its own handler`() {
        toolbar()
        compose.onNodeWithContentDescription("Outline").performClick()
        compose.onNodeWithContentDescription("Find in note").performClick()
        compose.onNodeWithContentDescription("3 links").performClick()
        compose.onNodeWithContentDescription("Edit note").performClick()
        assertThat(listOf(outlines, finds, linkSheets, edits)).containsExactly(1, 1, 1, 1).inOrder()
    }

    @Test
    fun `find turns into close while the find bar is open`() {
        toolbar()
        compose.onNodeWithContentDescription("Find in note").performClick()
        compose.onNodeWithContentDescription("Close").assertExists()
        compose.onNodeWithContentDescription("Find in note").assertDoesNotExist()
    }

    @Test
    fun `a note with no backlinks has no links button`() {
        toolbar(links = 0)
        compose.onNodeWithContentDescription("0 links").assertDoesNotExist()
        compose.onNodeWithContentDescription("Outline").assertExists()
    }

    @Test
    fun `no button is drawn over another`() {
        toolbar()
        val bounds =
            listOf("Outline", "Find in note", "3 links", "Edit note", "More").map {
                compose.onNodeWithContentDescription(it, useUnmergedTree = true).getUnclippedBoundsInRoot()
            }
        bounds.zipWithNext().forEach { (a, b) -> assertThat(a.right).isAtMost(b.left) }
    }

    private companion object {
        const val PAGE = "page"
    }
}

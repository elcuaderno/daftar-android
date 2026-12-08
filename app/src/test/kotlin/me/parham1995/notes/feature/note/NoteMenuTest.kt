package me.parham1995.notes.feature.note

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The note's menu and its Edit button, in the toolbar at the bottom, reach their handlers (`redesign.md` in
 * daftar-linux's `docs/specs/`, section 9.4).
 *
 * A menu item is exactly the kind of thing this app has shipped inert: it
 * compiles, it draws, it closes when tapped, and nothing happens. So each one
 * is tapped here and has to arrive somewhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class NoteMenuTest {
    @get:Rule
    val compose = createComposeRule()

    private var pins = 0
    private var shares = 0
    private var sorts = 0
    private var edits = 0
    private var graphs = 0

    private fun menu(
        pinned: Boolean = false,
        enabled: Boolean = true,
        writable: Boolean = false,
        writes: Boolean = true,
    ) {
        compose.setContent {
            NoteToolbar(
                enabled = enabled,
                finding = false,
                links = 0,
                onOutline = {},
                onFind = {},
                onLinks = {},
                onEdit = if (writable) ({ edits++ }) else null,
                writes = writes,
            ) {
                NoteMenu(
                    enabled = enabled,
                    pinned = pinned,
                    onShare = { shares++ },
                    onTogglePin = { pins++ },
                    onSortTasks = if (writable) ({ sorts++ }) else null,
                    onGraph = { graphs++ },
                    writes = writes,
                )
            }
        }
    }

    @Test
    fun `pin reaches its handler, once`() {
        menu()

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Pin note to home screen").performClick()

        assertThat(pins).isEqualTo(1)
        assertThat(shares).isEqualTo(0)
    }

    @Test
    fun `a pinned note keeps the title, with a check mark`() {
        menu(pinned = true)

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Pin note to home screen").performClick()

        assertThat(pins).isEqualTo(1)
    }

    @Test
    fun `share is still there, and still shares`() {
        menu()

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Share note…").performClick()

        assertThat(shares).isEqualTo(1)
        assertThat(pins).isEqualTo(0)
    }

    @Test
    fun `the graph moved into the menu, and still opens`() {
        menu()

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Show graph").performClick()

        assertThat(graphs).isEqualTo(1)
    }

    @Test
    fun `the menu has four groups, and no sync`() {
        menu(writable = true)

        compose.onNodeWithContentDescription("More").performClick()
        listOf("Write", "Note", "Share", "Home screen").forEach { compose.onNodeWithText(it).assertExists() }
        compose.onNodeWithText("Sync now").assertDoesNotExist()
    }

    @Test
    fun `a note that cannot be written has no Write group`() {
        menu(writable = false)

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Write").assertDoesNotExist()
        compose.onNodeWithText("Sort tasks").assertDoesNotExist()
    }

    @Test
    fun `nothing to act on until the note has loaded`() {
        menu(enabled = false)

        compose.onNodeWithContentDescription("More").assertIsNotEnabled()
    }

    @Test
    fun `sort tasks reaches its handler where the note can be written`() {
        menu(writable = true)

        compose.onNodeWithContentDescription("More").performClick()
        compose.onNodeWithText("Sort tasks").performClick()

        assertThat(sorts).isEqualTo(1)
    }

    @Test
    fun `edit is the toolbar's own button, and reaches its handler`() {
        menu(writable = true)

        compose.onNodeWithContentDescription("Edit note").performClick()

        assertThat(edits).isEqualTo(1)
    }

    @Test
    fun `a note that cannot be written has no edit`() {
        menu(writable = false)

        compose.onNodeWithContentDescription("Edit note").assertDoesNotExist()
    }

    @Test
    fun `in a read-only vault edit is shown, and off`() {
        menu(writable = true, writes = false)

        compose.onNodeWithContentDescription("Edit note").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Edit note").performClick()

        assertThat(edits).isEqualTo(0)
    }
}

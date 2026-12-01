package me.parham1995.notes.ui.render

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.MdBlock
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A long note on the phone: what the reader lays out of it, and how it
 * reuses what scrolled away.
 *
 * Robolectric cannot measure a frame, so this holds the two things that make
 * a long note scroll smoothly on a device: only the blocks in view are laid
 * out, however many there are, and each item says its kind, so the block
 * that scrolls on reuses the slot of one of its own kind. Frame times are a
 * device's to measure (`just baseline-profile`'s run, or Macrobenchmark).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class LongNoteTest {
    @get:Rule
    val compose = createComposeRule()

    /** Some 3,000 blocks: a heading, prose, a list, a table and a callout, over and over. */
    private val blocks =
        MarkdownParser
            .parseNote(
                (1..SECTIONS).joinToString("\n\n") { n ->
                    """
                    ## Section $n

                    A paragraph of plain prose with **bold**, a [[Link $n]] and `code`, long enough to wrap.

                    - first item
                    - [ ] a task 📅 2026-10-0${n % 9 + 1}

                    | a | b |
                    | --- | --- |
                    | $n | ${n * 2} |

                    > [!note] Callout $n
                    > Its body.
                    """.trimIndent()
                },
            ).blocks

    @Test
    fun `only the blocks in view are laid out, at the top and at the end`() {
        assertThat(blocks.size).isAtLeast(SECTIONS * 5)
        val state = LazyListState()
        compose.setContent {
            NotesTheme {
                MarkdownDocument(
                    blocks = blocks,
                    actions = RenderActions(),
                    listState = state,
                    modifier = Modifier.width(411.dp).height(891.dp),
                )
            }
        }
        compose.waitForIdle()
        assertThat(state.layoutInfo.visibleItemsInfo.size).isLessThan(IN_VIEW)

        compose.runOnIdle { runBlocking { state.scrollToItem(blocks.lastIndex) } }
        compose.waitForIdle()
        assertThat(state.layoutInfo.visibleItemsInfo.size).isLessThan(IN_VIEW)
        assertThat(
            state.layoutInfo.visibleItemsInfo
                .last()
                .index,
        ).isEqualTo(blocks.lastIndex)
    }

    @Test
    fun `each block says its kind, so a slot is reused by one of the same kind`() {
        val state = LazyListState()
        compose.setContent {
            NotesTheme {
                MarkdownDocument(
                    blocks = blocks,
                    actions = RenderActions(),
                    listState = state,
                    modifier = Modifier.width(411.dp).height(891.dp),
                )
            }
        }
        compose.waitForIdle()
        val seen = state.layoutInfo.visibleItemsInfo
        assertThat(seen).isNotEmpty()
        seen.forEach { item -> assertThat(item.contentType).isEqualTo(blocks[item.index].javaClass) }
        assertThat(seen.map { it.contentType }.toSet()).contains(MdBlock.Heading::class.java)
    }

    private companion object {
        const val SECTIONS = 600

        /** A phone's height of these blocks is a dozen or two; a few dozen means the list laid out more. */
        const val IN_VIEW = 40
    }
}

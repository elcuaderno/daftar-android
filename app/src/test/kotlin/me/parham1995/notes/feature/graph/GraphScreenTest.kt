package me.parham1995.notes.feature.graph

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.NoteGraph
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What a graph is without its picture: buttons and rows with names.
 *
 * Every fixture here is made up. The repository is public; the vault is not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h891dp")
class GraphScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<Long>()

    private fun show(
        state: GraphUiState,
        asList: Boolean = false,
    ) {
        compose.setContent { Box { Graph(state, asList) { opened += it } } }
    }

    private val ring =
        GraphUiState(
            centre = "Plan",
            nodes =
                listOf(
                    GraphNode(2, "Shop", Edge.OUT),
                    GraphNode(3, "Bank", Edge.IN),
                    GraphNode(4, "Trip", Edge.MUTUAL),
                ),
            loading = false,
        )

    private val network =
        ring.copy(
            reach = GraphReach.Hops(2),
            network =
                network(
                    NoteGraph.of(
                        ids = listOf(1L, 2L, 3L),
                        paths = listOf("A.md", "B.md", "C.md"),
                        links = listOf(1L to 2L, 2L to 3L),
                    ),
                    centre = 0,
                    reach = GraphReach.Hops(2),
                ),
        )

    @Test
    fun `each note of the ring is a button that says its name and the link's direction`() {
        show(ring)

        compose.onNodeWithContentDescription("Bank, links here").assertExists()
        compose.onNodeWithContentDescription("Trip, linked both ways").assertExists()
        compose
            .onNodeWithContentDescription("Shop, linked from here")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertThat(opened).containsExactly(2L)
    }

    @Test
    fun `the buttons of a full ring do not cover each other`() {
        val nodes = List(24) { GraphNode(it.toLong(), "Note $it", Edge.OUT) }
        show(ring.copy(nodes = nodes))

        val boxes =
            nodes.map {
                compose.onNodeWithContentDescription("${it.label}, linked from here").fetchSemanticsNode().boundsInRoot
            }
        boxes.zipWithNext().forEach { (one, next) ->
            // Round buttons: they are apart when their middles are a width apart.
            assertThat((one.center - next.center).getDistance()).isAtLeast(one.width - 2f)
        }
    }

    @Test
    fun `the ring as a list opens the same notes`() {
        show(ring, asList = true)

        compose.onNodeWithContentDescription("Bank, links here").performClick()
        assertThat(opened).containsExactly(3L)
    }

    @Test
    fun `the list says how many notes are not in it after its last row, not over it`() {
        show(ring.copy(nodes = List(40) { GraphNode(it.toLong(), "Note $it", Edge.OUT) }, hidden = 7), asList = true)

        compose.onNodeWithText("7 more not shown").assertDoesNotExist()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(40)
        val said = compose.onNodeWithText("7 more not shown").fetchSemanticsNode().boundsInRoot
        val last = compose.onNodeWithContentDescription("Note 39, linked from here").fetchSemanticsNode().boundsInRoot
        assertThat(said.top).isAtLeast(last.bottom)
    }

    @Test
    fun `a network says how much it holds and zooms by a button`() {
        show(network)

        compose.onNodeWithContentDescription("Graph. Notes: 3. Links: 2.").assertExists()
        compose.onNodeWithContentDescription("Zoom in").performClick()
        compose.onNodeWithContentDescription("Zoom out").performClick()
    }

    @Test
    fun `a network as a list has its notes, the best linked first`() {
        show(network, asList = true)

        val top =
            compose
                .onNodeWithContentDescription("B, 2 links")
                .fetchSemanticsNode()
                .boundsInRoot.top
        val next =
            compose
                .onNodeWithContentDescription("A, 1 link")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertThat(top).isLessThan(next)
        compose.onNodeWithContentDescription("C, 1 link").performClick()
        assertThat(opened).containsExactly(3L)
    }
}

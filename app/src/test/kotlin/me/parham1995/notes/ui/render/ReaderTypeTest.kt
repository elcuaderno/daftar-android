package me.parham1995.notes.ui.render

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.ui.theme.NazTypography
import me.parham1995.notes.ui.theme.NotesTheme
import me.parham1995.notes.ui.theme.ReaderType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The reader's measures (`look.md` in daftar-linux's `docs/specs/`, Text and
 * Headings), as rules and as drawn: a line 1.65 times the text, 2 times in a
 * right-to-left block, the heading scale in em of the body, and the phone's
 * own font scale on top of all of it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private val body = NazTypography.bodyLarge

    @Test
    fun `prose is 1_65 lines and right to left prose 2`() {
        assertThat(ReaderType.prose(body, rtl = false).lineHeight.value).isWithin(0.01f).of(body.fontSize.value * 1.65f)
        assertThat(ReaderType.prose(body, rtl = true).lineHeight.value).isWithin(0.01f).of(body.fontSize.value * 2f)
        assertThat(ReaderType.prose(body, rtl = false).letterSpacing).isEqualTo(0.sp)
    }

    @Test
    fun `the headings follow look_md's scale and weights`() {
        val sizes = (1..6).map { ReaderType.heading(body, it).fontSize.value / body.fontSize.value }
        assertThat(sizes).containsExactly(1.6f, 1.35f, 1.12f, 1f, 1f, 0.875f).inOrder()
        assertThat((1..4).map { ReaderType.heading(body, it).fontWeight }).containsExactly(
            FontWeight(650),
            FontWeight(650),
            FontWeight(650),
            FontWeight(650),
        )
        assertThat(ReaderType.heading(body, 6).fontWeight).isEqualTo(FontWeight.SemiBold)
    }

    @Test
    fun `a one-line paragraph is one prose line tall, and a Persian one a taller line`() {
        val (latin, persian) = heights(1f, "One short line.", "یک خط کوتاه.")
        val size = body.fontSize.value
        assertThat(latin.value).isWithin(1f).of(size * ReaderType.LINE)
        assertThat(persian.value).isWithin(1f).of(size * ReaderType.RTL_LINE)
    }

    @Test
    fun `the phone's font scale reaches the note`() {
        val (larger) = heights(1.3f, "One short line.")
        assertThat(larger.value).isWithin(1f).of(body.fontSize.value * 1.3f * ReaderType.LINE)
    }

    /** How tall each of [texts] is drawn, one block each, at the phone's [fontScale]. */
    private fun heights(
        fontScale: Float,
        vararg texts: String,
    ): List<Dp> {
        val blocks = texts.map { MarkdownParser.parseNote(it).blocks.single() }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                NotesTheme {
                    Column(Modifier.width(360.dp)) {
                        blocks.forEachIndexed { i, block ->
                            MdBlockView(block, RenderActions(), emptySet(), Modifier.testTag("$BLOCK$i"))
                        }
                    }
                }
            }
        }
        return texts.indices.map { i ->
            val bounds = compose.onNodeWithTag("$BLOCK$i").getUnclippedBoundsInRoot()
            bounds.bottom - bounds.top
        }
    }

    private companion object {
        const val BLOCK = "block"
    }
}

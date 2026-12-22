package me.parham1995.notes.ui.render

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.MdBlock
import me.parham1995.notes.ui.theme.NazScheme
import me.parham1995.notes.ui.theme.Vazirmatn
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The tints behind words, taken out of the text and painted with round
 * corners: which there are, and where they lie on a line that wraps or that
 * mixes directions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextMarksTest {
    @get:Rule
    val compose = createComposeRule()

    private fun annotated(
        markdown: String,
        persianFont: Boolean = true,
    ): AnnotatedString {
        val block = MarkdownParser.parseNote(markdown).blocks.single() as MdBlock.Paragraph
        return annotate(block.inlines, NazScheme, InlineActions(), emptySet(), persianFont).first
    }

    private fun AnnotatedString.layout(rtl: Boolean = false): TextLayoutResult {
        var result: TextLayoutResult? = null
        compose.setContent {
            Text(
                this,
                Modifier.width(200.dp),
                style = TextStyle(fontSize = 15.sp, textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr),
                onTextLayout = { result = it },
            )
        }
        compose.waitForIdle()
        return checkNotNull(result)
    }

    @Test
    fun `a highlight, a tag and code are lifted, and no span keeps a background`() {
        val lifted = annotated("A ==marked== word, a #tag and `code`").liftMarks()
        val said = lifted.marks.associate { lifted.text.text.substring(it.start, it.end) to it.corner }
        assertThat(said).containsExactly("marked", 6.dp, "#tag", 6.dp, "code", 5.dp)
        assertThat(
            lifted.text.spanStyles
                .map { it.item.background }
                .toSet(),
        ).containsExactly(Color.Unspecified)
        // What else the spans say stays: code is monospace still.
        assertThat(lifted.text.spanStyles.map { it.item.fontFamily }).contains(FontFamily.Monospace)
    }

    @Test
    fun `a mark that wraps has a box on each line it is on`() {
        val lifted = annotated("Some words, ==a mark long enough to go over the end of the line== here").liftMarks()
        val layout = lifted.text.layout()
        val mark = lifted.marks.single()
        val fragments = layout.fragments(mark.start, mark.end)
        val lines = layout.getLineForOffset(mark.start)..layout.getLineForOffset(mark.end - 1)
        assertThat(fragments.map { it.line }).containsExactlyElementsIn(lines.toList()).inOrder()
        assertThat(fragments.size).isAtLeast(2)
        fragments.forEach { assertThat(it.right).isAtMost(layout.size.width + 1f) }
    }

    @Test
    fun `a mark over two directions covers all of its letters`() {
        val lifted = annotated("یک ==متن و Compose با هم== است").liftMarks()
        val layout = lifted.text.layout(rtl = true)
        val mark = lifted.marks.single()
        val fragments = layout.fragments(mark.start, mark.end)
        for (i in mark.start until mark.end) {
            val box = layout.getBoundingBox(i)
            if (box.width == 0f || lifted.text.text[i] == ' ') continue
            assertThat(fragments.any { it.left <= box.left + 1f && it.right >= box.right - 1f }).isTrue()
        }
    }

    @Test
    fun `only the Persian letters of a text are in Vazirmatn`() {
        val text = annotated("نسخه 3 از Compose و `کد`")
        val runs =
            text.spanStyles.filter { it.item.fontFamily == Vazirmatn }.map { text.text.substring(it.start, it.end) }
        assertThat(runs).containsExactly("نسخه", "از", "و").inOrder()
        assertThat(annotated("نسخه 3", persianFont = false).spanStyles).isEmpty()
    }
}

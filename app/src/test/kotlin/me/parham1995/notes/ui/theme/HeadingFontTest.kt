package me.parham1995.notes.ui.theme

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import me.parham1995.notes.feature.editor.EditorStyler
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Literata as the editor draws it: another face, and no other line. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HeadingFontTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a heading's line is as high as in the text's face`() {
        val note = (1..6).joinToString("\n") { "#".repeat(it) + " Heading" } + "\n"
        val look = NazScheme.editorLook(SIZE)
        val literata = EditorStyler().draw(note, TextRange(note.length), look, true).text
        val plain =
            literata.mapAnnotations { range ->
                val style = range.item as? SpanStyle
                if (style ==
                    null
                ) {
                    range
                } else {
                    AnnotatedString.Range(style.copy(fontFamily = null), range.start, range.end)
                }
            }
        val drawn = arrayOfNulls<TextLayoutResult>(2)
        compose.setContent {
            listOf(literata, plain).forEachIndexed { i, text ->
                Text(text, style = TextStyle(fontSize = SIZE.sp), onTextLayout = { drawn[i] = it })
            }
        }
        compose.waitForIdle()
        val (serif, sans) = drawn.map { checkNotNull(it) }
        for (line in 0 until 6) {
            val heights = listOf(serif, sans).map { it.getLineBottom(line) - it.getLineTop(line) }
            assertWithMessage("level ${line + 1}").that(heights[0]).isWithin(1f).of(heights[1])
        }
        // It is Literata that was drawn, not the face it falls back to.
        assertThat(serif.getLineRight(0)).isNotWithin(1f).of(sans.getLineRight(0))
    }

    private companion object {
        const val SIZE = 15f
    }
}

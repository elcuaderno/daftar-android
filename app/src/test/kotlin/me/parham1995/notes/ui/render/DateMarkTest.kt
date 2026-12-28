package me.parham1995.notes.ui.render

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.MdBlock
import me.parham1995.notes.markdown.MdInline
import me.parham1995.notes.ui.theme.DaylightScheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A marked day in the reading view (`dates-ahead.md`, section 3): a mark in the line, and none of its words. */
@RunWith(RobolectricTestRunner::class)
class DateMarkTest {
    @Test
    fun `a field is placed beside a formula, and not drawn as text`() {
        val inlines =
            MarkdownParser
                .parseNote("Card \$x\$ [expires:: 2030-02-10 Residence card] here")
                .blocks
                .filterIsInstance<MdBlock.Paragraph>()
                .single()
                .inlines
        val (text, placed) = annotate(inlines, DaylightScheme, InlineActions(), emptySet())
        assertThat(
            placed.map { it::class },
        ).containsExactly(MdInline.InlineMath::class, MdInline.DateMark::class).inOrder()
        assertThat(text.text).startsWith("Card ")
        assertThat(text.text).endsWith(" here")
        assertThat(text.text).doesNotContain("Residence")
        assertThat(text.text).doesNotContain("2030")
    }
}

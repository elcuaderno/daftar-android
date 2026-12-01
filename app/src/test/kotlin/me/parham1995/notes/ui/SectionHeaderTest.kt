package me.parham1995.notes.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.AnnotatedString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A work page's section header is one heading to a screen reader, said with
 * its count; the pages drew a heading with no words and two loose texts.
 */
@RunWith(RobolectricTestRunner::class)
class SectionHeaderTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the title and the count are one heading`() {
        compose.setContent { SectionHeader("Do today", count = 4) }
        compose
            .onNodeWithText("Do today", substring = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.Text,
                    listOf(AnnotatedString("Do today"), AnnotatedString("4")),
                ),
            )
    }
}

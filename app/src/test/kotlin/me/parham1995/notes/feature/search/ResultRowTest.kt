package me.parham1995.notes.feature.search

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.ui.theme.NazScheme
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A deprecated concept's row was drawn at half strength, which no one could read, and said nothing. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h891dp")
class ResultRowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a deprecated concept is quieter in a colour that reads, and named so`() {
        var ink = Color.Unspecified
        compose.setContent {
            NotesTheme {
                ResultRow(icon = null, onClick = {}, dimmed = true) {
                    ink = LocalContentColor.current
                    Text("Old plan")
                }
            }
        }

        compose.onNodeWithTag(DIMMED_ROW).assertExists()
        compose.onNodeWithText("Deprecated", substring = true).assertExists()
        assertThat(ink).isEqualTo(NazScheme.onSurfaceVariant)
    }
}

package me.parham1995.notes.feature.sync

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The About card says what the three Daftar apps say, and every link goes
 * where its words promise.
 *
 * A link is a button with a URL behind it, so the wrong URL compiles, renders
 * and takes the person somewhere else: the website used to be the repository.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class AboutCardTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the card shows the shared words`() {
        compose.setContent { AboutCard(open = {}) }

        // The app's name, which the debug build calls "Daftar Debug".
        val name = ApplicationProvider.getApplicationContext<Context>().getString(R.string.app_name)
        assertThat(name).startsWith("Daftar")

        listOf(
            name,
            "A Markdown vault in Git, native everywhere.",
            "By El Cuaderno",
            "Developer",
            "Parham Alvani",
            "© 2026 El Cuaderno",
            "License",
            "GPL-3.0",
            "Credits",
            "Literata",
            "Vazirmatn",
        ).forEach { compose.onNodeWithText(it).assertExists() }
        // Both fonts have the one licence.
        compose.onAllNodesWithText("OFL 1.1").assertCountEquals(2)
    }

    @Test
    fun `every link opens its own page`() {
        val opened = mutableListOf<String>()
        compose.setContent { AboutCard(open = { opened += it }) }

        listOf(
            "Website" to "https://elcuaderno.github.io",
            "Source code" to "https://github.com/elcuaderno/daftar-android",
            "Report an issue" to "https://github.com/elcuaderno/daftar-android/issues/new/choose",
            "El Cuaderno on GitHub" to "https://github.com/elcuaderno",
            "GPL-3.0" to "https://github.com/elcuaderno/daftar-android/blob/main/LICENSE",
        ).forEach { (label, url) ->
            opened.clear()
            compose.onNodeWithText(label).performClick()
            assertThat(opened).containsExactly(url)
        }
    }
}

package me.parham1995.notes.feature.welcome

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The first screen, while there is no vault: the demo, or a vault of one's own. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WelcomeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val chosen = mutableListOf<String>()

    private fun show(theme: ThemeChoice = ThemeChoice.LIGHT) =
        compose.setContent {
            NotesTheme(theme) { WelcomeScreen(onDemo = { chosen += "demo" }, onConnect = { chosen += "own" }) }
        }

    @Test
    fun eachButtonDoesWhatItSays() {
        show()
        compose.onNodeWithText("See a demo").performClick()
        compose.onNodeWithText("Connect your own vault").performClick()

        assertThat(chosen).containsExactly("demo", "own").inOrder()
    }

    /** Neither is shown before the vaults are read, and the last vault's removal brings the welcome back. */
    @Test
    fun theWelcomeStandsInPlaceOfTheApp() {
        var welcome by mutableStateOf<Boolean?>(null)
        compose.setContent {
            NotesTheme(ThemeChoice.LIGHT) {
                WelcomeOrApp(welcome, onDemo = {}, onConnect = {}) { Text("the app") }
            }
        }
        compose.onNodeWithText("the app").assertDoesNotExist()
        compose.onNodeWithText("See a demo").assertDoesNotExist()

        welcome = true
        compose.onNodeWithText("See a demo").assertExists()
        compose.onNodeWithText("the app").assertDoesNotExist()

        welcome = false
        compose.onNodeWithText("the app").assertExists()
        compose.onNodeWithText("See a demo").assertDoesNotExist()

        welcome = true
        compose.onNodeWithText("See a demo").assertExists()
    }

    /** A short window with the largest text: both choices can still be reached. */
    @Test
    @Config(qualifiers = "w320dp-h400dp", fontScale = 2f)
    fun aSmallScreenScrollsToBoth() {
        show()
        compose.onNodeWithText("Connect your own vault").performScrollTo().performClick()

        assertThat(chosen).containsExactly("own")
    }

    @Test
    fun light() = capture(ThemeChoice.LIGHT, "welcome_light.png")

    @Test
    fun dark() = capture(ThemeChoice.DARK, "welcome_dark.png")

    @Test
    @Config(qualifiers = "fa-w411dp-h891dp")
    fun persian() = capture(ThemeChoice.LIGHT, "welcome_fa.png")

    private fun capture(
        theme: ThemeChoice,
        name: String,
    ) {
        show(theme)
        compose.onRoot().captureRoboImage(
            filePath = File(roborazziSystemPropertyOutputDirectory(), name).path,
            roborazziOptions =
                RoborazziOptions(
                    compareOptions =
                        RoborazziOptions.CompareOptions(
                            changeThreshold = 0f,
                            imageComparator = SimpleImageComparator(maxDistance = MAX_PIXEL_DISTANCE),
                        ),
                ),
        )
    }

    private companion object {
        const val MAX_PIXEL_DISTANCE = 0.1f
    }
}

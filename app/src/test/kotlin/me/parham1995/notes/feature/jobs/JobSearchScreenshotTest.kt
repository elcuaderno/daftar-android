package me.parham1995.notes.feature.jobs

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.ui.icon.LocalLucide
import me.parham1995.notes.ui.icon.LucideSet
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The Job Search list as it is drawn, compared with what it drew last time:
 * the sections and their counts, the stage chips' colours, an event today,
 * one that has passed in red, the quiet mark, and the closed row unfolded.
 * Made-up companies, on one fixed morning.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class JobSearchScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    @Test
    fun `the job search, light`() = list(ThemeChoice.LIGHT, "job_search_light")

    @Test
    fun `the job search, dark`() = list(ThemeChoice.DARK, "job_search_dark")

    private fun list(
        theme: ThemeChoice,
        name: String,
    ) {
        compose.setContent {
            NotesTheme(theme) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    Surface(
                        Modifier.testTag(PAGE).width(411.dp).height(760.dp),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        JobStageList(
                            stages = JobSearchFixture.stages,
                            unfolded = true,
                            now = JobSearchFixture.now,
                            canWrite = true,
                            onOpen = {},
                            onMove = { _, _ -> },
                            onUnfold = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(PAGE).captureRoboImage(
            filePath = File(roborazziSystemPropertyOutputDirectory(), "$name.png").path,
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
        const val PAGE = "jobs"

        /** The renderer's tolerance, for the same reason: another OS's anti-aliasing. */
        const val MAX_PIXEL_DISTANCE = 0.1f
    }
}

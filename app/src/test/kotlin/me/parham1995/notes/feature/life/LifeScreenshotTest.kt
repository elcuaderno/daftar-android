package me.parham1995.notes.feature.life

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory
import kotlinx.coroutines.runBlocking
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.feature.dates.DatesAheadPage
import me.parham1995.notes.feature.dates.SoonLine
import me.parham1995.notes.feature.review.GuidedReviewPage
import me.parham1995.notes.feature.review.ReviewAnswers
import me.parham1995.notes.feature.review.ReviewUiState
import me.parham1995.notes.feature.shopping.ShoppingPage
import me.parham1995.notes.feature.shopping.ShoppingShareForm
import me.parham1995.notes.feature.trackers.TrackersCard
import me.parham1995.notes.feature.trackers.TrackersPage
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.MdBlock
import me.parham1995.notes.ui.icon.LocalLucide
import me.parham1995.notes.ui.icon.LucideSet
import me.parham1995.notes.ui.render.RichText
import me.parham1995.notes.ui.theme.NotesTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The guided review, the trackers, Dates Ahead and the shopping list as
 * drawn, in both themes, and those with the most in a line in Persian too.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h1700dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LifeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val lucide by lazy {
        runBlocking { LucideSet.load(ApplicationProvider.getApplicationContext()) }
    }

    @Test
    fun `a late task, dark`() = review(ThemeChoice.DARK, "review_late_dark", LifeFixture.review())

    @Test
    fun `a repeating late task, light`() = review(ThemeChoice.LIGHT, "review_late_light", LifeFixture.review(line = 2))

    @Test
    @Config(qualifiers = "fa-ldrtl-w411dp-h891dp")
    fun `a late task, in Persian`() = review(ThemeChoice.DARK, "review_late_fa", LifeFixture.review(line = 3))

    @Test
    fun `the week ahead, dark`() = review(ThemeChoice.DARK, "review_week_dark", LifeFixture.week())

    @Test
    fun `the week ahead, light`() = review(ThemeChoice.LIGHT, "review_week_light", LifeFixture.week())

    @Test
    fun `the trackers page, dark`() = trackers(ThemeChoice.DARK, "trackers_dark")

    @Test
    fun `the trackers page, light`() = trackers(ThemeChoice.LIGHT, "trackers_light")

    @Test
    @Config(qualifiers = "fa-ldrtl-w411dp-h1700dp")
    fun `the trackers page, in Persian`() = trackers(ThemeChoice.DARK, "trackers_fa")

    @Test
    fun `the trackers card, dark`() = card(ThemeChoice.DARK, "trackers_card_dark", logged = false)

    @Test
    fun `the trackers card with the day logged, light`() = card(ThemeChoice.LIGHT, "trackers_card_light", logged = true)

    @Test
    fun `dates ahead, dark`() = dates(ThemeChoice.DARK, "dates_ahead_dark")

    @Test
    fun `dates ahead, light`() = dates(ThemeChoice.LIGHT, "dates_ahead_light")

    @Test
    fun `the shopping list, dark`() = shopping(ThemeChoice.DARK, "shopping_dark")

    @Test
    fun `the shopping list, light`() = shopping(ThemeChoice.LIGHT, "shopping_light")

    @Test
    @Config(qualifiers = "fa-ldrtl-w411dp-h891dp")
    fun `the shopping list, in Persian`() = shopping(ThemeChoice.DARK, "shopping_fa")

    @Test
    fun `a list shared to the shopping list, dark`() = share(ThemeChoice.DARK, "shopping_share_dark")

    @Test
    fun `a list shared to the shopping list, light`() = share(ThemeChoice.LIGHT, "shopping_share_light")

    @Test
    @Config(qualifiers = "fa-ldrtl-w411dp-h891dp")
    fun `a list shared to the shopping list, in Persian`() = share(ThemeChoice.DARK, "shopping_share_fa")

    @Test
    fun `a marked day in a note, light`() {
        val inlines =
            MarkdownParser
                .parseNote("**Expires:** 10 February 2030 [expires:: 2030-02-10 Residence card] at the town hall")
                .blocks
                .filterIsInstance<MdBlock.Paragraph>()
                .single()
                .inlines
        page(ThemeChoice.LIGHT, height = 80.dp) { Box(Modifier.padding(16.dp)) { RichText(inlines) } }
        capture("date_mark_light")
    }

    private fun review(
        theme: ThemeChoice,
        name: String,
        state: ReviewUiState,
    ) {
        page(theme) {
            GuidedReviewPage(
                state = state,
                today = LifeFixture.today,
                onClose = {},
                onWeek = {},
                onFinish = {},
                onOpen = {},
                answers = ReviewAnswers({}, { _, _ -> }, {}, {}, {}, {}),
                onStar = {},
            )
        }
        capture(name)
    }

    private fun trackers(
        theme: ThemeChoice,
        name: String,
    ) {
        page(theme, height = 1700.dp) { TrackersPage(LifeFixture.trackers(), { _, _, _ -> }, {}) }
        capture(name)
    }

    private fun card(
        theme: ThemeChoice,
        name: String,
        logged: Boolean,
    ) {
        page(theme, height = 400.dp) {
            Box(Modifier.padding(16.dp)) { TrackersCard(LifeFixture.trackers(logged), {}, { _, _ -> }) }
        }
        capture(name)
    }

    private fun dates(
        theme: ThemeChoice,
        name: String,
    ) {
        val state = LifeFixture.dates()
        page(theme) {
            Column {
                // Today's line for the nearest, over the page it opens.
                SoonLine(state.dates.ahead.first { it.years == null }, state.today) {}
                DatesAheadPage(state, {})
            }
        }
        capture(name)
    }

    private fun shopping(
        theme: ThemeChoice,
        name: String,
    ) {
        page(theme) { ShoppingPage(LifeFixture.shopping(), {}, {}) }
        capture(name)
    }

    /** The sheet's form, as wide as its dialog leaves it. */
    private fun share(
        theme: ThemeChoice,
        name: String,
    ) {
        page(theme, height = 480.dp) {
            ShoppingShareForm(LifeFixture.share(), LifeFixture.SHARED, {}, {}, {}, Modifier.padding(24.dp))
        }
        capture(name)
    }

    private fun page(
        theme: ThemeChoice,
        height: Dp = 760.dp,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            NotesTheme(theme) {
                CompositionLocalProvider(LocalLucide provides lucide) {
                    Surface(
                        Modifier.testTag(PAGE).width(411.dp).height(height),
                        color = MaterialTheme.colorScheme.background,
                    ) { content() }
                }
            }
        }
    }

    private fun capture(name: String) {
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
        const val PAGE = "page"

        /** The renderer's tolerance, for another OS's anti-aliasing. */
        const val MAX_PIXEL_DISTANCE = 0.1f
    }
}

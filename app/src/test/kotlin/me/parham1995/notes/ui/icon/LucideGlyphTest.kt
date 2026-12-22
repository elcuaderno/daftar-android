package me.parham1995.notes.ui.icon

import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A back arrow points to where the page came from, which in Persian is the right. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp")
class LucideGlyphTest {
    @get:Rule
    val compose = createComposeRule()

    private fun draw(
        direction: LayoutDirection,
        autoMirror: Boolean,
    ) {
        compose.setContent {
            ProvideLucide {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    LucideGlyph(
                        "chevron-right",
                        size = 48.dp,
                        tint = Color.Red,
                        contentDescription = "arrow",
                        autoMirror = autoMirror,
                    )
                }
            }
        }
    }

    /** Where the point of the chevron is, in the row half way down: over 0.5 is to the right. */
    private fun point(): Float {
        compose.waitUntil(WAIT) { drawn().any() }
        return drawn().average().toFloat()
    }

    private fun drawn(): List<Float> {
        val bitmap =
            compose
                .onNodeWithContentDescription("arrow")
                .captureToImage()
                .asAndroidBitmap()
                .copy(Bitmap.Config.ARGB_8888, false)
        val y = bitmap.height / 2
        return (0 until bitmap.width)
            .filter {
                Color(
                    bitmap.getPixel(it, y),
                ).run { alpha > HALF && green < HALF }
            }.map {
                it / bitmap.width.toFloat()
            }
    }

    @Test
    fun `an arrow along the reading direction turns in a right-to-left layout`() {
        draw(LayoutDirection.Rtl, autoMirror = true)
        assertThat(point()).isLessThan(HALF)
    }

    @Test
    fun `and not in a left-to-right one`() {
        draw(LayoutDirection.Ltr, autoMirror = true)
        assertThat(point()).isGreaterThan(HALF)
    }

    @Test
    fun `an icon is never turned unasked`() {
        draw(LayoutDirection.Rtl, autoMirror = false)
        assertThat(point()).isGreaterThan(HALF)
    }

    private companion object {
        const val HALF = 0.5f
        const val WAIT = 5_000L
    }
}

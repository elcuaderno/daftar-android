package me.parham1995.notes.feature.note

import android.content.Intent
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A link in a shared note is someone else's words, and may name any app on the phone. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h891dp")
class ExternalLinkTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the addresses a note is expected to hold open at once, in an app that takes links`() {
        listOf(
            "https://example.com",
            "HTTP://example.com",
            "//example.com/a",
            "mailto:someone@example.com",
            "tel:+34000000000",
            "geo:41.4,2.2",
            "obsidian://open?file=Plan",
            "daftar://open?file=Plan",
        ).forEach { url ->
            assertThat(ExternalLink.opensAtOnce(url)).isTrue()
            val intent = ExternalLink.intent(url)
            assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
            assertThat(intent.dataString).isEqualTo(url)
            assertThat(intent.categories).containsExactly(Intent.CATEGORY_BROWSABLE)
        }
    }

    @Test
    fun `any other scheme waits for a yes, and then needs no declaration`() {
        listOf(
            "someapp://action",
            "intent://x#Intent;scheme=y;end",
            "file:///sdcard/a",
            "content://a/b",
        ).forEach { url ->
            assertThat(ExternalLink.opensAtOnce(url)).isFalse()
            assertThat(ExternalLink.intent(url).categories).isNull()
        }
    }

    @Test
    fun `the question shows where the link really goes`() {
        var opened = 0
        var dismissed = 0
        compose.setContent { LeaveDialog("someapp://action?x=1", onOpen = { opened++ }, onDismiss = { dismissed++ }) }

        compose.onNodeWithText("someapp://action?x=1").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertThat(opened to dismissed).isEqualTo(0 to 1)
        compose.onNodeWithText("Open in another app").performClick()
        assertThat(opened).isEqualTo(1)
    }
}

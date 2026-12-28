package me.parham1995.notes.feature.shopping

import android.content.Context
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.navigation.LaunchRequest
import me.parham1995.notes.navigation.launchRequest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The launcher's shortcut to the shopping list, there only while the vault names its note. */
@RunWith(RobolectricTestRunner::class)
class ShoppingShortcutTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `it opens the list, and goes with the setting`() {
        ShoppingShortcut.offer(context, true)
        val shortcut = ShortcutManagerCompat.getDynamicShortcuts(context).single { it.id == ShoppingShortcut.ID }
        assertThat(
            launchRequest(shortcut.intent, restoring = false),
        ).isEqualTo(LaunchRequest(screen = "place:shopping"))

        ShoppingShortcut.offer(context, false)
        assertThat(ShortcutManagerCompat.getDynamicShortcuts(context).map { it.id }).doesNotContain(ShoppingShortcut.ID)
    }
}

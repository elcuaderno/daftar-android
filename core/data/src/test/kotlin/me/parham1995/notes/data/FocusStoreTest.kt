package me.parham1995.notes.data

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * `redesign.md` in daftar-linux's `docs/specs/`, section 17.1, test 8 on
 * Android: one focus for the app, kept per vault id on the device, which a
 * store made again (the view model made again, the process killed) reads
 * back. It is never written to the vault.
 */
@RunWith(RobolectricTestRunner::class)
class FocusStoreTest {
    @Test
    fun theFocusIsKeptPerWindow() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            SettingsStore(context).setFocus(1, "hatchup")
            SettingsStore(context).setFocus(2, "none")
            val again = SettingsStore(context)
            assertThat(again.focus(1).first()).isEqualTo("hatchup")
            assertThat(again.focus(2).first()).isEqualTo("none")
            assertThat(again.focus(3).first()).isNull()
            again.setFocus(1, null)
            assertThat(again.focus(1).first()).isNull()
        }
}

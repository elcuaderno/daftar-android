package me.parham1995.notes.ui.lock

import android.view.View
import android.view.inspector.WindowInspector
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A sheet, a dialog and a menu are windows above the activity's own, so a lock
 * drawn in the activity did not cover them: what was open in one could be read
 * and used with the app locked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h891dp")
class BehindLockTest {
    @get:Rule
    val compose = createComposeRule()

    private var locked by mutableStateOf(false)
    private var dialog by mutableStateOf(false)
    private var composed = 0

    private fun show() {
        compose.setContent {
            BehindLock(locked = locked, lock = { Text("Locked") }) {
                // Kept only as long as the content stays composed.
                val visit by remember { mutableIntStateOf(++composed) }
                Text("The page, visit $visit")
                if (dialog) {
                    Dialog(onDismissRequest = {}) {
                        Column {
                            Text("Half typed")
                            Popup { Text("A menu of it") }
                        }
                    }
                }
            }
        }
    }

    /** The windows over the first, which is the activity's. */
    private fun over(): List<Int> {
        compose.waitForIdle()
        return compose.runOnIdle { WindowInspector.getGlobalWindowViews().drop(1).map { it.visibility } }
    }

    @Test
    fun `a dialog and its menu are out of sight while locked, and are back as they were`() {
        dialog = true
        show()
        assertThat(over()).containsExactly(View.VISIBLE, View.VISIBLE)

        locked = true
        assertThat(over()).containsExactly(View.GONE, View.GONE)
        compose.onNodeWithText("Locked").assertExists()

        locked = false
        assertThat(over()).containsExactly(View.VISIBLE, View.VISIBLE)
        compose.onNodeWithText("Half typed").assertExists()
        assertThat(composed).isEqualTo(1)
    }

    @Test
    fun `the page under the lock is not read out`() {
        show()
        compose.onNodeWithText("The page, visit 1").assertExists()

        locked = true
        compose.onNodeWithText("The page, visit 1").assertDoesNotExist()

        locked = false
        compose.onNodeWithText("The page, visit 1").assertExists()
    }

    @Test
    fun `an app that starts locked opens nothing until it is unlocked`() {
        locked = true
        dialog = true
        show()
        assertThat(over()).isEmpty()
        assertThat(composed).isEqualTo(0)

        locked = false
        assertThat(over()).containsExactly(View.VISIBLE, View.VISIBLE)
    }
}

package me.parham1995.notes.ui.lock

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import me.parham1995.notes.data.AppLock
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The lock as both of the app's activities that show something of a vault put it over what they draw. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w411dp-h891dp")
class AppLockedTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var now = 0L
    private val lock = AppLock { now }

    private fun show(on: Boolean) =
        compose.setContent {
            AppLocked(activity = compose.activity, on = on, appLock = lock, onLeave = {}) { Text("Bread") }
        }

    @Test
    fun `nothing is shown until it is unlocked, and again once it was away too long`() {
        show(on = true)
        compose.onNodeWithText("Unlock").assertExists()
        compose.onNodeWithText("Bread").assertDoesNotExist()

        lock.unlock()
        compose.onNodeWithText("Bread").assertExists()
        compose.onNodeWithText("Unlock").assertDoesNotExist()

        lock.hidden()
        now = AppLock.GRACE_MS + 1
        lock.shown()
        compose.onNodeWithText("Unlock").assertExists()
        compose.onNodeWithText("Bread").assertDoesNotExist()
    }

    @Test
    fun `with the lock off there is none`() {
        show(on = false)
        compose.onNodeWithText("Bread").assertExists()
        compose.onNodeWithText("Unlock").assertDoesNotExist()
    }
}

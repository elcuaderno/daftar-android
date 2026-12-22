package me.parham1995.notes.ui.lock

import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.view.isVisible

/**
 * The app, with [lock] over it while [locked].
 *
 * [content] stays composed under the lock, so unlocking returns to the same
 * page, sheet and half-typed line. A sheet, a dialog or a menu is a window of
 * its own above the activity's, which nothing drawn here can cover, so those
 * windows are hidden instead. The page itself is out of reach of a keyboard
 * and a screen reader too.
 *
 * An app that starts locked does not compose [content] until it is unlocked:
 * a sheet restored a moment later would open over the lock.
 */
@Composable
fun BehindLock(
    locked: Boolean,
    lock: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    var opened by remember { mutableStateOf(!locked) }
    if (!locked && !opened) opened = true
    Box(Modifier.fillMaxSize().then(if (locked) Covered else Modifier)) {
        if (opened) content()
    }
    if (locked) {
        HideOtherWindows()
        lock()
    }
}

/** What is under the lock: no way in for the focus, and nothing to read out. */
private val Covered =
    Modifier
        .clearAndSetSemantics {}
        .focusProperties { onEnter = { cancelFocusChange() } }
        .focusGroup()

/** Hides every window this activity has opened over its own for as long as it is composed. */
@Composable
private fun HideOtherWindows() {
    val view = LocalView.current
    val focus = LocalFocusManager.current
    DisposableEffect(view) {
        focus.clearFocus(force = true)
        val hidden = mutableListOf<View>()

        fun hide() {
            val open = windowsOver(view.rootView).filter { it.isVisible }
            open.forEach { it.isVisible = false }
            hidden += open
        }
        hide()
        // A window that opens later -- what a slow read ends in -- takes the focus.
        val observer = ViewTreeObserver.OnWindowFocusChangeListener { hide() }
        view.viewTreeObserver.addOnWindowFocusChangeListener(observer)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(observer)
            hidden.forEach { it.isVisible = true }
        }
    }
}

/**
 * The windows opened from the one [root] fills: its dialogs, which carry the
 * activity's token as it does, and the popups of any of them, which carry
 * their parent's. Another activity's, such as the capture sheet's, are not
 * among them.
 */
private fun windowsOver(root: View): List<View> {
    val tokens = mutableSetOf(root.token(), root.windowToken)
    // In the order they were opened, so a parent comes before its popups.
    return WindowInspector.getGlobalWindowViews().filter { window ->
        val over = window !== root && window.token() in tokens
        if (over) tokens += window.windowToken
        over
    }
}

private fun View.token() = (layoutParams as? WindowManager.LayoutParams)?.token

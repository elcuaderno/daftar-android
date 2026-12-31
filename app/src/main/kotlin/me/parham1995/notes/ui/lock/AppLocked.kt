package me.parham1995.notes.ui.lock

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.data.AppLock

/**
 * What [activity] shows, behind Daftar's lock while the lock is [on] and
 * [appLock] is closed. The activity tells [appLock] when it is shown and
 * hidden, or the lock never closes again. [onLeave] is back on the lock.
 */
@Composable
fun AppLocked(
    activity: Activity,
    on: Boolean,
    appLock: AppLock,
    onLeave: () -> Unit,
    content: @Composable () -> Unit,
) {
    val unlocked by appLock.unlocked.collectAsStateWithLifecycle()
    HideFromRecents(activity, hidden = on)
    BehindLock(
        locked = on && !unlocked,
        lock = {
            val title = stringResource(R.string.lock_prompt_title)
            LockScreen(onUnlock = { Unlocker.ask(activity, title, appLock::unlock) }, onLeave = onLeave)
        },
        content = content,
    )
}

/**
 * A locked app is not locked if the recent apps list shows the note it
 * was left on. Android 13 can leave the thumbnail out; before that the
 * only way is to forbid screenshots of the window altogether.
 */
@Composable
private fun HideFromRecents(
    activity: Activity,
    hidden: Boolean,
) {
    LaunchedEffect(hidden) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.setRecentsScreenshotEnabled(!hidden)
        } else if (hidden) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

package me.parham1995.notes.reminder

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import me.parham1995.notes.R
import me.parham1995.notes.data.ignoringFailure

/**
 * Whether a reminder may ring at the minute it was set for.
 *
 * From Android 12 an exact alarm needs the "Alarms & reminders" access,
 * `SCHEDULE_EXACT_ALARM`. The person grants it, and may take it back.
 * `USE_EXACT_ALARM` is granted on install, but Google Play allows it only for
 * an alarm clock or a calendar, and Daftar is neither, so it is not declared.
 * Without the access a reminder is still set, inexact, and Android may ring it
 * up to an hour late.
 */
object ExactAlarms {
    /**
     * Sent when the person grants the access, and never when they take it
     * back: taking it back stops the app, and every exact alarm goes with it.
     * The literal of `AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`,
     * which is Android 12's, so lint would refuse the constant inlined on 10.
     */
    const val ACTION_STATE_CHANGED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true

    /** Whether the phone has the access to ask for at all: Android 12 and later. */
    val askable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** This app's page of the "Alarms & reminders" access; null before Android 12, which has none. */
    fun settings(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
        } else {
            null
        }

    fun open(context: Context) {
        val intent = settings(context) ?: return
        // A phone whose settings app lacks the page: nothing better to open.
        ignoringFailure { context.startActivity(intent) }
    }
}

/**
 * What a screen says when a reminder was set: [said] as a toast, or, when
 * exact alarms are off, that it may ring late, on [snackbar] with a button to
 * the setting.
 */
@Composable
fun rememberReminderSaid(snackbar: SnackbarHostState): (at: String) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheduled = stringResource(R.string.reminder_scheduled)
    val late = stringResource(R.string.reminder_scheduled_late)
    val allow = stringResource(R.string.reminder_exact_allow)
    return remember(context, scope, snackbar, scheduled, late, allow) {
        { at ->
            if (ExactAlarms.allowed(context)) {
                Toast.makeText(context, scheduled.format(at), Toast.LENGTH_LONG).show()
            } else {
                scope.launch {
                    val answer =
                        snackbar.showSnackbar(
                            message = late.format(at),
                            actionLabel = allow,
                            withDismissAction = true,
                            duration = SnackbarDuration.Long,
                        )
                    if (answer == SnackbarResult.ActionPerformed) ExactAlarms.open(context)
                }
            }
        }
    }
}

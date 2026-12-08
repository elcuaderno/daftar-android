package me.parham1995.notes.reminder

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.R
import me.parham1995.notes.data.TaskReminder
import me.parham1995.notes.data.TaskReminders
import me.parham1995.notes.feature.sync.ExactAlarmsRow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

/**
 * Exact alarms are an access the person grants, not a permission held from
 * install: a reminder without it is set inexact, the way to grant it opens
 * this app's own page, and the grant sets every reminder again.
 */
@RunWith(RobolectricTestRunner::class)
class ExactAlarmsTest {
    @get:Rule val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun reminder() =
        TaskReminder(
            id = 0,
            vaultId = 1,
            path = "Tasks/Personal.md",
            noteTitle = "Personal",
            text = "Call the lawyer",
            line = 3,
            at = System.currentTimeMillis() + 60 * 60_000L,
        )

    @Test
    fun allowedFollowsTheAccess() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        assertThat(ExactAlarms.allowed(context)).isTrue()
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        assertThat(ExactAlarms.allowed(context)).isFalse()
    }

    @Test
    fun withTheAccessAReminderIsExact() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Reminders(TaskReminders(context)).set(context, reminder())
        val alarm = shadowOf(alarms).peekNextScheduledAlarm()
        assertThat(alarm.windowLengthMs).isEqualTo(ShadowAlarmManager.WINDOW_EXACT)
        assertThat(alarm.isAllowWhileIdle).isTrue()
    }

    @Test
    fun withoutItAReminderIsStillSetInexact() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        Reminders(TaskReminders(context)).set(context, reminder())
        val alarm = shadowOf(alarms).peekNextScheduledAlarm()
        assertThat(alarm).isNotNull()
        assertThat(alarm.windowLengthMs).isEqualTo(ShadowAlarmManager.WINDOW_HEURISTIC)
        assertThat(alarm.isAllowWhileIdle).isTrue()
    }

    @Test
    fun theSettingsPageIsThisAppsOwn() {
        val intent = ExactAlarms.settings(context)!!
        assertThat(intent.action).isEqualTo(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
        assertThat(intent.data.toString()).isEqualTo("package:${context.packageName}")
    }

    @Test
    fun theGrantReachesTheReminderReceiver() {
        assertThat(ExactAlarms.ACTION_STATE_CHANGED)
            .isEqualTo(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        val receivers =
            context.packageManager.queryBroadcastReceivers(
                Intent(ExactAlarms.ACTION_STATE_CHANGED).setPackage(context.packageName),
                0,
            )
        assertThat(receivers.map { it.activityInfo.name }).contains(ReminderReceiver::class.java.name)
    }

    @Test
    fun theSettingsRowSaysWhenRemindersMayBeLate() {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        compose.setContent { ExactAlarmsRow() }
        compose.onNodeWithText(context.getString(R.string.exact_alarms_off)).assertExists()
        compose.onNodeWithText(context.getString(R.string.exact_alarms_open)).assertExists()
    }

    @Test
    fun andWhenTheyRingOnTime() {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        compose.setContent { ExactAlarmsRow() }
        compose.onNodeWithText(context.getString(R.string.exact_alarms_on)).assertExists()
    }
}

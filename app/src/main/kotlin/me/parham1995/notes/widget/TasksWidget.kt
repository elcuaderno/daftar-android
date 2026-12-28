package me.parham1995.notes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.absolutePadding
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import me.parham1995.notes.R
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.PinnedNotes
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.TaskBucket
import me.parham1995.notes.data.TaskBuckets
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.runCatchingUnlessCancelled
import java.time.LocalDate

/**
 * What the widgets read. A widget is composed in a WorkManager session
 * Glance runs, not inside anything Hilt injects into, so they reach the graph
 * through an entry point.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun vaultRepository(): VaultRepository

    fun pinnedNotes(): PinnedNotes

    fun settingsStore(): SettingsStore

    fun vaultWriteRepository(): VaultWriteRepository

    fun lifeRepository(): LifeRepository
}

internal fun Context.widgetEntryPoint(): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/**
 * What is open, on the home screen.
 *
 * The same question the Tasks screen answers, without opening the app. When
 * the vault can be written to, each row also has a box that ticks the task
 * and a `+1` that moves it to tomorrow, the two things the task list's swipes
 * do; a read-only vault gets the list alone.
 *
 * A count first and a few lines after it. The vault this was built for has 120
 * overdue tasks, so a widget that tried to list them would be a wall of text
 * that says less than the number does.
 *
 * Composed once per size the host may show it at, so a widget stretched to
 * half the home screen lists more than a small one.
 */
class TasksAppWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entry = context.widgetEntryPoint()
        val colors = entry.widgetColors()
        val today = LocalDate.now()
        val open =
            runCatchingUnlessCancelled { entry.vaultRepository().openTasks().first() }
                .getOrDefault(emptyList())
        // Every open task is in the vault being read, so one answer serves every row.
        val writable =
            runCatchingUnlessCancelled {
                entry.vaultRepository().activeVaultId.first() in entry.vaultWriteRepository().writable.first()
            }.getOrDefault(false)
        val model =
            TasksModel(
                open.size,
                open.filter { TaskBuckets.of(it.actionableOn, today) in PRESSING },
                today,
                writable,
            )
        provideContent {
            GlanceTheme(entry.liveColors(colors)) { TasksContent(model) }
        }
    }

    private companion object {
        val PRESSING = setOf(TaskBucket.OVERDUE, TaskBucket.TODAY)
    }
}

/**
 * The provider the manifest names. A placed widget is bound to its provider's
 * class name, so the receivers keep the names the RemoteViews providers had
 * and an update does not empty the home screen.
 */
class TasksWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TasksAppWidget()
}

/** Everything the tasks widget draws from: how many are open, which press, and what day it is. */
internal data class TasksModel(
    val openCount: Int,
    /** Overdue and due today, in the order the task list shows them. */
    val due: List<TaskRow>,
    val today: LocalDate,
    /** Whether the rows offer to tick and to push: the credential can push and an author is set. */
    val writable: Boolean = false,
)

@Composable
internal fun TasksContent(model: TasksModel) {
    val context = LocalContext.current
    val rows = rowsForSize()
    val overdue = model.due.count { it.isLate(model.today) }
    val todayCount = model.due.size - overdue
    val headline =
        when {
            model.openCount == 0 -> context.getString(R.string.widget_tasks_none)
            model.due.isEmpty() -> context.getString(R.string.widget_tasks_none_due, model.openCount)
            overdue == 0 -> context.getString(R.string.widget_tasks_today, todayCount)
            todayCount == 0 -> context.getString(R.string.widget_tasks_overdue, overdue)
            else -> context.getString(R.string.widget_tasks_both, overdue, todayCount)
        }

    // Tapping anywhere opens the app on the task list; the glyph is the one
    // exception, and sits on top.
    WidgetSurface(GlanceModifier.opens(WidgetIntents.openTasks(context))) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Headline(
                directed(headline),
                GlanceModifier.defaultWeight(),
                color = if (overdue > 0) GlanceTheme.colors.error else GlanceTheme.colors.onBackground,
            )
            // Capture, from the home screen. The one thing worth doing here
            // that reading cannot: a thought arrives away from the desk and
            // the vault is the place it belongs.
            Text(
                text = context.getString(R.string.widget_capture_glyph),
                modifier =
                    GlanceModifier
                        .absolutePadding(left = CAPTURE_PAD_START_DP.dp, right = CAPTURE_PAD_END_DP.dp)
                        .clickable(actionStartActivity(WidgetIntents.capture(context)))
                        .semantics { contentDescription = context.getString(R.string.capture_title) },
                style = TextStyle(color = GlanceTheme.colors.onBackground, fontSize = CAPTURE_SP.sp),
            )
        }
        Stack(model.due.take(rows), GlanceModifier.padding(top = HEADLINE_GAP_DP.dp)) { task ->
            val late = task.isLate(model.today)
            val markerColor = if (late) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant
            // The reason after the text, as a task row draws it; the
            // widget's one line has no room for a second.
            val line = directed(task.text + task.reason?.let { " \uD83D\uDCAC $it" }.orEmpty())
            if (model.writable) {
                // The box takes the marker's place and keeps its colour, so a
                // late task still reads late. The text keeps no tap of its
                // own: it falls through to the card and opens the task list.
                val parameters = TaskActions.parametersOf(task)
                MarkedRow(
                    marker = context.getString(R.string.widget_task_box_glyph),
                    markerColor = markerColor,
                    line = line,
                    markerModifier =
                        GlanceModifier
                            .padding(horizontal = ACTION_PAD_DP.dp)
                            .clickable(actionRunCallback<TickTask>(parameters))
                            .semantics { contentDescription = context.getString(R.string.widget_task_tick, task.text) },
                    trailing = {
                        Text(
                            text = context.getString(R.string.widget_task_push_glyph),
                            modifier =
                                GlanceModifier
                                    .padding(horizontal = ACTION_PAD_DP.dp)
                                    .clickable(actionRunCallback<PushTask>(parameters))
                                    .semantics {
                                        contentDescription = context.getString(R.string.widget_task_push, task.text)
                                    },
                            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = ROW_SP.sp),
                        )
                    },
                )
            } else {
                MarkedRow(marker = if (late) LATE_MARKER else DUE_MARKER, markerColor = markerColor, line = line)
            }
        }
    }
}

private fun TaskRow.isLate(today: LocalDate) = TaskBuckets.of(actionableOn, today) == TaskBucket.OVERDUE

private const val LATE_MARKER = "!"
private const val DUE_MARKER = "-"
private const val CAPTURE_SP = 18
private const val CAPTURE_PAD_START_DP = 10
private const val CAPTURE_PAD_END_DP = 2

/** Widens the box's and the push glyph's tap targets without making the row taller. */
private const val ACTION_PAD_DP = 6
internal const val HEADLINE_GAP_DP = 6

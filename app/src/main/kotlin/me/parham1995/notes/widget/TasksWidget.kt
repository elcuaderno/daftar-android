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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import me.parham1995.notes.R
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.PinnedNotes
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.TaskBucket
import me.parham1995.notes.data.TaskBuckets
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.markdown.DoTodayKind
import me.parham1995.notes.markdown.TodayLists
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

    fun workRepository(): WorkRepository
}

internal fun Context.widgetEntryPoint(): WidgetEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/**
 * What is open, on the home screen.
 *
 * The same question the Tasks screen answers, without opening the app. When
 * the vault can be written to, each row also has a box that ticks the task
 * and, when its day has come, a `+1` that moves it to tomorrow, the two things
 * the task list's swipes do; a read-only vault gets the list alone.
 *
 * A count first and a few lines after it, the day's own tasks before those
 * that slipped. The vault this was built for has 120 tasks whose day passed,
 * so a widget that listed those first would never show today's.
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
        val models = entry.tasksModels()
        val first = models.firstOr(TasksModel(today = LocalDate.now()))
        provideContent {
            GlanceTheme(entry.liveColors(colors)) { TasksContent(models.live(first)) }
        }
    }
}

/** What the tasks widget draws, of the vault being read, again whenever its tasks or the day change. */
private fun WidgetEntryPoint.tasksModels(): Flow<TasksModel> =
    combine(
        workRepository().work(vaultRepository().activeVaultId),
        vaultWriteRepository().writable,
        LifeRepository.days(),
    ) { work, writable, today -> TasksModel.of(work, today, work.vaultId in writable) }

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
    val openCount: Int = 0,
    /** Today's Do today: overdue, due and in progress, each with why it is there. */
    val doToday: List<Pair<TaskRow, DoTodayKind>> = emptyList(),
    /** What was scheduled for a day that passed, after the rest. */
    val slipped: List<TaskRow> = emptyList(),
    val today: LocalDate,
    /** Whether the rows offer to tick and to push: the credential can push and an author is set. */
    val writable: Boolean = false,
) {
    companion object {
        /** The lists of the Today page ([TodayLists]), so that the widget and the page agree. */
        fun of(
            work: VaultWork,
            today: LocalDate,
            writable: Boolean,
        ): TasksModel {
            val items = work.items
            val lists = TodayLists.of(items, today)

            fun row(i: Int) = work.row(i)?.toTaskRow()
            return TasksModel(
                openCount = items.tasks.indices.count(items::isListed),
                doToday = lists.doToday.mapNotNull { item -> row(item.task)?.let { it to item.kind } },
                slipped = lists.slipped.mapNotNull(::row),
                today = today,
                writable = writable,
            )
        }
    }
}

@Composable
internal fun TasksContent(model: TasksModel) {
    val context = LocalContext.current
    val rows = rowsForSize()
    val overdue = model.doToday.count { it.second == DoTodayKind.OVERDUE }
    val todayCount = model.doToday.size - overdue
    val headline =
        when {
            model.openCount == 0 -> context.getString(R.string.widget_tasks_none)
            model.doToday.isEmpty() && model.slipped.isNotEmpty() ->
                context.getString(R.string.widget_tasks_slipped, model.slipped.size)
            model.doToday.isEmpty() -> context.getString(R.string.widget_tasks_none_due, model.openCount)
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
        val listed = model.doToday + model.slipped.map { it to null }
        Stack(listed.take(rows), GlanceModifier.padding(top = HEADLINE_GAP_DP.dp)) { (task, kind) ->
            // Only a day it was due by makes a task late; one that slipped is only waiting.
            val late = kind == DoTodayKind.OVERDUE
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
                        if (task.canWait(model.today)) {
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
                        }
                    },
                )
            } else {
                MarkedRow(marker = if (late) LATE_MARKER else DUE_MARKER, markerColor = markerColor, line = line)
            }
        }
    }
}

/**
 * Whether moving it to tomorrow puts it off: its day is [today] or passed. A
 * task under way is listed whatever its day, and one due later would be
 * pulled forward, with nothing here to undo it.
 */
private fun TaskRow.canWait(today: LocalDate) =
    TaskBuckets.of(actionableOn, today).let { it == TaskBucket.OVERDUE || it == TaskBucket.TODAY }

private const val LATE_MARKER = "!"
internal const val DUE_MARKER = "-"
private const val CAPTURE_SP = 18
private const val CAPTURE_PAD_START_DP = 10
private const val CAPTURE_PAD_END_DP = 2

/** Widens the box's and the push glyph's tap targets without making the row taller. */
private const val ACTION_PAD_DP = 6
internal const val HEADLINE_GAP_DP = 6

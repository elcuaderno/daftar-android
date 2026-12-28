package me.parham1995.notes.widget

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.parham1995.notes.R
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.runCatchingUnlessCancelled
import me.parham1995.notes.feature.trackers.shown
import me.parham1995.notes.obsidian.TrackerKind
import java.time.LocalDate

/**
 * The trackers asked for today, on the home screen (`trackers.md` in
 * daftar-linux's `docs/specs/`, section 3). A check is logged where it
 * stands; a number and a text open the app at their field, since a widget
 * has none.
 */
class TrackersAppWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val entry = context.widgetEntryPoint()
        val colors = entry.widgetColors()
        val today = LocalDate.now()
        val model =
            runCatchingUnlessCancelled {
                val vault = entry.vaultRepository().activeVaultId.first()
                val all = entry.lifeRepository().trackers(vault, today)
                TrackersModel(
                    logs = all.filter { it.tracker.asksOn(today) },
                    any = all.isNotEmpty(),
                    today = today,
                    writable = vault in entry.vaultWriteRepository().writable.first(),
                )
            }.getOrDefault(TrackersModel(today = today))
        provideContent {
            GlanceTheme(entry.liveColors(colors)) { TrackersContent(model) }
        }
    }
}

/** The provider the manifest names. */
class TrackersWidget : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TrackersAppWidget()
}

/** Everything the trackers widget draws from. */
internal data class TrackersModel(
    /** The trackers asked for today, in the vault's order. */
    val logs: List<TrackerLog> = emptyList(),
    /** Whether the vault has any tracker, today's or not. */
    val any: Boolean = false,
    val today: LocalDate,
    val writable: Boolean = false,
)

@Composable
internal fun TrackersContent(model: TrackersModel) {
    val context = LocalContext.current
    WidgetSurface(GlanceModifier.opens(WidgetIntents.openTrackers(context))) {
        Headline(
            directed(
                context.getString(
                    when {
                        model.logs.isNotEmpty() -> R.string.place_trackers
                        model.any -> R.string.widget_trackers_none_today
                        else -> R.string.trackers_empty
                    },
                ),
            ),
        )
        Stack(model.logs.take(rowsForSize()), GlanceModifier.padding(top = HEADLINE_GAP_DP.dp)) { log ->
            TrackerLine(log, model)
        }
    }
}

@Composable
private fun TrackerLine(
    log: TrackerLog,
    model: TrackersModel,
) {
    val context = LocalContext.current
    val tracker = log.tracker
    val value = log.on(model.today)?.value
    val said = value?.takeIf { it.isNotEmpty() }?.let { ": " + tracker.shown(it) }.orEmpty()
    val field = GlanceModifier.opens(WidgetIntents.openTracker(context, tracker.id))
    MarkedRow(
        marker =
            context.getString(
                if (value ==
                    null
                ) {
                    R.string.widget_task_box_glyph
                } else {
                    R.string.widget_tracker_done_glyph
                },
            ),
        markerColor = if (value == null) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.primary,
        line = directed(tracker.name + said),
        modifier = if (model.writable && tracker.kind != TrackerKind.CHECK) field else GlanceModifier,
        markerModifier =
            GlanceModifier
                .padding(horizontal = MARK_PAD_DP.dp)
                .then(
                    if (model.writable && tracker.kind == TrackerKind.CHECK && value == null) {
                        GlanceModifier
                            .clickable(actionRunCallback<LogCheck>(LogCheck.parametersOf(tracker.id)))
                            .semantics { contentDescription = context.getString(R.string.tracker_log, tracker.name) }
                    } else {
                        GlanceModifier
                    },
                ),
    )
}

/** Room around the box, so that a finger finds it. */
private const val MARK_PAD_DP = 6

/** A tap on a check's box: today's entry, written as the card writes it. */
class LogCheck : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entry = context.widgetEntryPoint()
        val vault = entry.vaultRepository().activeVaultId.first()
        val tracker =
            entry
                .lifeRepository()
                .settings(vault)
                .trackers
                .firstOrNull { it.id == parameters[TRACKER] }
        val result = tracker?.let { entry.vaultWriteRepository().logTracker(vault, it, LocalDate.now(), "") }
        if (result == null || result is WriteResult.Refused) {
            // Said as a toast: there is no screen open to say it on.
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.widget_tracker_failed, Toast.LENGTH_LONG).show()
            }
        }
        TrackersAppWidget().updateAll(context)
    }

    internal companion object {
        private val TRACKER = ActionParameters.Key<String>("tracker")

        fun parametersOf(id: String): ActionParameters = actionParametersOf(TRACKER to id)
    }
}

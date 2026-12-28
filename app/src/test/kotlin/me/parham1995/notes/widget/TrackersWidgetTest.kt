package me.parham1995.notes.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.assertHasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.hasStartActivityClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import me.parham1995.notes.R
import me.parham1995.notes.data.ThemeChoice
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerEntry
import me.parham1995.notes.obsidian.TrackerKind
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** The trackers widget: a check is logged from it, and the others open the app at their field. */
@RunWith(RobolectricTestRunner::class)
class TrackersWidgetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 27)
    private val water = Tracker("water", "Log.md", TrackerKind.CHECK, "- {date:YYYY-MM-DD}", name = "Watering")
    private val rain =
        Tracker("rain", "Rain.md", TrackerKind.NUMBER, "- {date:YYYY-MM-DD}: {value} mm", name = "Rain", unit = "mm")

    private fun GlanceAppWidgetUnitTest.draw(model: TrackersModel) {
        setContext(context)
        setAppWidgetSize(DpSize(250.dp, 200.dp))
        provideComposable {
            GlanceTheme(widgetColors(ThemeChoice.DARK)) { TrackersContent(model) }
        }
    }

    @Test
    fun `a check is ticked from its box, and a number opens its field`() =
        runGlanceAppWidgetUnitTest {
            draw(TrackersModel(listOf(TrackerLog(water), TrackerLog(rain)), any = true, today, writable = true))

            onNode(hasContentDescription(context.getString(R.string.tracker_log, "Watering")))
                .assertHasRunCallbackClickAction<LogCheck>(LogCheck.parametersOf("water"))
            val field = checkNotNull(WidgetIntents.openTracker(context, "rain"))
            onAllNodes(hasStartActivityClickAction(field)).assertCountEquals(1)
        }

    @Test
    fun `a logged one shows its value and has no box to tap`() =
        runGlanceAppWidgetUnitTest {
            val logs =
                listOf(
                    TrackerLog(water, listOf(TrackerEntry(today, ""))),
                    TrackerLog(rain, listOf(TrackerEntry(today, "12.5"))),
                )
            draw(TrackersModel(logs, any = true, today, writable = true))

            onNode(hasContentDescription(context.getString(R.string.tracker_log, "Watering"))).assertDoesNotExist()
            onNode(hasText("12.5")).assertExists()
        }

    @Test
    fun `a read-only vault has nothing to tap but the page`() =
        runGlanceAppWidgetUnitTest {
            draw(TrackersModel(listOf(TrackerLog(water), TrackerLog(rain)), any = true, today, writable = false))

            onNode(hasContentDescription(context.getString(R.string.tracker_log, "Watering"))).assertDoesNotExist()
            onAllNodes(hasStartActivityClickAction(checkNotNull(WidgetIntents.openTracker(context, "rain"))))
                .assertCountEquals(0)
        }

    @Test
    fun `no tracker, and none today, are said apart`() =
        runGlanceAppWidgetUnitTest {
            draw(TrackersModel(any = true, today = today))
            onNode(hasText(context.getString(R.string.widget_trackers_none_today))).assertExists()
        }
}

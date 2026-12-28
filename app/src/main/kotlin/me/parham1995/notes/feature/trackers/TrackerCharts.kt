package me.parham1995.notes.feature.trackers

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.obsidian.TrackerKind
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** The weeks of the grid, Monday first, the last one today's (`trackers.md`, section 3). */
internal fun gridWeeks(today: LocalDate): List<List<LocalDate>> {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return (WEEKS - 1 downTo 0L).map { back -> (0L..6L).map { monday.minusWeeks(back).plusDays(it) } }
}

/** How much the number moved from the first entry shown to the last, with its sign; null with fewer than two. */
internal fun TrackerLog.change(): String? {
    if (entries.size < 2) return null
    val change = BigDecimal(entries.last().value) - BigDecimal(entries.first().value)
    val said = change.stripTrailingZeros().toPlainString()
    return if (change.signum() > 0) "+$said" else said.replace('-', '−')
}

/**
 * Five weeks of days, each filled when it has an entry and named with its
 * value. A day up to today is tapped to log it; a day it was not asked for
 * is only fainter, and a missed one says nothing.
 */
@Composable
internal fun DayGrid(
    log: TrackerLog,
    today: LocalDate,
    onDay: ((LocalDate) -> Unit)?,
) {
    val locale = LocalLocale.current.platformLocale
    val weeks = gridWeeks(today)
    Column(
        Modifier.fillMaxWidth().widthIn(max = 480.dp).testTag("tracker-grid-${log.tracker.id}"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            weeks.first().forEach { day ->
                Text(
                    day.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        weeks.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    Box(Modifier.weight(1f).height(CELL_HEIGHT), contentAlignment = Alignment.Center) {
                        if (!day.isAfter(today)) DayCell(log, day, day == today, onDay)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    log: TrackerLog,
    day: LocalDate,
    isToday: Boolean,
    onDay: ((LocalDate) -> Unit)?,
) {
    val entry = log.on(day)
    val colors = MaterialTheme.colorScheme
    val named = day.format(DateTimeFormatter.ofPattern("EEEE d MMMM", LocalLocale.current.platformLocale))
    val value =
        when {
            entry == null -> stringResource(R.string.tracker_not_logged)
            log.tracker.kind == TrackerKind.CHECK -> stringResource(R.string.tracker_logged)
            else -> log.tracker.shown(entry.value)
        }
    // A check that is there has nothing to change.
    val tap = onDay?.takeIf { entry == null || log.tracker.kind != TrackerKind.CHECK }
    Box(
        Modifier
            .fillMaxWidth()
            .height(CELL_HEIGHT)
            .clip(CircleShape)
            .then(
                tap?.let {
                    Modifier.clickable(
                        onClickLabel = stringResource(R.string.tracker_log, log.tracker.name),
                        role = Role.Button,
                    ) { it(day) }
                } ?: Modifier,
            ).semantics(mergeDescendants = true) { contentDescription = "$named, $value" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(CELL)
                .clip(CircleShape)
                .then(if (entry != null) Modifier.background(colors.primary) else Modifier)
                .then(
                    when {
                        isToday && entry == null -> Modifier.border(2.dp, colors.primary, CircleShape)
                        entry == null && log.tracker.asksOn(day) ->
                            Modifier.border(1.dp, colors.outlineVariant, CircleShape)
                        else -> Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${day.dayOfMonth}",
                style = MaterialTheme.typography.labelMedium,
                color = if (entry != null) colors.onPrimary else colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * A number's entries over the last days as one line, its last a dot, with
 * the least and the most at the edge. The day under a finger is logged. It
 * reads in the page's direction: the last day is at the end of the line.
 */
@Composable
internal fun NumberLine(
    log: TrackerLog,
    today: LocalDate,
    onDay: ((LocalDate) -> Unit)?,
) {
    val points = log.entries.mapNotNull { entry -> entry.number?.let { entry.day to it } }
    if (points.isEmpty()) return
    val first = today.minusDays(TrackerLog.DAYS - 1L)
    val least = points.minBy { it.second }
    val most = points.maxBy { it.second }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val said =
        pluralStringResource(
            R.plurals.tracker_line,
            points.size,
            log.tracker.name,
            points.size,
            shown(least.second),
            shown(most.second),
        )
    val colors = MaterialTheme.colorScheme
    val days = DateTimeFormatter.ofPattern("d MMM", LocalLocale.current.platformLocale)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        EdgeLabel(log.tracker.shown(shown(most.second)))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(LINE_HEIGHT)
                .testTag("tracker-line-${log.tracker.id}")
                .semantics { contentDescription = said }
                .then(
                    onDay?.let { log ->
                        Modifier.pointerInput(first, rtl) {
                            detectTapGestures { at ->
                                val along = (at.x / size.width).coerceIn(0f, 1f).let { if (rtl) 1 - it else it }
                                log(first.plusDays(Math.round(along * (TrackerLog.DAYS - 1)).toLong()))
                            }
                        }
                    } ?: Modifier,
                ),
        ) {
            val inset = DOT.toPx()

            fun place(point: Pair<LocalDate, Double>): Offset {
                val along = ChronoUnit.DAYS.between(first, point.first).toFloat() / (TrackerLog.DAYS - 1)
                val span = most.second - least.second
                val up = if (span == 0.0) HALF else ((point.second - least.second) / span).toFloat()
                return Offset(
                    inset + (if (rtl) 1 - along else along) * (size.width - 2 * inset),
                    size.height - inset - up * (size.height - 2 * inset),
                )
            }
            listOf(inset, size.height - inset).forEach { y ->
                drawLine(colors.outlineVariant, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            drawEntries(points.map(::place), colors.primary, colors.surfaceContainer)
        }
        EdgeLabel(log.tracker.shown(shown(least.second)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            EdgeLabel(first.format(days))
            EdgeLabel(stringResource(R.string.tasks_view_today))
        }
    }
}

private fun DrawScope.drawEntries(
    places: List<Offset>,
    color: androidx.compose.ui.graphics.Color,
    ring: androidx.compose.ui.graphics.Color,
) {
    val path = Path()
    places.forEachIndexed { i, at -> if (i == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y) }
    drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(ring, DOT.toPx(), places.last())
    drawCircle(color, DOT.toPx() - 2.dp.toPx(), places.last())
}

@Composable
private fun EdgeLabel(text: String) =
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clearAndSetSemantics {},
    )

private fun shown(number: Double): String = BigDecimal(number.toString()).stripTrailingZeros().toPlainString()

private const val WEEKS = 5L
private const val HALF = 0.5f
private val CELL = 36.dp
private val CELL_HEIGHT = 48.dp
private val LINE_HEIGHT = 96.dp
private val DOT = 6.dp

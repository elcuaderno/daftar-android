package me.parham1995.notes.ui

import android.content.res.Resources
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import me.parham1995.notes.R
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.markdown.Jalali
import me.parham1995.notes.markdown.MdDirection
import me.parham1995.notes.markdown.RelativeDay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import me.parham1995.notes.markdown.TextDirection as MdTextDirection

/**
 * A task's planned day, [day] as written. A task whose `🔁` [rule] is a Jalali
 * one shows it as its Jalali day, `۱۲ دی ۱۴۰۵`, laid out right to left so the
 * day stays on the right of the month, and is still read out as the day
 * written on the line (`jalali-dates-on-tasks.md` in daftar-linux's
 * `docs/specs/`). Any other task shows [day] as it is.
 */
@Composable
fun TaskDayText(
    day: String,
    rule: String?,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val jalali = remember(day, rule) { Jalali.taskDay(day, rule) }
    if (jalali == null) {
        Text(day, style = style, color = color, maxLines = 1, modifier = modifier)
    } else {
        Text(
            jalali.inPersianFont(),
            style = style.copy(textDirection = TextDirection.Rtl),
            color = color,
            maxLines = 1,
            modifier = modifier.semantics { contentDescription = day },
        )
    }
}

/**
 * A task's day in a list, in words: `3 days late`, `Today`, `In 2 days`, and
 * a short date when it is far away ([RelativeDay]). A screen reader says the
 * words and then the day as written, which the task's sheet shows too
 * ([TaskDayLine]).
 *
 * [task] is the task's text: one written in Persian says its day in Persian
 * whatever the phone's language, with words of its own ([RelativeDay.inPersian]):
 * the phone may not have the Persian strings, as Google Play can leave out the
 * languages it is not set to. One whose [rule] is Jalali shows its Jalali day
 * in place of the words, as [TaskDayText] does
 * (`jalali-dates-on-tasks.md` in daftar-linux's `docs/specs/`). A day that
 * does not parse is shown as written.
 */
@Composable
fun RelativeDayText(
    day: String,
    relative: RelativeDay?,
    task: String,
    rule: String?,
    today: LocalDate,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (relative == null) {
        Text(day, style = style, color = color, maxLines = 1, modifier = modifier)
        return
    }
    val phone = LocalResources.current
    val words =
        remember(relative, task, today, phone) {
            when {
                MdTextDirection.of(task) != MdDirection.RTL -> relative.words(phone)
                else -> relative.inPersian(today)
            }
        }
    val jalali = remember(day, rule) { Jalali.taskDay(day, rule) }
    Text(
        (jalali ?: words).inPersianFont(),
        style = if (jalali == null) style else style.copy(textDirection = TextDirection.Rtl),
        color = color,
        maxLines = 1,
        modifier = modifier.semantics { contentDescription = "$words, $day" },
    )
}

private fun RelativeDay.words(resources: Resources): String =
    when (this) {
        is RelativeDay.Late -> resources.getQuantityString(R.plurals.relative_days_late, days, days)
        is RelativeDay.Ago -> resources.getQuantityString(R.plurals.relative_days_ago, days, days)
        RelativeDay.Today -> resources.getString(R.string.relative_today)
        RelativeDay.Tomorrow -> resources.getString(R.string.relative_tomorrow)
        is RelativeDay.InDays -> resources.getQuantityString(R.plurals.relative_in_days, days, days)
        is RelativeDay.On -> {
            val locale = resources.configuration.locales[0]
            val pattern = if (withYear) "d MMM yyyy" else "d MMM"
            day.format(DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.of(locale)))
        }
    }

/**
 * The exact day of [task] as its line has it, `Due 2026-11-28`, for the
 * sheets a task opens: its row says the day in words. Nothing for a task
 * with no day.
 */
@Composable
fun TaskDayLine(
    task: TaskRow,
    modifier: Modifier = Modifier,
) {
    val day = task.actionableOn ?: return
    // Set apart, or its parts would change places after a Persian word.
    val written = "\u2066$day\u2069"
    Text(
        stringResource(if (task.due != null) R.string.task_due_on else R.string.task_scheduled_on, written),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** What [day], as written, is on [today]; null when it does not parse. [due] as [RelativeDay.of] has it. */
internal fun relativeDay(
    day: String,
    today: LocalDate,
    due: Boolean,
): RelativeDay? = runCatching { LocalDate.parse(day) }.getOrNull()?.let { RelativeDay.of(it, today, due) }

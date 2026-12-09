package me.parham1995.notes.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import me.parham1995.notes.markdown.Jalali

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
            jalali,
            style = style.copy(textDirection = TextDirection.Rtl),
            color = color,
            maxLines = 1,
            modifier = modifier.semantics { contentDescription = day },
        )
    }
}

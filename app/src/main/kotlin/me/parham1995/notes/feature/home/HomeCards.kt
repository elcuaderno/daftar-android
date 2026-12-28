package me.parham1995.notes.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.data.TonightsNote
import me.parham1995.notes.data.calendar.TodayCalendar
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.ignoringFailure
import me.parham1995.notes.feature.today.TodayUiState
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.InboxItem
import me.parham1995.notes.ui.AutoDirection
import me.parham1995.notes.ui.FocusChip
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.theme.Accents
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** What Home's Inbox card shows: the inbox's item count and its first items. */
data class HomeInbox(
    val count: Int,
    val first: List<InboxItem>,
)

/**
 * Home's Inbox card (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 4.3): the count of the inbox's items and its first three; a tap opens the
 * Inbox screen.
 */
@Composable
internal fun InboxCard(
    inbox: HomeInbox,
    onOpen: () -> Unit,
) {
    HomeCard(onOpen, INBOX_CARD_TAG) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LucideGlyph(name = "inbox", size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.place_inbox),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                pluralStringResource(R.plurals.inbox_items, inbox.count, inbox.count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        inbox.first.forEach { item ->
            AutoDirection(item.shown) {
                Text(
                    item.shown.inPersianFont(),
                    style = MaterialTheme.typography.bodyMedium.inScript(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Home's Today card (`redesign.md`, section 7.8): the counts line with the
 * overdue in red, the meeting on now or next with Join, the first three Do
 * today rows with their boxes, and the next job event; a tap opens Today.
 * With nothing due and no meeting it is one line, `Nothing due today`, and
 * the next task. It follows the focus and shows its chip.
 */
@Composable
internal fun TodayHomeCard(
    state: TodayUiState,
    calendar: TodayCalendar,
    now: Long,
    onOpen: () -> Unit,
    onComplete: (TaskRow) -> Unit,
    onFocus: (Focus?) -> Unit,
) {
    val lists = state.lists
    val meeting =
        calendar.today
            ?.meetings
            ?.filter { !it.allDay && (it.end ?: it.start ?: 0) > now }
            ?.minByOrNull { it.start ?: 0 }
    HomeCard(onOpen, TODAY_CARD_TAG) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LucideGlyph(name = "circle-check", size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.tasks_view_today),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val places = state.places
        places.focus?.let { focus ->
            FocusChip(
                area = (focus as? Focus.On)?.let { places.areas.area(it.id) },
                name = places.areas.nameOf(focus),
                onClear = { onFocus(null) },
            )
        }
        if (lists.doToday.isEmpty() && meeting == null) {
            Text(stringResource(R.string.empty_do_today), style = MaterialTheme.typography.bodyMedium)
            state.nextDated?.let { (text, day) ->
                Text(
                    "$text · $day",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            return@HomeCard
        }
        CountsLine(lists.overdue, lists.due, lists.inProgress)
        meeting?.let { next ->
            val locale = LocalConfiguration.current.locales[0]
            val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    next.start
                        ?.let {
                            Instant
                                .ofEpochMilli(it)
                                .atZone(ZoneId.systemDefault())
                                .toLocalTime()
                                .format(time)
                        }.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Accents.blue,
                )
                Text(
                    next.title,
                    style = MaterialTheme.typography.bodyMedium.inScript(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                next.join?.let { join ->
                    val uri = LocalUriHandler.current
                    FilledTonalButton(onClick = { ignoringFailure { uri.openUri(join) } }) {
                        Text(stringResource(R.string.today_join))
                    }
                }
            }
        }
        state.doToday.take(HOME_ROWS).forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (state.canWrite) {
                    val tick = stringResource(R.string.task_complete_action)
                    IconButton(
                        onClick = { onComplete(item.row) },
                        modifier =
                            Modifier.semantics {
                                toggleableState = ToggleableState.Off
                            },
                    ) {
                        LucideGlyph("square", size = 18.dp, contentDescription = tick)
                    }
                }
                AutoDirection(item.row.text) {
                    Text(
                        item.row.text.inPersianFont(),
                        style = MaterialTheme.typography.bodyMedium.inScript(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        state.job?.let { next ->
            Text(
                listOfNotNull(next.event.application.company, next.event.application.nextStep).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** `2 overdue · 3 due · 1 in progress`, the overdue in red, each left out at 0. */
@Composable
private fun CountsLine(
    overdue: Int,
    due: Int,
    inProgress: Int,
) {
    val parts =
        listOfNotNull(
            overdue.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.today_overdue, it, it) to true },
            due.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.today_due, it, it) to false },
            inProgress.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.today_in_progress, it, it) to false },
        )
    if (parts.isEmpty()) return
    val red = Accents.red
    Text(
        buildAnnotatedString {
            parts.forEachIndexed { i, (text, late) ->
                if (i > 0) append(" · ")
                if (late) {
                    withStyle(
                        androidx.compose.ui.text
                            .SpanStyle(color = red),
                    ) { append(text) }
                } else {
                    append(text)
                }
            }
        },
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag(TODAY_COUNTS_TAG),
    )
}

/**
 * Tonight's read (`tonights-read.md` in daftar-linux's `docs/specs/`, section
 * 4): the note's title, its folder and the minutes it takes; a tap opens it,
 * and the button names another in its place.
 */
@Composable
internal fun TonightCard(
    read: TonightsNote,
    onOpen: () -> Unit,
    onAnother: () -> Unit,
) {
    HomeCard(onOpen, TONIGHT_CARD_TAG) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LucideGlyph(name = "book-open", size = 16.dp, tint = MaterialTheme.colorScheme.primary)
            Text(
                stringResource(R.string.tonight_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        AutoDirection(read.title) {
            Text(
                read.title.inPersianFont(),
                style = MaterialTheme.typography.titleMedium.inScript(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                listOf(
                    read.folder,
                    pluralStringResource(R.plurals.tonight_minutes, read.minutes, read.minutes),
                ).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAnother) { Text(stringResource(R.string.tonight_another)) }
        }
    }
}

@Composable
internal fun HomeCard(
    onOpen: () -> Unit,
    tag: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = CARD_ALPHA),
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 16.dp).semantics { role = Role.Button },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

/** How many Do today rows the card shows. */
private const val HOME_ROWS = 3

const val INBOX_CARD_TAG = "inbox-card"
const val TONIGHT_CARD_TAG = "tonight-card"
const val TODAY_CARD_TAG = "today-card"
const val TODAY_COUNTS_TAG = "today-counts"

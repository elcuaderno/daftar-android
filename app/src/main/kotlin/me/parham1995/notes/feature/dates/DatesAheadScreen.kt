package me.parham1995.notes.feature.dates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.parham1995.notes.R
import me.parham1995.notes.markdown.DateAhead
import me.parham1995.notes.markdown.DateKind
import me.parham1995.notes.markdown.HowFar
import me.parham1995.notes.ui.EmptyPage
import me.parham1995.notes.ui.PageTopBar
import me.parham1995.notes.ui.SectionHeader
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.inPersianFont
import me.parham1995.notes.ui.inScript
import me.parham1995.notes.ui.theme.Accents
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Dates Ahead (`dates-ahead.md` in daftar-linux's `docs/specs/`, section 3): what expired, then the months to come. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatesAheadScreen(
    onBack: () -> Unit,
    onOpenHeading: (Long, String?) -> Unit,
    viewModel: DatesAheadViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        topBar = {
            PageTopBar(
                title = stringResource(R.string.place_dates_ahead),
                summary = null,
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                scrollBehavior = bar,
            )
        },
    ) { padding ->
        DatesAheadPage(
            state = state,
            onOpen = { viewModel.open(it, onOpenHeading) },
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
}

/** The page under the header, apart from the screen so a test can draw it from a state. */
@Composable
internal fun DatesAheadPage(
    state: DatesAheadUiState,
    onOpen: (DateAhead) -> Unit,
    modifier: Modifier = Modifier,
) {
    val expired = stringResource(R.string.dates_expired)
    val month = DateTimeFormatter.ofPattern("LLLL yyyy", LocalLocale.current.platformLocale)
    LazyColumn(modifier.testTag(DATES_PAGE_TAG)) {
        if (!state.loading && state.dates.isEmpty) {
            item(key = "empty") {
                EmptyPage(stringResource(R.string.dates_empty), stringResource(R.string.dates_empty_line))
            }
        }
        if (state.dates.expired.isNotEmpty()) {
            days("expired", expired, state.dates.expired, state.today, onOpen)
        }
        state.dates.ahead.groupBy { YearMonth.from(it.day) }.forEach { (of, days) ->
            days("$of", of.format(month), days, state.today, onOpen)
        }
    }
}

private fun LazyListScope.days(
    key: String,
    title: String,
    days: List<DateAhead>,
    today: LocalDate,
    onOpen: (DateAhead) -> Unit,
) {
    item(key = "$key-title", contentType = "title") { SectionHeader(title, count = days.size) }
    itemsIndexed(days, key = { i, _ -> "$key-$i" }, contentType = { _, _ -> "day" }) { _, date ->
        DateRow(date, today, onOpen = { onOpen(date) })
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}

/** A day: the day itself, its label with a yearly one's years, how far it is, and its note. */
@Composable
private fun DateRow(
    date: DateAhead,
    today: LocalDate,
    onOpen: () -> Unit,
) {
    val locale = LocalLocale.current.platformLocale
    val expired = date.days < 0
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.review_open_note), onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            // The month and the year are in the title over it, except for what expired.
            date.day.format(DateTimeFormatter.ofPattern(if (expired) "d MMM yyyy" else "EEE d", locale)),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(min = 56.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                labelled(date),
                style = MaterialTheme.typography.bodyLarge.inScript(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                date.path
                    .substringAfterLast('/')
                    .removeSuffix(".md")
                    .inPersianFont(),
                style = MaterialTheme.typography.labelSmall.inScript(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            if (expired) {
                pluralStringResource(R.plurals.dates_days_ago, (-date.days).toInt(), (-date.days).toInt())
            } else {
                far(HowFar.of(today, date.day))
            },
            style = MaterialTheme.typography.bodyMedium.inScript(),
            color = if (expired) Accents.orange else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** `Sara's birthday · 36 years`. */
@Composable
private fun labelled(date: DateAhead) =
    listOfNotNull(
        date.label,
        date.years?.let { pluralStringResource(R.plurals.dates_years, it, it) },
    ).joinToString(" · ").inPersianFont()

@Composable
private fun far(howFar: HowFar): String =
    when (howFar) {
        HowFar.Today -> stringResource(R.string.dates_today)
        HowFar.Tomorrow -> stringResource(R.string.dates_tomorrow)
        is HowFar.Days -> pluralStringResource(R.plurals.dates_in_days, howFar.n.toInt(), howFar.n.toInt())
        is HowFar.Months -> pluralStringResource(R.plurals.dates_in_months, howFar.n.toInt(), howFar.n.toInt())
    }

/** Today's line for a day that is near: `Residence card expires in 25 days`. A tap opens Dates Ahead. */
@Composable
internal fun SoonLine(
    date: DateAhead,
    today: LocalDate,
    onOpen: () -> Unit,
) {
    val how = far(HowFar.of(today, date.day))
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.place_dates_ahead), onClick = onOpen)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LucideGlyph(DATES_ICON, size = 16.dp, tint = MaterialTheme.colorScheme.primary)
        Text(
            if (date.kind == DateKind.EXPIRES) {
                stringResource(R.string.dates_expires, date.label, how).inPersianFont()
            } else {
                stringResource(R.string.dates_comes, labelled(date), how).inPersianFont()
            },
            style = MaterialTheme.typography.bodyMedium.inScript(),
        )
    }
}

const val DATES_PAGE_TAG = "dates-page"
internal const val DATES_ICON = "calendar-clock"

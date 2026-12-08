package me.parham1995.notes.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import me.parham1995.notes.R
import me.parham1995.notes.markdown.PageHeader
import java.time.format.DateTimeFormatter

/**
 * The one page header of a work page (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 12): the place's name as the title, the summary of
 * its counts as the subtitle, and its menus and toggles as the bar's
 * actions. It collapses with the page when given [scrollBehavior]; a view
 * switch, where the page has one, goes right under it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PageTopBar(
    title: String,
    summary: String?,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    MediumFlexibleTopAppBar(
        title = {
            Text(
                title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(PAGE_TITLE_TAG),
            )
        },
        subtitle =
            summary?.let {
                {
                    Text(
                        it,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag(PAGE_SUMMARY_TAG),
                    )
                }
            },
        navigationIcon = navigationIcon,
        actions = actions,
        scrollBehavior = scrollBehavior,
        modifier = modifier,
    )
}

/** [page]'s summary in the phone's language: [PageHeader.summary]'s parts, joined by ` · `. */
@Composable
fun summaryOf(page: PageHeader.Page): String = PageHeader.summary(page).map { part(page, it) }.joinToString(" · ")

@Composable
private fun part(
    page: PageHeader.Page,
    part: PageHeader.Part,
): String {
    val n = part.count
    return when (part.kind) {
        PageHeader.Kind.DATE -> {
            val today = page as PageHeader.Page.Today
            val date = today.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", LocalLocale.current.platformLocale))
            today.jalali?.let { "$date ($it)" } ?: date
        }
        PageHeader.Kind.MEETINGS -> pluralStringResource(R.plurals.header_meetings, n, n)
        PageHeader.Kind.OVERDUE -> pluralStringResource(R.plurals.header_overdue, n, n)
        PageHeader.Kind.DUE -> pluralStringResource(R.plurals.header_due, n, n)
        PageHeader.Kind.FREE -> stringResource(R.string.header_free, part.text)
        PageHeader.Kind.TASKS_IN_7_DAYS -> pluralStringResource(R.plurals.header_tasks_in_7_days, n, n)
        PageHeader.Kind.TASKS_TO_DO_NOW -> pluralStringResource(R.plurals.header_tasks_to_do_now, n, n)
        PageHeader.Kind.IN_NOTES -> pluralStringResource(R.plurals.header_in_notes, n, n)
        PageHeader.Kind.TASKS_WAITING -> pluralStringResource(R.plurals.header_tasks_waiting, n, n)
        PageHeader.Kind.ON_PEOPLE -> pluralStringResource(R.plurals.header_on_people, n, n)
        PageHeader.Kind.OPEN -> pluralStringResource(R.plurals.header_open, n, n)
        PageHeader.Kind.CLOSED_IN_14_DAYS -> pluralStringResource(R.plurals.header_closed_14_days, n, n)
        PageHeader.Kind.CLOSED -> pluralStringResource(R.plurals.header_closed, n, n)
        PageHeader.Kind.IN_NOTE -> stringResource(R.string.header_in_note, part.text)
        // The Inbox is wave 2's: said in the spec's English until the phone has it.
        PageHeader.Kind.ITEMS -> PageHeader.say(part)
    }
}

const val PAGE_TITLE_TAG = "page-title"
const val PAGE_SUMMARY_TAG = "page-summary"

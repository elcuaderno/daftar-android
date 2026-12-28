package me.parham1995.notes.ui.render

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import me.parham1995.notes.R
import me.parham1995.notes.markdown.DateKind
import me.parham1995.notes.markdown.MdInline
import me.parham1995.notes.ui.icon.LucideGlyph
import java.time.format.DateTimeFormatter

/** A marked day in a line of text: a small calendar, in the place of the field (`dates-ahead.md`, section 3). */
internal fun dateMarkContent(mark: MdInline.DateMark) =
    InlineTextContent(
        Placeholder(
            width = MARK_EM.em,
            height = MARK_EM.em,
            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
        ),
    ) { DateMark(mark) }

/** The mark: a long press says its label and its day, which is what TalkBack reads for it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateMark(mark: MdInline.DateMark) {
    val day = mark.day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", LocalLocale.current.platformLocale))
    val said =
        stringResource(
            if (mark.kind ==
                DateKind.EXPIRES
            ) {
                R.string.date_mark_expires
            } else {
                R.string.date_mark_yearly
            },
            day,
        )
    val full = listOf(mark.label, said).filter { it.isNotEmpty() }.joinToString("\n")
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(full) } },
        state = rememberTooltipState(),
    ) {
        Box(Modifier.fillMaxSize().semantics { contentDescription = full }, contentAlignment = Alignment.Center) {
            LucideGlyph(
                if (mark.kind == DateKind.EXPIRES) "calendar-clock" else "calendar-heart",
                size = 14.dp,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** The room the mark takes in the line, by its text's size. */
private const val MARK_EM = 1.2

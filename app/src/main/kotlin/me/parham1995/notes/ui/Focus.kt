package me.parham1995.notes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import me.parham1995.notes.R
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaColor
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.ui.icon.LucideGlyph
import me.parham1995.notes.ui.theme.Accents

/** An area's colour as this app's accent of that name (`redesign.md`, section 2.1). */
@Composable
internal fun AreaColor.accent(): Color =
    when (this) {
        AreaColor.RED -> Accents.red
        AreaColor.ORANGE -> Accents.orange
        AreaColor.YELLOW -> Accents.yellow
        AreaColor.GREEN -> Accents.springGreen
        AreaColor.AQUA -> Accents.aqua
        AreaColor.BLUE -> Accents.blue
        AreaColor.PURPLE -> Accents.purple
        AreaColor.PINK -> Accents.pink
        AreaColor.GREY -> Accents.grey
    }

/** An area's badge: its icon in its colour, else a dot in its colour. A folder's logo is the drawer's. */
@Composable
internal fun AreaBadge(area: Area?) {
    val color = area?.color?.accent() ?: Accents.grey
    val icon = area?.icon
    if (icon != null) {
        LucideGlyph(icon, size = 16.dp, tint = color)
    } else {
        Box(Modifier.size(8.dp).background(color, CircleShape))
    }
}

/**
 * The focus as a row of chips (section 6.1): one per area in their order and
 * No area last, scrolling sideways. The selected chip carries a check, and a
 * tap on it clears the focus. Nothing is drawn for a vault with no area.
 */
@Composable
fun FocusChips(
    areas: List<Area>,
    focus: Focus?,
    onFocus: (Focus?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (areas.isEmpty()) return
    val choices: List<Pair<Focus, Area?>> = areas.map { Focus.On(it.id) to it } + (Focus.NoArea to null)
    val noArea = stringResource(R.string.area_none)
    LazyRow(
        modifier.fillMaxWidth().testTag(FOCUS_CHIPS_TAG),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(choices, key = { Focus.said(it.first).orEmpty() }) { (choice, area) ->
            val selected = choice == focus
            FilterChip(
                selected = selected,
                onClick = { onFocus(if (selected) null else choice) },
                label = { Text(area?.name ?: noArea) },
                leadingIcon =
                    if (selected) {
                        { LucideGlyph("check", size = FilterChipDefaults.IconSize) }
                    } else {
                        { AreaBadge(area) }
                    },
            )
        }
    }
}

/**
 * The focus as one chip at the end of a narrowed page's header (section
 * 6.4): the badge, the name and a clear button. TalkBack reads it as
 * `Focus: HatchUp, button, clears the focus`.
 */
@Composable
fun FocusChip(
    area: Area?,
    name: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val said = stringResource(R.string.focus_chip, name)
    val clears = stringResource(R.string.focus_clear)
    InputChip(
        selected = true,
        onClick = onClear,
        label = { Text(name) },
        leadingIcon = { AreaBadge(area) },
        trailingIcon = { LucideGlyph("x", size = 16.dp) },
        modifier =
            modifier.testTag(FOCUS_CHIP_TAG).semantics {
                contentDescription = "$said, $clears"
            },
    )
}

const val FOCUS_CHIPS_TAG = "focus-chips"
const val FOCUS_CHIP_TAG = "focus-chip"

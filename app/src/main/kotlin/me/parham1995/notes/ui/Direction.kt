package me.parham1995.notes.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import me.parham1995.notes.markdown.MdDirection
import me.parham1995.notes.markdown.TextDirection
import me.parham1995.notes.ui.theme.inVazirmatn

/**
 * Lays text out the way it reads.
 *
 * The renderer already does this per block, which is the hard half and the one
 * that matters most. Everywhere else in the app shows lines taken *out* of
 * notes -- a task, a search excerpt, the line a backlink came from -- and those
 * were all laid out left to right regardless of what they said. Of this vault's
 * 2,407 notes, 112 contain Persian and 26 open tasks are written in it.
 *
 * Compose already orders the glyphs within a string correctly; what it cannot
 * guess is the paragraph's base direction, which decides which edge the line
 * starts at and where a trailing full stop lands. That comes from the first
 * strong character, the same rule the renderer uses -- so a Persian sentence
 * with an English word in it stays Persian, rather than flipping on the word.
 *
 * The letters' font is not decided here: Persian ones are set in Vazirmatn
 * wherever they stand ([inPersianFont]).
 */
@Composable
fun AutoDirection(
    text: String,
    content: @Composable () -> Unit,
) {
    val rtl = TextDirection.of(text) == MdDirection.RTL
    CompositionLocalProvider(
        LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
        // The phone's own face, which `inScript()` picks up.
        LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = null),
        content = content,
    )
}

/**
 * A note's words with their Persian letters in Vazirmatn, while the reader
 * asks for it; Latin letters and ASCII digits keep the font of the text they
 * are in. For a text drawn from a string: `RichText` and the editor do it as
 * they style their own.
 */
@Composable
fun String.inPersianFont(): AnnotatedString {
    val text = remember(this) { AnnotatedString(this) }
    return text.inPersianFont()
}

/** The same, for a text with styles of its own. */
@Composable
fun AnnotatedString.inPersianFont(): AnnotatedString {
    val on = LocalReading.current.persianFont
    return remember(this, on) { if (on) inVazirmatn() else this }
}

package me.parham1995.notes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import me.parham1995.notes.markdown.TokenKind

/**
 * naz's `@markup.*` groups, which are what it paints markdown with in the
 * editor.
 *
 * These are copied from `colors/naz.lua` rather than chosen, so a note looks
 * much the same here as it does in nvim: orange bold, aqua links, orange
 * quotes. A heading is the exception: only level 1 keeps its colour, and the
 * others are told by their size and face ([headingColor]), so that the colours
 * left on a page each say something. Where naz defines no group --
 * list markers, for one -- the nearest thing it does define is used, and that
 * is called out below.
 *
 * Those are dark-background colours. [DaylightMarkup] is the same roles in the
 * light scheme's accents: before it existed, a heading on paper was pale
 * yellow on off-white and could barely be read.
 */
internal open class MarkupColors(
    val Heading1: Color,
    val Strong: Color,
    val Italic: Color,
    val Strike: Color,
    val Raw: Color,
    val Link: Color,
    val Math: Color,
    val Quote: Color,
    val ListMarker: Color,
) {
    /**
     * The colour of a heading by its [level]: naz's heading 1 for the first,
     * the page's [text] for 2 to 5, and its [muted] text for 6, which reads
     * as body text does (4.5:1) on every palette's page.
     */
    fun heading(
        level: Int,
        text: Color,
        muted: Color,
    ): Color =
        when {
            level <= 1 -> Heading1
            level <= LAST_IN_TEXT -> text
            else -> muted
        }

    /** The same roles, each colour as [c] has it. */
    fun map(c: (Color) -> Color): MarkupColors =
        MarkupColors(
            Heading1 = c(Heading1),
            Strong = c(Strong),
            Italic = c(Italic),
            Strike = c(Strike),
            Raw = c(Raw),
            Link = c(Link),
            Math = c(Math),
            Quote = c(Quote),
            ListMarker = c(ListMarker),
        )

    private companion object {
        const val LAST_IN_TEXT = 5
    }
}

internal object NazMarkup : MarkupColors(
    // `@markup.heading.1`, for the title and level 1; the levels under it take the text's colour.
    Heading1 = Color(0xFFFFE0A0), // very_light_orange
    // `@markup.strong`
    Strong = Color(0xFFFFB070), // lightorange
    // `@markup.italic`
    Italic = Color(0xFFB8FFD0), // lime_green
    // `@markup.strike`
    Strike = Color(0xFFF5F5F0), // white
    // `@markup.raw` -- inline code and fences
    Raw = Color(0xFFFFD850), // vivid_orange
    // `@markup.link`, `@markup.link.label`, `@markup.link.url`
    Link = Color(0xFF80E5FF), // aqua
    // `@markup.math`
    Math = Color(0xFFF5F5F0), // white
    // `@markup.quote`
    Quote = Color(0xFFFFB040), // orange
    // naz has no `@markup.list`, so markers borrow `Directory` -- the same
    // orange it uses for anything structural.
    ListMarker = Color(0xFFFFB040),
)

/** naz's markdown roles on paper, in the light scheme's darkened accents. */
internal object DaylightMarkup : MarkupColors(
    Heading1 = Daylight.Orange,
    Strong = Daylight.Orange,
    Italic = Daylight.Green,
    Strike = Daylight.Ink,
    Raw = Daylight.Amber,
    Link = Daylight.Teal,
    Math = Daylight.Ink,
    Quote = Daylight.Orange,
    ListMarker = Daylight.Orange,
)

/** naz's markdown roles with their strength capped, for naz, soft. */
internal val NazSoftMarkup: MarkupColors = NazMarkup.map { it.soft() }

/** The colours of code, by what a run of it is. */
internal data class CodeColors(
    private val comment: Color,
    private val string: Color,
    private val number: Color,
    private val keyword: Color,
    private val key: Color,
    private val punctuation: Color,
    private val mark: Color,
) {
    /** The same roles, each colour as [c] has it. */
    fun map(c: (Color) -> Color): CodeColors =
        CodeColors(c(comment), c(string), c(number), c(keyword), c(key), c(punctuation), c(mark))

    fun of(kind: TokenKind): Color =
        when (kind) {
            TokenKind.COMMENT -> comment
            TokenKind.STRING -> string
            TokenKind.NUMBER -> number
            TokenKind.KEYWORD -> keyword
            TokenKind.KEY -> key
            TokenKind.PUNCTUATION -> punctuation
            TokenKind.MARK -> mark
        }
}

/** naz's own groups: the reader's code panel on every page, and the editor's code on both dark ones. */
internal val NazCode =
    CodeColors(
        comment = Naz.Grey,
        string = Naz.Chartreuse,
        number = Naz.Purple,
        keyword = Naz.Aqua,
        key = Naz.Orange,
        punctuation = Naz.WhiteDarker,
        mark = Naz.VividYellow,
    )

/** The same roles on paper, where the editor's code has no dark panel: the desktops' `--code-…` colours. */
internal val DaylightCode =
    CodeColors(
        comment = Daylight.FadedInk,
        string = Color(0xFF527000), // chartreuse, darker than Olive
        number = Daylight.Purple,
        keyword = Daylight.Teal,
        key = Daylight.Orange,
        punctuation = Daylight.FadedInk,
        mark = Daylight.Amber,
    )

/** The code colours of the editor on this scheme. */
internal val ColorScheme.code: CodeColors
    get() = themeColors?.code ?: if (background.luminance() > HALF) DaylightCode else NazCode

/** The markup colours that belong on this scheme's background. */
internal val ColorScheme.markup: MarkupColors
    get() =
        themeColors?.markup ?: when {
            background.luminance() > HALF -> DaylightMarkup
            background == SoftBlack -> NazSoftMarkup
            else -> NazMarkup
        }

/** The colour of a heading of [level] on this scheme's page. */
internal fun ColorScheme.headingColor(level: Int): Color = markup.heading(level, onBackground, onSurfaceVariant)

private const val HALF = 0.5f

/** The markup colours of the theme being drawn. */
internal val Markup: MarkupColors
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.markup

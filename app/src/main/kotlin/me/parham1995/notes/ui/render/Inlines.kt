package me.parham1995.notes.ui.render

import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import me.parham1995.notes.markdown.HighlightColor
import me.parham1995.notes.markdown.MarkdownLinks
import me.parham1995.notes.markdown.MdInline
import me.parham1995.notes.markdown.TextDirection
import me.parham1995.notes.ui.theme.AccentColors
import me.parham1995.notes.ui.theme.ReaderTints
import me.parham1995.notes.ui.theme.Vazirmatn
import me.parham1995.notes.ui.theme.accents
import me.parham1995.notes.ui.theme.legibleOn
import me.parham1995.notes.ui.theme.markup
import me.parham1995.notes.ui.theme.washOver

/** How a tapped link should be handled, decided by the screen rather than here. */
data class InlineActions(
    val onWikiLink: (target: String, heading: String?) -> Unit = { _, _ -> },
    val onExternalLink: (url: String) -> Unit = {},
    /**
     * `[text](destination)` where the destination has no scheme -- another
     * note, a heading, a file. Handed over raw; deciding what it names is the
     * screen's job, because only the screen knows the note it is in.
     */
    val onInternalLink: (destination: String) -> Unit = {},
    /**
     * A link already resolved to the note it names.
     *
     * Separate from [onWikiLink] because a link inside an embedded note is
     * resolved against *that* note's links, not the one on screen: the two
     * rarely link to the same things, and looking a target up in the wrong
     * note's table reports a working link as broken.
     */
    val onNoteLink: (noteId: Long, heading: String?) -> Unit = { _, _ -> },
    /** A link that resolves to nothing, said plainly rather than ignored. */
    val onBrokenLink: (target: String) -> Unit = {},
    /** A `#tag`, by its name without the `#`: list the notes carrying it. */
    val onTag: (tag: String) -> Unit = {},
    /** A footnote's number, by the label it was written with: show what it says. */
    val onFootnote: (label: String) -> Unit = {},
    /**
     * A word a finger was held on: look it up. Null where holding text should
     * only select it -- everywhere but the reader.
     */
    val onDefine: ((word: String) -> Unit)? = null,
    /**
     * A `[[link]]` a finger was held on: show what it points at without
     * leaving the page. Null where a hold on a link should do what a hold on
     * any word does -- inside an embed, whose links are resolved against
     * another note's table.
     */
    val onPreviewLink: ((target: String, heading: String?) -> Unit)? = null,
)

/**
 * Turns inline content into an [AnnotatedString].
 *
 * One string per block, never per document. Links become [LinkAnnotation]s so
 * tapping and text selection can coexist -- a tap handler on the whole block
 * would fight the selection gesture.
 *
 * Maths and a marked day are the exceptions: they cannot be a span, so each is
 * emitted as an inline placeholder and drawn by [RichText].
 */
@Composable
fun List<MdInline>.toAnnotated(
    actions: InlineActions = InlineActions(),
    brokenLinks: Set<String> = emptySet(),
): Pair<AnnotatedString, List<MdInline>> = annotate(this, MaterialTheme.colorScheme, actions, brokenLinks)

/**
 * The same, outside composition, so a caller can remember the result.
 *
 * Building the string walks every inline and allocates every span; doing it on
 * each recomposition -- which a keystroke in the find bar used to cause for
 * every block on screen -- is work thrown away the moment it is done.
 */
internal fun annotate(
    inlines: List<MdInline>,
    colors: ColorScheme,
    actions: InlineActions,
    brokenLinks: Set<String>,
    /** Whether Persian letters are set in Vazirmatn. */
    persianFont: Boolean = true,
): Pair<AnnotatedString, List<MdInline>> {
    val placed = mutableListOf<MdInline>()

    val text =
        buildAnnotatedString {
            appendInlines(this, inlines, colors, actions, brokenLinks, placed, persianFont)
        }
    return text to placed
}

/**
 * [marked] is the highlight's fill as it is seen, inside a highlight: there
 * bold, strike and links keep their own colours toned to read on that fill
 * (`legibleOn`), because their colours were picked for the page, and on
 * paper orange bold on a red highlight read at 2.9:1. A link keeps its hue,
 * the fill gets no text colour of its own (`look.md`, Highlight).
 *
 * [coloured] is true inside bold, italic, strike or a link, which give their words a
 * colour of their own: the page's text colour is toned for a highlight only
 * where nothing inside it has set one, or it would paint over bold's orange.
 */
private fun appendInlines(
    builder: AnnotatedString.Builder,
    nodes: List<MdInline>,
    colors: ColorScheme,
    actions: InlineActions,
    brokenLinks: Set<String>,
    placed: MutableList<MdInline>,
    persianFont: Boolean,
    marked: Color? = null,
    coloured: Boolean = false,
) {
    fun own(color: Color): Color = marked?.let { color.legibleOn(it) } ?: color

    nodes.forEach { node ->
        when (node) {
            is MdInline.Text -> {
                // The page's text inherits its colour, except on a highlight
                // it does not read on (naz, soft's yellow): there it is toned.
                val ink =
                    marked
                        ?.takeUnless { coloured }
                        ?.let { colors.onBackground.legibleOn(it) }
                        ?.takeIf { it != colors.onBackground }
                if (ink == null) {
                    builder.appendWords(node.text, persianFont)
                } else {
                    builder.withStyle(SpanStyle(color = ink)) { appendWords(node.text, persianFont) }
                }
            }

            // @markup.raw
            is MdInline.Code ->
                builder.withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = colors.surfaceVariant,
                        // On its own panel, inside a highlight too; toned to read
                        // there (paper's amber was 4.3:1 on the panel).
                        color = colors.markup.Raw.legibleOn(colors.surfaceVariant),
                        fontStyle = FontStyle.Italic,
                    ),
                ) { append(node.code) }

            // @markup.italic
            is MdInline.Emphasis ->
                // Persian has no slanted letters: there the colour is all that shows it.
                // In bold, strike or a link it takes theirs (look.md in daftar-linux's docs/specs).
                builder.withStyle(
                    SpanStyle(
                        color = if (coloured) Color.Unspecified else own(colors.markup.Italic),
                        fontStyle = FontStyle.Italic,
                    ),
                ) {
                    appendInlines(
                        builder,
                        node.children,
                        colors,
                        actions,
                        brokenLinks,
                        placed,
                        persianFont,
                        marked,
                        coloured = true,
                    )
                }

            // @markup.strong
            is MdInline.Strong ->
                builder.withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = own(colors.markup.Strong))) {
                    appendInlines(
                        builder,
                        node.children,
                        colors,
                        actions,
                        brokenLinks,
                        placed,
                        persianFont,
                        marked,
                        coloured = true,
                    )
                }

            // @markup.strike
            is MdInline.Strikethrough ->
                builder.withStyle(
                    SpanStyle(textDecoration = TextDecoration.LineThrough, color = own(colors.markup.Strike)),
                ) {
                    appendInlines(
                        builder,
                        node.children,
                        colors,
                        actions,
                        brokenLinks,
                        placed,
                        persianFont,
                        marked,
                        coloured = true,
                    )
                }

            is MdInline.Highlight -> {
                val fill = highlightFill(node.color, colors.accents)
                builder.withStyle(SpanStyle(background = fill.copy(alpha = ReaderTints.HIGHLIGHT))) {
                    // A highlight is a tint: what is inside keeps its own colours (look.md in daftar-linux's docs/specs).
                    val seen = fill.washOver(colors.background, ReaderTints.HIGHLIGHT)
                    appendInlines(
                        builder,
                        node.children,
                        colors,
                        actions,
                        brokenLinks,
                        placed,
                        persianFont,
                        seen,
                        coloured,
                    )
                }
            }

            is MdInline.Link -> {
                val link =
                    LinkAnnotation.Clickable(
                        tag = node.destination,
                        styles =
                            TextLinkStyles(
                                SpanStyle(color = own(colors.primary), textDecoration = TextDecoration.Underline),
                            ),
                    ) {
                        // Only a scheme makes it the web. Everything else was
                        // handed to the system as a URL too, and opened nothing.
                        if (MarkdownLinks.isExternal(node.destination)) {
                            actions.onExternalLink(node.destination)
                        } else {
                            actions.onInternalLink(node.destination)
                        }
                    }
                builder.withLink(link) {
                    appendInlines(
                        builder,
                        node.children,
                        colors,
                        actions,
                        brokenLinks,
                        placed,
                        persianFont,
                        marked,
                        coloured = true,
                    )
                }
            }

            is MdInline.WikiLink -> {
                val broken = node.target.isNotEmpty() && node.target in brokenLinks
                val style =
                    if (broken) {
                        // Shown, not hidden: many broken links are deliberate
                        // placeholders in index notes, and seeing them is the
                        // point.
                        SpanStyle(color = colors.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
                    } else {
                        // @markup.link.label, toned on a highlight.
                        SpanStyle(color = own(colors.markup.Link))
                    }
                val link =
                    LinkAnnotation.Clickable(tag = node.target, styles = TextLinkStyles(style)) {
                        actions.onWikiLink(node.target, node.heading)
                    }
                // Marked a second time, for a hold to find: a link's own tag
                // cannot say what kind of link it is.
                val start = builder.length
                builder.withLink(link) { builder.appendWords(node.display, persianFont) }
                builder.addStringAnnotation(PREVIEW_TAG, previewValue(node.target, node.heading), start, builder.length)
            }

            // Drawn as a tag, and a way to every other note carrying it --
            // which is what a tag is for, and all plain text could not do.
            is MdInline.Tag -> {
                val link =
                    LinkAnnotation.Clickable(
                        tag = TAG_PREFIX + node.name,
                        styles =
                            TextLinkStyles(
                                SpanStyle(
                                    color = colors.onSecondaryContainer.legibleOn(colors.secondaryContainer),
                                ),
                            ),
                    ) { actions.onTag(node.name) }
                // Its fill is on a span around the link, where [liftMarks] finds it.
                builder.withStyle(SpanStyle(background = colors.secondaryContainer)) {
                    withLink(link) {
                        append('#')
                        appendWords(node.name, persianFont)
                    }
                }
            }

            // A number set small and high, the way a footnote is read; the
            // note itself is a tap away rather than a scroll to the bottom.
            is MdInline.FootnoteRef -> {
                val link =
                    LinkAnnotation.Clickable(
                        tag = FOOTNOTE_PREFIX + node.label,
                        styles =
                            TextLinkStyles(
                                SpanStyle(
                                    color = colors.primary,
                                    fontSize = 0.75.em,
                                    baselineShift = BaselineShift.Superscript,
                                ),
                            ),
                    ) { actions.onFootnote(node.label) }
                builder.withLink(link) { builder.append(node.number.toString()) }
            }

            is MdInline.InlineMath -> {
                val index = placed.size
                placed += node
                // The placeholder is what inlineContent hangs the rendered
                // formula on; the character itself is never drawn.
                builder.appendInlineContent(PLACED_TAG_PREFIX + index, node.latex)
            }

            // Not its text: a small mark, whose tooltip says the day (`dates-ahead.md`, section 3).
            is MdInline.DateMark -> {
                placed += node
                builder.appendInlineContent(PLACED_TAG_PREFIX + (placed.size - 1))
            }

            MdInline.LineBreak -> builder.append('\n')
            MdInline.SoftBreak -> builder.append(' ')
        }
    }
}

/** Appends [text], its Persian letters in Vazirmatn when [persianFont] is on. */
private fun AnnotatedString.Builder.appendWords(
    text: String,
    persianFont: Boolean,
) {
    val from = length
    append(text)
    if (!persianFont) return
    for (run in TextDirection.arabicRuns(text)) {
        addStyle(SpanStyle(fontFamily = Vazirmatn), from + run.first, from + run.last + 1)
    }
}

internal const val PLACED_TAG_PREFIX = "placed:"

/** Where a `[[link]]` runs in a block's text, so a hold on it can preview it. */
internal const val PREVIEW_TAG = "preview"

private const val PREVIEW_SEPARATOR = '\u001F'

private fun previewValue(
    target: String,
    heading: String?,
): String = if (heading == null) target else "$target$PREVIEW_SEPARATOR$heading"

/** The target and heading [previewValue] packed. */
internal fun previewOf(value: String): Pair<String, String?> =
    value.substringBefore(PREVIEW_SEPARATOR) to value.substringAfter(PREVIEW_SEPARATOR, "").ifEmpty { null }

private const val TAG_PREFIX = "tag:"
private const val FOOTNOTE_PREFIX = "footnote:"

/**
 * The colour under a highlight, from the scheme's own accents, so paper and
 * naz, soft get theirs. It is laid thinly under the text, the way Obsidian
 * washes its highlights -- a translucent fill reads on the dark page and the
 * light one alike, where a solid one would need a text colour picked for each.
 */
internal fun highlightFill(
    color: HighlightColor?,
    accents: AccentColors,
): Color =
    when (color) {
        null -> accents.vividYellow
        HighlightColor.RED -> accents.red
        HighlightColor.ORANGE -> accents.orange
        HighlightColor.YELLOW -> accents.vividYellow
        HighlightColor.GREEN -> accents.springGreen
        HighlightColor.BLUE -> accents.blue
        HighlightColor.PURPLE -> accents.purple
    }

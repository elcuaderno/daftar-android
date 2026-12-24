package me.parham1995.notes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import me.parham1995.notes.data.DarkPalette
import me.parham1995.notes.data.LightPalette
import me.parham1995.notes.markdown.CalloutKind
import me.parham1995.notes.markdown.HighlightColor
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskMeta
import me.parham1995.notes.markdown.TaskTint
import me.parham1995.notes.markdown.TokenKind
import me.parham1995.notes.ui.render.chip
import me.parham1995.notes.ui.render.highlightFill
import me.parham1995.notes.ui.render.markerColor
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Every pair of colours the reader draws text with, measured on the
 * background it is drawn on, in the three palettes: Daylight, naz and naz,
 * soft. The backgrounds are composed as the page composes them -- a
 * callout's title sits on its kind's colour at 10% over the page, a date on
 * its chip's 16%, a highlighted word on 32% -- from [ReaderTints], so a
 * change of a tint is measured here too.
 *
 * Text at body size has to reach WCAG AA's 4.5:1 and an icon or a heading
 * the 3:1 of large text. `ContrastTest` holds the accents to the page
 * itself; this holds what is drawn on the tinted parts.
 */
class ReaderContrastTest {
    private class Palette(
        val name: String,
        val scheme: ColorScheme,
        val accents: AccentColors,
        val markup: MarkupColors,
    )

    private val palettes =
        listOf(
            Palette("light", DaylightScheme, DaylightAccents, DaylightMarkup),
            Palette("dark", NazScheme, NazAccents, NazMarkup),
            Palette("soft", NazSoftScheme, NazSoftAccents, NazSoftMarkup),
        ) +
            (
                DarkPalette.entries.drop(2).map { it.key to it.scheme } +
                    LightPalette.entries.drop(1).map { it.key to it.scheme }
            ).map { (name, scheme) -> Palette(name, scheme, scheme.accents, scheme.markup) }

    @Test
    fun `a callout's title, body and icon read on its panel`() =
        each { p ->
            CalloutKind.entries.forEach { kind ->
                val accent = kind.accent(p.accents)
                val panel = accent.washOver(p.scheme.background, ReaderTints.CALLOUT)
                val title = accent.legibleOn(panel)
                body("${p.name} $kind title", title, panel)
                body("${p.name} $kind body", p.scheme.onBackground, panel)
                large("${p.name} $kind icon", accent, panel)
                sameHue("${p.name} $kind title", title, accent)
            }
        }

    @Test
    fun `a task's date chip reads on its wash`() =
        each { p ->
            listOf("✅", "❌", "⏳", "📅", "🔁", "🛫", "➕").forEach { emoji ->
                val (_, tint, label) = TaskMeta(emoji, "2026-10-03").chip(p.accents)
                val fill = tint.washOver(p.scheme.background, ReaderTints.CHIP)
                body("${p.name} $label date", tint.legibleOn(fill), fill)
                large("${p.name} $label icon", tint, fill)
                sameHue("${p.name} $label date", tint.legibleOn(fill), tint)
            }
        }

    @Test
    fun `highlighted text keeps its colour and reads`() =
        each { p ->
            (HighlightColor.entries + listOf<HighlightColor?>(null)).forEach { colour ->
                val fill = highlightFill(colour, p.accents).washOver(p.scheme.background, ReaderTints.HIGHLIGHT)
                val on = "on ${colour ?: "plain"} highlight"
                body("${p.name} text $on", p.scheme.onBackground.legibleOn(fill), fill)
                // Bold and links keep their hue, toned to the fill as the page tones them.
                mapOf("bold" to p.markup.Strong, "link" to p.markup.Link).forEach { (what, ink) ->
                    body("${p.name} $what $on", ink.legibleOn(fill), fill)
                    sameHue("${p.name} $what $on", ink.legibleOn(fill), ink)
                }
            }
        }

    @Test
    fun `the page's own text colours read on it`() =
        each { p ->
            val page = p.scheme.background
            body("${p.name} text", p.scheme.onBackground, page)
            body("${p.name} bold", p.markup.Strong, page)
            body("${p.name} link", p.markup.Link, page)
            body("${p.name} web link", p.scheme.primary, page)
            body("${p.name} quote", p.markup.Quote, page)
            body("${p.name} broken link", p.scheme.onSurfaceVariant, page)
            body("${p.name} fold hint", p.scheme.onSurfaceVariant, page)
            large("${p.name} list marker", p.markup.ListMarker, page)
            StatusType.entries.forEach { type -> large("${p.name} $type marker", p.scheme.markerColor(type), page) }
            // The editor draws the same box in the same colour.
            val editor = p.scheme.editorLook(size = 16f)
            assertThat(editor.taskColor(TaskTint.DONE)).isEqualTo(p.scheme.markerColor(StatusType.DONE))
            large("${p.name} heading 1", p.scheme.headingColor(1), page)
            (2..6).forEach { level -> body("${p.name} heading $level", p.scheme.headingColor(level), page) }
        }

    @Test
    fun `only a level 1 heading has a colour of its own`() =
        each { p ->
            assertThat(p.scheme.headingColor(1)).isEqualTo(p.markup.Heading1)
            (2..5).forEach { assertThat(p.scheme.headingColor(it)).isEqualTo(p.scheme.onBackground) }
            assertThat(p.scheme.headingColor(6)).isEqualTo(p.scheme.onSurfaceVariant)
        }

    @Test
    fun `inline code, a tag and a table read on their panels`() =
        each { p ->
            body("${p.name} inline code", p.markup.Raw.legibleOn(p.scheme.surfaceVariant), p.scheme.surfaceVariant)
            body(
                "${p.name} tag",
                p.scheme.onSecondaryContainer.legibleOn(p.scheme.secondaryContainer),
                p.scheme.secondaryContainer,
            )
            body("${p.name} table header", p.scheme.onSurface, p.scheme.surfaceVariant)
            body(
                "${p.name} striped row",
                p.scheme.onSurface,
                p.scheme.surfaceVariant.washOver(p.scheme.background, ReaderTints.STRIPE),
            )
        }

    /** A code block is a dark panel on every page, so its colours are measured on that panel alone. */
    @Test
    fun `a code block's colours read on its panel`() {
        each { p ->
            val name = p.name
            val scheme = p.scheme.codePanel
            val panel = scheme.surfaceVariant
            body("$name code", scheme.onSurface, panel)
            body("$name language", scheme.secondary, panel)
            body("$name unknown language", scheme.onSurfaceVariant, panel)
            TokenKind.entries.forEach { kind ->
                body("$name $kind", scheme.code.of(kind), panel)
            }
        }
    }

    /** The editor has no panel under its code, so there the page itself is the ground. */
    @Test
    fun `the editor's code colours read on the page`() =
        each { p ->
            TokenKind.entries.forEach { body("${p.name} $it", p.scheme.code.of(it), p.scheme.background) }
        }

    @Test
    fun `a colour that already reads is left as it is`() {
        val ink = DaylightScheme.onBackground
        assertThat(ink.legibleOn(DaylightScheme.background)).isEqualTo(ink)
    }

    @Test
    fun `a tone is moved toward the far end of the background`() {
        val paper = DaylightScheme.background
        val olive = DaylightAccents.chartreuse
        val panel = olive.washOver(paper, ReaderTints.CALLOUT)
        assertThat(Contrast.ratio(olive, panel)).isLessThan(Contrast.BODY)
        val toned = olive.legibleOn(panel)
        assertThat(Contrast.ratio(toned, panel)).isAtLeast(Contrast.BODY)
        assertThat(toned.lightness()).isLessThan(olive.lightness())
    }

    private fun each(check: (Palette) -> Unit) = palettes.forEach(check)

    private fun body(
        what: String,
        ink: Color,
        background: Color,
    ) = assertWithMessage(what).that(Contrast.ratio(ink, background)).isAtLeast(Contrast.BODY)

    private fun large(
        what: String,
        ink: Color,
        background: Color,
    ) = assertWithMessage(what).that(Contrast.ratio(ink, background)).isAtLeast(Contrast.LARGE)

    /**
     * The tone moved, the hue did not: within 0.15 radian (about 9 degrees)
     * in OKLab, the room a bright red needs as it is held to sRGB's gamut.
     */
    private fun sameHue(
        what: String,
        toned: Color,
        original: Color,
    ) {
        val (_, a1, b1) = SoftPalette.oklab(toned.toArgb() and RGB)
        val (_, a0, b0) = SoftPalette.oklab(original.toArgb() and RGB)
        // A grey has no hue to keep.
        if (a0 * a0 + b0 * b0 < GREY * GREY) return
        var turn = abs(atan2(b1, a1) - atan2(b0, a0))
        if (turn > PI) turn = 2 * PI - turn
        assertWithMessage("$what keeps its hue").that(turn).isLessThan(HUE_SLACK)
    }

    private fun Color.lightness(): Double = SoftPalette.oklab(toArgb() and RGB).first

    private companion object {
        const val RGB = 0xFFFFFF
        const val GREY = 0.02
        const val HUE_SLACK = 0.15
    }
}

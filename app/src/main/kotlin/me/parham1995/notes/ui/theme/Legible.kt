package me.parham1995.notes.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/**
 * WCAG's contrast floors: [BODY] for text at body size, [LARGE] for large or
 * bold text and for an icon that carries meaning.
 */
internal object Contrast {
    const val BODY = 4.5f
    const val LARGE = 3f

    /** WCAG's contrast ratio of two opaque colours, from 1 to 21. */
    fun ratio(
        a: Color,
        b: Color,
    ): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + GLARE) / (dark + GLARE)
    }

    private const val GLARE = 0.05f
}

/**
 * How strongly the reader washes a colour under the text it marks: a
 * callout's panel and its hairline, a date chip, a highlight and a table's
 * stripe (`look.md` in daftar-linux's `docs/specs/`). One place, so the
 * contrast tests compute the same backgrounds the page draws.
 */
internal object ReaderTints {
    /** A callout's panel: its kind's colour at 10%. */
    const val CALLOUT = 0.10f

    /** A callout's hairline: its kind's colour at 26%. */
    const val CALLOUT_HAIRLINE = 0.26f

    /** A task's date chip: its colour at 16%. */
    const val CHIP = 0.16f

    /** A highlight: its colour at 32%, under text that keeps its own colours. */
    const val HIGHLIGHT = 0.32f

    /** Every second row of a table: the panel colour at 35%. */
    const val STRIPE = 0.35f
}

/** This colour at [alpha] laid over [background]: what the eye sees. */
internal fun Color.washOver(
    background: Color,
    alpha: Float,
): Color = copy(alpha = alpha).compositeOver(background)

/**
 * This colour with its lightness moved, in OKLab, until it reads on
 * [background] at [minimum]: darker on a light background, lighter on a dark
 * one. Its hue stays, and its strength as far as sRGB allows, so a warning's
 * title is still the warning's orange; a colour that already reads is
 * returned as it is.
 *
 * naz's accents were picked for `#323232` and Daylight's for paper, and both
 * read there; a callout's title or a chip's date sits on a wash of its own
 * colour, which is a little closer to it, and some fell under 4.5:1 there.
 */
internal fun Color.legibleOn(
    background: Color,
    minimum: Float = Contrast.BODY,
): Color {
    if (Contrast.ratio(this, background) >= minimum) return this
    val (lightness, a, b) = SoftPalette.oklab(toArgb() and RGB)
    val step = if (background.luminance() > MIDDLE) -STEP else STEP
    var l = lightness
    var strength = 1.0
    while (l in 0.0..1.0) {
        l += step
        // Near black or white a strong colour leaves sRGB, and holding each
        // channel to it would turn the hue; its strength gives way instead.
        while (strength > 0 && !SoftPalette.inGamut(l, a * strength, b * strength)) strength -= STEP
        val moved = Color(OPAQUE or SoftPalette.srgb(l.coerceIn(0.0, 1.0), a * strength, b * strength).toLong())
        if (Contrast.ratio(moved, background) >= minimum) return moved.copy(alpha = alpha)
    }
    return if (step < 0) Color.Black else Color.White
}

private const val RGB = 0xFFFFFF
private const val OPAQUE = 0xFF000000L
private const val STEP = 0.005
private const val MIDDLE = 0.18f

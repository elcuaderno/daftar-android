package me.parham1995.notes.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * Typography for reading prose rather than for a settings screen.
 *
 * Material's defaults are tuned for interface labels; long-form markdown needs
 * more room between lines and a heading scale with real separation between
 * levels, or a note reads as one undifferentiated block. The sizes sit a step
 * under Material's own -- 15sp body rather than 16 -- because a phone held at
 * reading distance fits more of a note that way without anything feeling small,
 * and the reader's text-size setting is there for anyone who wants it larger. Line heights sit near
 * 1.5x, which is the usual comfortable range for body text, and headings trim
 * the extra leading so they sit tight to the paragraph they introduce.
 */
private val Reading =
    LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )

internal val NazTypography =
    Typography().run {
        copy(
            headlineMedium =
                headlineMedium.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                ),
            headlineSmall =
                headlineSmall.copy(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                ),
            titleLarge =
                titleLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            titleMedium =
                titleMedium.copy(
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            titleSmall =
                titleSmall.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            bodyLarge = body(bodyLarge, 15.sp, 23.sp),
            bodyMedium = body(bodyMedium, 14.sp, 21.sp),
            bodySmall = body(bodySmall, 12.sp, 18.sp),
            // Material's labels, a half step down to sit with the body above.
            labelLarge = labelLarge.copy(fontSize = 13.sp, lineHeight = 18.sp),
            labelMedium = labelMedium.copy(fontSize = 11.5.sp, lineHeight = 16.sp),
            labelSmall = labelSmall.copy(fontSize = 10.5.sp, lineHeight = 15.sp),
        )
    }

private fun body(
    base: TextStyle,
    size: androidx.compose.ui.unit.TextUnit,
    height: androidx.compose.ui.unit.TextUnit,
) = base.copy(fontSize = size, lineHeight = height, lineHeightStyle = Reading)

/**
 * The reader's measures (`look.md` in daftar-linux's `docs/specs/`, Text and
 * Headings): a line 1.65 times the text, 2 times for a right-to-left block,
 * whose letters reach higher and lower; headings by one weight, 650, and by
 * their size in em of the body, 600 for levels 5 and 6.
 *
 * The phone's body stays a step under the desktops' 16, at [NazTypography]'s
 * `bodyLarge`; the ratios are theirs, so a note keeps its rhythm everywhere.
 */
internal object ReaderType {
    const val LINE = 1.65f
    const val RTL_LINE = 2f

    /** A heading's line, tighter than prose: it belongs to the text under it. */
    const val HEADING_LINE = 1.3f

    /** Headings 1 to 6, in em of the body. */
    val HEADING_SIZES = listOf(1.6f, 1.35f, 1.12f, 1f, 1f, 0.875f)

    val HEADING_WEIGHT = FontWeight(650)
    val SMALL_HEADING_WEIGHT = FontWeight.SemiBold

    /** Room between two blocks of a note, in em of the body. */
    const val BLOCK_GAP = 0.8f

    /** [body] as the reader sets its prose, for a block read [rtl] or not. */
    fun prose(
        body: TextStyle,
        rtl: Boolean,
    ): TextStyle =
        body.copy(
            lineHeight = body.fontSize * if (rtl) RTL_LINE else LINE,
            // Material's half point of tracking is for labels; prose reads
            // closer, as it does on the desktops' page.
            letterSpacing = 0.sp,
        )

    /** Heading [level] (1 to 6) against [body]. */
    fun heading(
        body: TextStyle,
        level: Int,
    ): TextStyle {
        val size = body.fontSize * HEADING_SIZES[(level - 1).coerceIn(0, HEADING_SIZES.lastIndex)]
        return body.copy(
            fontSize = size,
            lineHeight = size * HEADING_LINE,
            fontWeight = if (level >= SMALL_LEVEL) SMALL_HEADING_WEIGHT else HEADING_WEIGHT,
            letterSpacing = 0.sp,
        )
    }

    private const val SMALL_LEVEL = 5
}

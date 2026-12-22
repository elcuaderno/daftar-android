package me.parham1995.notes.ui.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A colour behind a run of text: a highlight, a tag or inline code, with [corner] at each end. */
internal data class TextMark(
    val start: Int,
    val end: Int,
    val color: Color,
    val corner: Dp,
)

/** A text to draw, and the marks to paint behind it with [drawTextMarks]. */
internal class MarkedText(
    val text: AnnotatedString,
    val marks: List<TextMark>,
)

/**
 * Takes the backgrounds of this text's spans out of it, to be painted behind
 * it with round corners (`look.md` in daftar-linux's `docs/specs/`): a span's
 * own background is a square box as high as the line. Everything else of a
 * span stays on the text.
 */
internal fun AnnotatedString.liftMarks(): MarkedText {
    val marks =
        spanStyles.filter { it.item.isMark() && it.start < it.end }.map {
            val corner = if (it.item.fontFamily == FontFamily.Monospace) CODE_CORNER else MARK_CORNER
            TextMark(it.start, it.end, it.item.background, corner)
        }
    if (marks.isEmpty()) return MarkedText(this, marks)
    val text =
        mapAnnotations { range ->
            val style = range.item as? SpanStyle
            if (style != null && style.isMark()) {
                AnnotatedString.Range(style.copy(background = Color.Unspecified), range.start, range.end, range.tag)
            } else {
                range
            }
        }
    return MarkedText(text, marks)
}

private fun SpanStyle.isMark() = background != Color.Unspecified && background != Color.Transparent

/**
 * The boxes [start] until [end] of this layout is seen in, one for each run
 * of letters that stand together: a range that wraps has one on each line,
 * and one that mixes directions can have two on a line. A character with no
 * width, such as a hidden mark, makes none.
 */
internal fun TextLayoutResult.fragments(
    start: Int,
    end: Int,
): List<Fragment> {
    val out = ArrayList<Fragment>()
    val last = minOf(end, layoutInput.text.length)
    if (start >= last) return out
    for (line in getLineForOffset(start)..getLineForOffset(last - 1)) {
        val from = maxOf(start, getLineStart(line))
        // Not the space a line was broken at, which is past the line's edge.
        val to = minOf(last, getLineEnd(line, visibleEnd = true))
        val boxes =
            (from until to).map(::getBoundingBox).filter { it.width > 0f }.sortedBy { it.left }
        var left = Float.NaN
        var right = Float.NaN
        for (box in boxes) {
            if (!left.isNaN() && box.left <= right + JOIN_PX) {
                right = maxOf(right, box.right)
            } else {
                if (!left.isNaN()) out += Fragment(line, left, right)
                left = box.left
                right = box.right
            }
        }
        if (!left.isNaN()) out += Fragment(line, left, right)
    }
    return out
}

/** One box of [fragments]: its line, and its sides. */
internal data class Fragment(
    val line: Int,
    val left: Float,
    val right: Float,
)

/** Where [mark] is painted: each fragment as high as its letters, whose size on a line is [em] in pixels. */
internal fun TextLayoutResult.markRects(
    mark: TextMark,
    side: Float,
    em: (line: Int) -> Float,
): List<Rect> =
    fragments(mark.start, mark.end).map {
        val baseline = getLineBaseline(it.line)
        val size = em(it.line)
        Rect(it.left - side, baseline - ABOVE_EM * size, it.right + side, baseline + BELOW_EM * size)
    }

/** Paints [marks] behind the text of [layout], the outer of two before the inner. */
internal fun DrawScope.drawTextMarks(
    layout: TextLayoutResult,
    marks: List<TextMark>,
    em: (line: Int) -> Float,
) {
    for (mark in marks.sortedByDescending { it.end - it.start }) {
        for (rect in layout.markRects(mark, SIDE.toPx(), em)) {
            drawRoundRect(
                color = mark.color,
                topLeft = Offset(rect.left, rect.top),
                size = Size(rect.width, rect.height),
                cornerRadius = CornerRadius(mark.corner.toPx()),
            )
        }
    }
}

/** `look.md`: 6 px on a tag, and on a highlight; 5 px on inline code. */
private val MARK_CORNER = 6.dp
private val CODE_CORNER = 5.dp

/** The room at each side of the letters, less than a space so two marks side by side stay two. */
private val SIDE = 2.dp

/** How far a mark goes over and under the baseline, in em: a Persian letter's reach, and less than a line. */
private const val ABOVE_EM = 1.08f
private const val BELOW_EM = 0.42f

/** Letters set side by side can be a fraction of a pixel apart. */
private const val JOIN_PX = 1f

package me.parham1995.notes.feature.editor

import me.parham1995.notes.markdown.CodeToken
import me.parham1995.notes.markdown.EditorDocument
import me.parham1995.notes.markdown.EditorLine
import me.parham1995.notes.markdown.EditorLineKind
import me.parham1995.notes.ui.render.CodeHighlighter

/**
 * The colours of the code blocks of a note being written: the reader's, from
 * the reader's own highlighter (`look.md` in daftar-linux's `docs/specs/`,
 * "Code block").
 *
 * A block is coloured whole, so a comment that opens on one line colours the
 * lines under it. One of more than [LONGEST] letters is coloured a line at a
 * time, or each key in it would read all of it. What was found is kept on the
 * lines ([EditorLine.code]), and a block none of whose lines changed is not
 * read again.
 */
internal object EditorCode {
    /** The longest block coloured whole, in letters. */
    const val LONGEST = 8_000

    /** Kept on a block's opening fence: the lines it was coloured with. */
    private class Block(
        val lines: List<EditorLine>,
    )

    /** Kept on a line of code: its colours, at their places in the line. */
    private class Colours(
        val tokens: List<CodeToken>,
        /** The language, when the line was coloured alone. */
        val alone: String?,
    )

    /** The colours of [line], the same list while they are the same. */
    fun of(line: EditorLine): List<CodeToken> = (line.code as? Colours)?.tokens ?: emptyList()

    /** Colours the blocks of [document] that changed since the last time. */
    fun colour(document: EditorDocument) {
        var index = 0
        while (index < document.size) {
            val fence = document.line(index++)
            val language = fence.language ?: continue
            val first = index
            while (index < document.size && document.line(index).kind == EditorLineKind.CODE) index++
            if (!unchanged(fence, document, first, index)) {
                val lines = (first until index).map(document::line)
                colour(document, first, lines, language)
                fence.code = Block(lines)
            }
        }
    }

    private fun unchanged(
        fence: EditorLine,
        document: EditorDocument,
        first: Int,
        end: Int,
    ): Boolean {
        val lines = (fence.code as? Block)?.lines ?: return false
        return lines.size == end - first && lines.indices.all { lines[it] === document.line(first + it) }
    }

    private fun colour(
        document: EditorDocument,
        first: Int,
        lines: List<EditorLine>,
        language: String,
    ) {
        // The `>` of a block in a quote is no code.
        val code =
            lines.mapIndexed { at, line ->
                val start = document.start(first + at)
                document.text.substring(start + indent(line), start + line.length)
            }
        if (code.sumOf { it.length + 1 } > LONGEST) {
            lines.forEachIndexed { at, line ->
                if ((line.code as? Colours)?.alone != language) {
                    keep(line, CodeHighlighter.tokens(code[at], language).map { it.moved(indent(line)) }, language)
                }
            }
            return
        }
        val found = List(lines.size) { ArrayList<CodeToken>() }
        val starts = IntArray(lines.size)
        for (at in 1 until lines.size) starts[at] = starts[at - 1] + code[at - 1].length + 1
        for (token in CodeHighlighter.tokens(code.joinToString("\n"), language)) {
            var at = starts.binarySearch(token.start).let { if (it < 0) -it - 2 else it }
            while (at < lines.size && starts[at] < token.end) {
                val from = maxOf(token.start - starts[at], 0)
                val to = minOf(token.end - starts[at], code[at].length)
                if (from < to) found[at] += CodeToken(from, to, token.kind).moved(indent(lines[at]))
                at++
            }
        }
        lines.forEachIndexed { at, line -> keep(line, found[at], null) }
    }

    /** Where the code of [line] starts: after the `>` of its quote. */
    private fun indent(line: EditorLine): Int = line.lineMarks.lastOrNull()?.end ?: 0

    private fun CodeToken.moved(by: Int) = if (by == 0) this else copy(start = start + by, end = end + by)

    /** Keeps [tokens] on [line], as the list it has when they are the same: a line whose list is the same is not made again. */
    private fun keep(
        line: EditorLine,
        tokens: List<CodeToken>,
        alone: String?,
    ) {
        line.code = Colours(of(line).takeIf { it == tokens } ?: tokens, alone)
    }
}

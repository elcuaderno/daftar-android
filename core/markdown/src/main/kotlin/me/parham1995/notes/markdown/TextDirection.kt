package me.parham1995.notes.markdown

/**
 * Per-block text direction, from the first strong character.
 *
 * Direction has to be detected rather than declared: only a handful of notes in
 * a mixed vault set `direction: rtl` in front matter, while many more simply
 * contain Persian. Detecting per block also handles the common real shape --
 * a Persian paragraph followed by a Latin code block in the same note.
 */
object TextDirection {
    fun of(text: String): MdDirection {
        for (ch in text) {
            when {
                isRtl(ch) -> return MdDirection.RTL
                isStrongLtr(ch) -> return MdDirection.LTR
            }
        }
        return MdDirection.LTR
    }

    /** True when any part of [text] is right-to-left, for the note-level flag. */
    fun containsRtl(text: String): Boolean = text.any { isRtl(it) }

    /**
     * The runs of Arabic script in [text], Persian among it: from an Arabic
     * letter, mark or digit to the last one before a character of another
     * script. The spaces and the joiners between two of them are in the run,
     * so a sentence is one run; ASCII digits and punctuation never are.
     *
     * For setting that script in a font of its own while the rest of the line
     * keeps its own (Hebrew is not Arabic, and stays with the rest).
     */
    fun arabicRuns(text: CharSequence): List<IntRange> {
        var runs: ArrayList<IntRange>? = null
        var start = -1
        var last = -1
        for (i in text.indices) {
            val ch = text[i]
            when {
                isArabic(ch) -> {
                    if (start < 0) start = i
                    last = i
                }
                start >= 0 && !isBetweenWords(ch) -> {
                    runs = (runs ?: ArrayList()).also { it += start..last }
                    start = -1
                }
            }
        }
        if (start >= 0) runs = (runs ?: ArrayList()).also { it += start..last }
        return runs ?: emptyList()
    }

    private fun isArabic(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0600..0x06FF ||
            code in 0x0750..0x077F ||
            code in 0x08A0..0x08FF ||
            code in 0xFB50..0xFDFF ||
            code in 0xFE70..0xFEFC
    }

    /** A space, or one of the marks that join, part or turn letters and are not seen. */
    private fun isBetweenWords(ch: Char): Boolean = ch == ' ' || ch == '\u00A0' || ch.code in 0x200C..0x200F

    private fun isRtl(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0590..0x05FF ||
            // Hebrew
            code in 0x0600..0x06FF ||
            // Arabic, and Persian with it
            code in 0x0700..0x074F ||
            // Syriac
            code in 0x0750..0x077F ||
            // Arabic supplement
            code in 0x08A0..0x08FF ||
            // Arabic extended-A
            code in 0xFB1D..0xFDFF ||
            // presentation forms
            code in 0xFE70..0xFEFF
    }

    private fun isStrongLtr(ch: Char): Boolean = ch.isLetter() && !isRtl(ch)
}

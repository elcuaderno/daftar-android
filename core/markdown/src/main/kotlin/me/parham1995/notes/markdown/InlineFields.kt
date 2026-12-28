package me.parham1995.notes.markdown

/**
 * A task's inline fields: Dataview-style `[key:: value]` in the description,
 * after the text and before the Tasks plugin's emoji, so the plugin still
 * reads the line as it always did. Three keys are read: `reason` (why it was
 * cancelled, or what it is waiting on), `waiting` (who owes the next step)
 * and `epic` (the epic it belongs to when its place does not say):
 *
 * ```markdown
 * - [w] Release to production [reason:: staging first] [waiting:: Alireza] [epic:: [[Staff Panel]]] ⏳ 2026-12-02
 * ```
 *
 * Daftar for Linux and the Mac read and write them by the same rules,
 * `work-items.md` (section 3.1) and `task-reasons-and-statuses.md` in
 * daftar-linux's `docs/specs/`.
 */
object InlineFields {
    const val REASON = "reason"
    const val WAITING = "waiting"
    const val EPIC = "epic"

    /** The keys, in the order they are written. */
    val KEYS = listOf(REASON, WAITING, EPIC)

    /** A description with its fields taken out. */
    data class Split(
        /** The description without the fields, the spaces around each folded into one, trimmed. */
        val text: String,
        /** Each key's value, trimmed; a key with none or an empty one is not here. */
        val values: Map<String, String> = emptyMap(),
        /** Where each field taken out stood in the description, brackets and all, in order. */
        val ranges: List<IntRange> = emptyList(),
    ) {
        val reason: String? get() = values[REASON]
        val waiting: String? get() = values[WAITING]
        val epic: String? get() = values[EPIC]
    }

    /**
     * The fields of [description] and the description without them. For
     * each key the first field with it is its value, and a later one with
     * the same key stays text. A value runs to the `]` that balances the
     * field's own `[`, so a `[[wikilink]]` or a `[label](link)` inside it is
     * part of it; a field that never closes is text.
     */
    fun split(description: String): Split {
        val found = fieldRanges(description)
        if (found.isEmpty()) return Split(description.trim())
        val values = LinkedHashMap<String, String>()
        found.forEach { (key, range, valueStart) ->
            description
                .substring(valueStart, range.last)
                .trim()
                .takeIf { it.isNotEmpty() }
                ?.let { values[key] = it }
        }
        var text = description.substring(0, found.first().range.first)
        found.forEachIndexed { index, field ->
            val next = found.getOrNull(index + 1)?.range?.first ?: description.length
            text = fold(text, description.substring(field.range.last + 1, next))
        }
        return Split(text.trim(), values, found.map { it.range })
    }

    /**
     * [value] as it can be written: trimmed, its line breaks and tabs single
     * spaces, and its square brackets turned round when they do not balance --
     * one stray `]` would close the field early. Null when nothing is left,
     * which is what removes a field.
     */
    fun clean(value: String?): String? {
        val flat = value.orEmpty().replace(BREAKS, " ").trim()
        if (flat.isEmpty()) return null
        return if (balanced(flat)) flat else flat.replace('[', '(').replace(']', ')')
    }

    /** The field of [key] for [value], or null when it says nothing. */
    fun field(
        key: String,
        value: String?,
    ): String? = clean(value)?.let { "[$key:: $it]" }

    /**
     * [text] -- a task's description, no signifiers -- with the fields in
     * [changes] set (a null or blank value takes the field off) and the
     * others kept: every field is written after the text, one space apart,
     * in the order of [KEYS], whatever order it was read in. A later field
     * with one of the keys, text when read, goes too: written after it the
     * value would come second and the later one be read back, and with its
     * key cleared the later one would be read as the value. [text] as it is
     * when it has no field and none is added.
     */
    fun written(
        text: String,
        changes: Map<String, String?>,
    ): String {
        val split = split(text)
        val values = KEYS.associateWith { key -> if (key in changes) clean(changes[key]) else split.values[key] }
        if (split.ranges.isEmpty() && values.values.all { it == null }) return text
        val fields = KEYS.mapNotNull { key -> field(key, values[key]) }
        return (listOf(stripped(split.text)) + fields).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** [text] with every field of the keys taken out, a later one with the same key too. */
    private fun stripped(text: String): String {
        val found = fieldRanges(text, every = true)
        if (found.isEmpty()) return text
        var out = text.substring(0, found.first().range.first)
        found.forEachIndexed { index, field ->
            val next = found.getOrNull(index + 1)?.range?.first ?: text.length
            out = fold(out, text.substring(field.range.last + 1, next))
        }
        return out.trim()
    }

    /**
     * The same split over a task's first paragraph as the parser built it:
     * the inlines without the fields, and their values. A `[[wikilink]]` in
     * a value is its own inline by then, so it counts as one balanced piece
     * and is written back into the value as it was.
     */
    internal fun extract(inlines: List<MdInline>): Pair<List<MdInline>, Map<String, String>> {
        // Each inline that is not text stands for one character the scan
        // treats as balanced, so the string rule finds the same fields.
        val pieces = mutableListOf<Any>()
        val flat = StringBuilder()
        inlines.forEach { node ->
            if (node is MdInline.Text) {
                node.text.forEach {
                    pieces += it
                    flat.append(it)
                }
            } else {
                pieces += node
                flat.append(ATOM)
            }
        }
        val found = fieldRanges(flat.toString())
        if (found.isEmpty()) return inlines to emptyMap()
        val values = LinkedHashMap<String, String>()
        found.forEach { (key, range, valueStart) ->
            val value = pieces.subList(valueStart, range.last).joinToString("") { written(it) }.trim()
            if (value.isNotEmpty()) values[key] = value
        }
        var kept: List<Any> = pieces.subList(0, found.first().range.first).toList()
        found.forEachIndexed { index, field ->
            val next = found.getOrNull(index + 1)?.range?.first ?: pieces.size
            kept = joined(kept, pieces.subList(field.range.last + 1, next))
        }
        return inlines(kept.trimmedPieces(end = false).trimmedPieces(end = true)) to values
    }

    /**
     * Whether [extract] cuts [inlines] where a scan of the line as written
     * does: every inline that is not text has brackets that balance and no
     * field's opening in it, so the scan of the line reads it as one
     * balanced piece too. A `]` in a code span closes a field in the line,
     * and a field inside emphasis is one there, and [extract] sees neither.
     */
    internal fun cutsAsWritten(inlines: List<MdInline>): Boolean =
        inlines.all { node ->
            node is MdInline.Text || source(node).let { balanced(it) && !OPENING.containsMatchIn(it) }
        }

    /** One field found: its key, where it stands, and where its value starts. */
    private data class Found(
        val key: String,
        val range: IntRange,
        val valueStart: Int,
    )

    /**
     * The fields to take out of [text], in order: for each key the first
     * that closes. A later field of a key already found, and whatever it
     * holds, stays text, unless [every] asks for those too.
     */
    private fun fieldRanges(
        text: String,
        every: Boolean = false,
    ): List<Found> {
        val out = mutableListOf<Found>()
        val seen = mutableSetOf<String>()
        var from = 0
        while (from < text.length) {
            val match = OPENING.find(text, from) ?: break
            val close = closing(text, match.range.first)
            if (close == null) {
                from = match.range.last + 1
                continue
            }
            val key = match.groupValues[1].lowercase()
            if (seen.add(key) || every) out += Found(key, match.range.first..close, match.range.last + 1)
            from = close + 1
        }
        return out
    }

    /** Two runs of pieces joined with one space where a field was taken out. */
    private fun joined(
        before: List<Any>,
        after: List<Any>,
    ): List<Any> {
        val left = before.trimmedPieces(end = true)
        val right = after.trimmedPieces(end = false)
        return if (left.isNotEmpty() && right.isNotEmpty()) left + ' ' + right else left + right
    }

    private fun List<Any>.trimmedPieces(end: Boolean): List<Any> {
        var from = 0
        var to = size
        if (end) {
            while (to > 0 && (this[to - 1] as? Char)?.isWhitespace() == true) to--
        } else {
            while (from < to && (this[from] as? Char)?.isWhitespace() == true) from++
        }
        return subList(from, to)
    }

    /** Pieces back as inlines: each run of characters one text. */
    private fun inlines(pieces: List<Any>): List<MdInline> {
        val out = mutableListOf<MdInline>()
        val run = StringBuilder()
        pieces.forEach { piece ->
            if (piece is Char) {
                run.append(piece)
            } else {
                if (run.isNotEmpty()) out += MdInline.Text(run.toString())
                run.clear()
                out += piece as MdInline
            }
        }
        if (run.isNotEmpty()) out += MdInline.Text(run.toString())
        return out
    }

    private fun written(piece: Any): String = if (piece is Char) piece.toString() else source(piece as MdInline)

    /** [nodes] written back as markdown, each as [source] has it. */
    internal fun source(nodes: List<MdInline>): String = nodes.joinToString("") { source(it) }

    /** An inline written back as markdown, near enough to read as the value. */
    private fun source(node: MdInline): String =
        when (node) {
            is MdInline.Text -> node.text
            is MdInline.Code -> "`" + node.code + "`"
            is MdInline.WikiLink ->
                buildString {
                    append("[[").append(node.target)
                    node.heading?.let { append('#').append(it) }
                    node.alias?.let { append('|').append(it) }
                    append("]]")
                }
            is MdInline.Link -> "[" + node.children.joinToString("") { source(it) } + "](" + node.destination + ")"
            is MdInline.Emphasis -> "*" + node.children.joinToString("") { source(it) } + "*"
            is MdInline.Strong -> "**" + node.children.joinToString("") { source(it) } + "**"
            is MdInline.Strikethrough -> "~~" + node.children.joinToString("") { source(it) } + "~~"
            is MdInline.Highlight -> "==" + node.children.joinToString("") { source(it) } + "=="
            is MdInline.Tag -> "#" + node.name
            is MdInline.InlineMath -> "$" + node.latex + "$"
            is MdInline.FootnoteRef -> ""
            is MdInline.DateMark -> node.source
            MdInline.LineBreak, MdInline.SoftBreak -> " "
        }

    /** The index of the `]` that closes the `[` at [open], or null. */
    internal fun closing(
        text: String,
        open: Int,
    ): Int? {
        var depth = 0
        for (i in open until text.length) {
            when (text[i]) {
                '[' -> depth++
                ']' -> if (--depth == 0) return i
            }
        }
        return null
    }

    private fun balanced(text: String): Boolean {
        var depth = 0
        text.forEach { c ->
            if (c == '[') depth++
            if (c == ']' && --depth < 0) return false
        }
        return depth == 0
    }

    /** Two halves of a description joined where something was taken out of it. */
    internal fun fold(
        before: String,
        after: String,
    ): String =
        when {
            before.isBlank() -> after.trim()
            after.isBlank() -> before.trim()
            else -> before.trimEnd() + " " + after.trimStart()
        }

    /**
     * `[reason::`, `[waiting::`, `[epic::`, any case: the name straight
     * after the bracket, with space allowed only before the `::`, as Linux
     * and the Mac read it (`task-reasons-and-statuses.md`, section 1).
     */
    private val OPENING = Regex("""\[(reason|waiting|epic)[ \t]*::""", RegexOption.IGNORE_CASE)

    private val BREAKS = Regex("""[\r\n\t]+""")

    /** What an inline that is not text stands for in the scan: no bracket, no space. */
    private const val ATOM = '￼'
}

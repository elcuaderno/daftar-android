package me.parham1995.notes.markdown

/**
 * Strips the Obsidian Tasks plugin's trailing emoji metadata off a task line.
 *
 * These pairs are dense in a task-heavy vault -- thousands of them -- and left
 * in the text they render as a wall of emoji and dates at the end of every
 * line. Pulled out, they become chips and the task line reads as the sentence
 * it was written as.
 */
object TaskMetadata {
    /** The plugin's own symbols, with what each one means. */
    private val SYMBOLS =
        mapOf(
            "✅" to "done",
            "➕" to "created",
            "⏳" to "scheduled",
            "❌" to "cancelled",
            "📅" to "due",
            "🔁" to "recurring",
            "🏁" to "onCompletion",
            "⛔" to "blocked",
            "🛫" to "start",
            "🆔" to "id",
            "🔺" to "priority",
            "⏫" to "priority",
            "🔼" to "priority",
            "🔽" to "priority",
            "⏬" to "priority",
        )

    /**
     * What a symbol means, or null when it is not one of the plugin's.
     *
     * Exposed because a chip only needs the symbol, but anything that wants to
     * *use* a date -- sorting by it, deciding a task is overdue -- has to know
     * which of the seven dates on a line it is looking at.
     */
    fun meaningOf(symbol: String): String? = SYMBOLS[symbol]

    data class Result(
        val text: String,
        val meta: List<TaskMeta>,
    )

    /** The kinds whose value is a date and nothing else. */
    private val DATED = setOf("created", "start", "scheduled", "due", "done", "cancelled")

    /**
     * The sentence and its metadata, in the order written. An emoji with
     * prose after it is part of the sentence, as is a second field of a kind
     * already found, so nothing on the line is dropped; Linux's and the
     * Mac's `TaskMetadata` read it the same way.
     */
    fun split(line: String): Result {
        var remaining = line
        val found = mutableListOf<TaskMeta>()
        val kinds = mutableSetOf<String>()

        // Work from the right: the metadata is always a suffix, and taking the
        // last symbol each time keeps pairs in source order once reversed.
        while (true) {
            val last =
                SYMBOLS.keys
                    .mapNotNull { symbol ->
                        val index = remaining.lastIndexOf(symbol)
                        if (index >= 0) symbol to index else null
                    }.maxByOrNull { it.second } ?: break

            val (symbol, index) = last
            val value = remaining.substring(pastSelector(remaining, index + symbol.length)).trim()
            // A symbol with prose after it is part of the sentence, not metadata.
            if (!takes(symbol, value) || !kinds.add(SYMBOLS.getValue(symbol))) break

            found += TaskMeta(symbol, value)
            remaining = remaining.substring(0, index).trimEnd()
        }

        return Result(remaining, found.reversed())
    }

    /**
     * Where the value starts in [line], [at] being just after a signifier:
     * past the variation selector (U+FE0F) some keyboards write after an
     * emoji, which says nothing, as the Tasks plugin reads it.
     */
    internal fun pastSelector(
        line: String,
        at: Int,
    ): Int = if (line.getOrNull(at) == VARIATION_SELECTOR) at + 1 else at

    private const val VARIATION_SELECTOR = '\uFE0F'

    private val DATE_VALUE = Regex("""^[0-9]{4}-[0-9]{2}-[0-9]{2}$""")

    private val VALUE = Regex("""^[0-9A-Za-z/,:. _-]{0,32}$""")

    /**
     * A `⛔` list may name many tasks, each ID up to a dozen characters with
     * its prefix, so it is allowed far longer than any other value
     * (`work-items.md`, section 3.3, which sets no limit; Linux's `LONGEST_LIST`).
     */
    private const val LONGEST_LIST = 512

    /** Only IDs with commas between them: a sentence after a `⛔` is the task's text. */
    private fun isIdList(value: String): Boolean =
        value.length <= LONGEST_LIST && value.split(',').all { it.isBlank() || TaskIds.isId(it.trim()) }

    /** Whether [value] can follow [symbol]: nothing after a priority, only a date after a date, a rule or an ID after the rest. */
    private fun takes(
        symbol: String,
        value: String,
    ): Boolean =
        when (val kind = SYMBOLS[symbol]) {
            "priority" -> value.isEmpty()
            "blocked" -> isIdList(value)
            in DATED -> value.isEmpty() || DATE_VALUE.matches(value)
            else -> kind != null && VALUE.matches(value)
        }
}

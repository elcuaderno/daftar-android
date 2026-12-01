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

    fun split(line: String): Result {
        var remaining = line
        val found = mutableListOf<TaskMeta>()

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
            val value = remaining.substring(index + symbol.length).trim()
            // A symbol with prose after it is part of the sentence, not metadata.
            if (value.isNotEmpty() && !looksLikeValue(symbol, value)) break

            found += TaskMeta(symbol, value)
            remaining = remaining.substring(0, index).trimEnd()
        }

        return Result(remaining, found.reversed())
    }

    private val VALUE = Regex("""^[0-9A-Za-z/,:. _-]{0,32}$""")

    /**
     * A `⛔` list may name many tasks, each ID up to a dozen characters with
     * its prefix, so it is allowed far longer than any other value
     * (`work-items.md`, section 3.3, which sets no limit; Linux's `BLOCKED_VALUE`).
     */
    private val BLOCKED_VALUE = Regex("""^[0-9A-Za-z/,:. _-]{0,512}$""")

    private fun looksLikeValue(
        symbol: String,
        value: String,
    ): Boolean = (if (symbol == "⛔") BLOCKED_VALUE else VALUE).matches(value)
}

package me.parham1995.notes.markdown

/**
 * A text shared from another app as items to buy, one a line: a list written
 * to oneself in a chat, or copied from a note (`shopping-list.md` in
 * daftar-linux's `docs/specs/`, section 2.1). What is not certain is kept,
 * since the person sees the items before anything is written.
 *
 * Android's regex engine is not the JVM's: every bracket and brace that is
 * meant as itself is escaped, inside a character class too.
 */
object SharedItems {
    /** The items of [text], in its order. Read again, they are the same items. */
    fun of(text: String): List<String> = LINE_BREAK.split(text).mapNotNull(::item)

    /** What [line] asks to buy, or null when it is no item. */
    private fun item(line: String): String? {
        var rest = line.replace(DIRECTION, "").replace(FIXED_SPACE, " ").trim()
        while (true) {
            if (SENDER_ABOVE.matches(rest) || TICKED.containsMatchIn(rest)) return null
            val next = withoutEnd(withoutStart(rest))
            if (next == rest) break
            rest = next
        }
        return rest.takeUnless(::isLeftOut)
    }

    /** [line] without the first quote mark, chat's prefix, list mark or empty box it starts with. */
    private fun withoutStart(line: String): String {
        val start = STARTS.firstNotNullOfOrNull { it.find(line) } ?: return line
        return line.substring(start.range.last + 1).trim()
    }

    /** [line] without a chat's note that it was edited, and without a task's own marks. */
    private fun withoutEnd(line: String): String {
        val said = line.removeSuffix(EDITED).trimEnd()
        // A mark with nothing in front of it is all the line says.
        return TaskMetadata.split(said).text.ifEmpty { said }
    }

    private fun isLeftOut(line: String): Boolean =
        line == NO_MEDIA ||
            (line.startsWith("On ") && line.endsWith("wrote:")) ||
            HEADING.containsMatchIn(line) ||
            line.codePoints().noneMatch(Character::isLetterOrDigit)

    private const val EDITED = "<This message was edited>"
    private const val NO_MEDIA = "<Media omitted>"

    private val LINE_BREAK = Regex("\r\n|[\n\r\u2028\u2029]")

    /** The marks that only set a direction, and the byte order mark. */
    private val DIRECTION = Regex("[\u200E\u200F\u202A-\u202E\u2066-\u2069\uFEFF]")
    private val FIXED_SPACE = Regex("[\u00A0\u202F]")

    private const val D = "[0-9۰-۹٠-٩]"
    private const val DATE =
        "(?:$D{4}(?:/$D{1,2}/|\\.$D{1,2}\\.|-$D{1,2}-)$D{1,2}|$D{1,2}(?:/$D{1,2}/|\\.$D{1,2}\\.|-$D{1,2}-)(?:$D{4}|$D{2}))"
    private const val TIME = "$D{1,2}:$D{2}(?::$D{2})?(?: ?(?:[AaPp]\\.? ?[Mm]\\.?|[قب]\\.ظ\\.?))?"
    private const val BETWEEN = "(?: *[,،] *| +)"
    private const val STAMP = "(?:$DATE$BETWEEN$TIME|$TIME$BETWEEN$DATE)"

    /** A date with no year, which is one only in square brackets with a time: `30/12` alone is as well a share. */
    private const val SHORT_DATE = "$D{1,2}[/.-]$D{1,2}"
    private const val BRACKETED = "\\[ *(?:$STAMP|$SHORT_DATE$BETWEEN$TIME|$TIME$BETWEEN$SHORT_DATE) *\\]"

    /** The sender after a stamp, up to the first colon, which ends the line or has a space after it. */
    private const val SENDER = "(?:[^:\\s][^:]{0,59}:(?:\\s+|$))?"

    private val STARTS =
        listOf(
            Regex("^>+"),
            Regex("^$BRACKETED\\s*$SENDER"),
            Regex("^$STAMP +[-–](?:\\s+|$)$SENDER"),
            Regex("^(?:[-*+•‣◦·–—]|$D{1,3}[.)])\\s+"),
            Regex("^(?:\\[ \\]|[☐▢]\uFE0F?)"),
        )

    /** A box that is ticked: bought already. */
    private val TICKED = Regex("^(?:\\[[xX]\\](?:\\s|$)|[☑✅✔])")

    /** `Sara, [30/12/2026 11:58]`, which some chats write over a message. */
    private val SENDER_ABOVE = Regex("^[^:\\[\\]]{1,60}[,،] *$BRACKETED$")
    private val HEADING = Regex("^#{1,6}(?:\\s|$)")
}

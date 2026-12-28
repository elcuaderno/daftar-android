package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.DateAhead
import me.parham1995.notes.markdown.HowFar
import me.parham1995.notes.markdown.MarkdownParser
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * A notification the person defines: at [at] each day, when [note] has no
 * heading for the day, say so. `notification-rules.md` in daftar-linux's
 * `docs/specs/`, which Daftar for Linux and the Mac follow too; change a rule
 * here and theirs have to follow.
 *
 * A rule is a section of the vault's `.daftar.toml`:
 *
 * ```toml
 * [notifications.rules.diary]
 * note = "Diet/Diary.md"
 * heading = "D MMM YYYY · dddd"
 * at = "21:00"
 * ```
 *
 * Nothing is written: the check only reads the note.
 *
 * Two more kinds (`more-vault-settings.md`, section 5): [query], which rings
 * when a Tasks query has open tasks, and [quietDays], which rings when [note]
 * has not changed for that many days. A fourth, [tonight]
 * (`tonights-read.md`), names the note to read tonight. [tracker]
 * (`trackers.md`) rings when a tracker asked for today has no entry, and
 * [ahead] (`dates-ahead.md`) when a day marked in a note is so many days
 * away. A rule has exactly one of these. [days], when set, are the only days
 * it rings on.
 */
data class NotificationRule(
    /** The section's last name: `diary` of `[notifications.rules.diary]`. */
    val id: String,
    /** The note's path in the vault; empty for the kinds that name none. */
    val note: String,
    /** A moment.js format of the day's heading; null for the other kinds. */
    val heading: String?,
    /** When the check is, on the device's wall clock. */
    val at: LocalTime,
    /** The alert's title as the rule says it; null when it says none. */
    val title: String? = null,
    /** The alert's body as the rule says it; null when it says none. */
    val message: String? = null,
    /** The days it rings on; null is every day. */
    val days: Set<DayOfWeek>? = null,
    /** Tasks query lines: it rings when they find open tasks. */
    val query: List<String>? = null,
    /** It rings when [note] has not changed for this many days. */
    val quietDays: Int? = null,
    /** It rings with the note to read tonight. */
    val tonight: Boolean = false,
    /** The id of a tracker: it rings when that is asked for and has no entry. */
    val tracker: String? = null,
    /** Numbers of days: it rings when a marked day is exactly one of them away. */
    val ahead: List<Int>? = null,
) {
    /** Whether the rule rings on [day] at all: one of its [days], or any day. */
    fun ringsOn(day: LocalDate): Boolean = days == null || day.dayOfWeek in days

    /** The heading the note should have on [day]: the format with the time at 00:00. */
    fun expected(day: LocalDate): String = MomentFormat.format(heading.orEmpty(), day.atStartOfDay())

    /**
     * Whether a note last changed on [changed] (null when it is not known)
     * has been quiet on [day] for [quietDays] days or more: what a quiet rule
     * rings for. Always false for another kind.
     */
    fun isQuiet(
        changed: LocalDate?,
        day: LocalDate,
    ): Boolean {
        val quiet = quietDays ?: return false
        return changed == null || ChronoUnit.DAYS.between(changed, day) >= quiet
    }

    /**
     * A quiet rule's body: [message], else how many days the note has been
     * quiet; a note that is not there ([changed] null) says so.
     */
    fun quietBody(
        changed: LocalDate?,
        day: LocalDate,
    ): String =
        message
            ?: changed?.let { "No change for ${ChronoUnit.DAYS.between(it, day)} days" }
            ?: "No such note: $note"

    /**
     * A query rule's body for the open tasks the query found, by their text:
     * [message], else `N tasks: ` and the first three. Null when none: it
     * does not ring.
     */
    fun queryBody(tasks: List<String>): String? {
        if (tasks.isEmpty()) return null
        return message ?: "${tasks.size} tasks: " + tasks.take(QUERY_LINES).joinToString(", ")
    }

    /** A tonight rule's body for the note called [name] that takes [minutes]: [message], else both. */
    fun tonightBody(
        name: String,
        minutes: Int,
    ): String = message ?: "$name · $minutes min"

    /**
     * A tracker rule's body on [day], for the tracker it names (null when
     * there is none) and [text], the text of that one's note: [message], else
     * that nothing is logged. Null when it is not asked for today, or logged:
     * it does not ring.
     */
    fun trackerBody(
        tracker: Tracker?,
        text: String?,
        day: LocalDate,
    ): String? {
        if (tracker == null || !tracker.asksOn(day) || tracker.value(text, day) != null) return null
        return message ?: NOT_LOGGED
    }

    /**
     * An ahead rule's body for [dates], the vault's days as they come next:
     * [message], else the first three that are one of [ahead] days away.
     * Null when none is: it does not ring.
     */
    fun aheadBody(dates: List<DateAhead>): String? {
        val near = dates.filter { it.days in ahead.orEmpty().map(Int::toLong) }
        if (near.isEmpty()) return null
        return message ?: near.take(QUERY_LINES).joinToString(", ") { "${it.label} ${away(it.days)}" }
    }

    /** In days however far, unlike the page: the rule was asked for by the number of them. */
    private fun away(days: Long): String =
        when (days) {
            0L -> HowFar.Today.said
            1L -> HowFar.Tomorrow.said
            else -> HowFar.Days(days).said
        }

    /**
     * Whether [text], the note's text (null when there is no such note), has
     * no heading for [day]: no heading, read as the note parser reads them,
     * whose trimmed text starts with [expected]. A note that is not there has
     * no heading, so the alert also tells of a wrong path.
     */
    fun isMissing(
        text: String?,
        day: LocalDate,
    ): Boolean {
        if (text.isNullOrEmpty()) return true
        val wanted = expected(day)
        return MarkdownParser.parseNote(text).headings.none { it.text.trim().startsWith(wanted) }
    }

    /**
     * The alert's title: [title], else the kind's own, else the note's name
     * without `.md`. A tracker rule's own is the tracker's name, which the
     * rule does not know: here it is the id.
     */
    val alertTitle: String
        get() =
            title ?: when {
                query != null -> QUERY_TITLE
                tonight -> TONIGHT_TITLE
                tracker != null -> tracker
                ahead != null -> AHEAD_TITLE
                else -> note.substringAfterLast('/').removeSuffix(".md")
            }

    /** The alert's body on [day]: [message], else what heading is missing. */
    fun body(day: LocalDate): String = message ?: "No heading for today yet: ${expected(day)}"

    companion object {
        /** The settings' section every rule is under. */
        const val SECTION = "notifications.rules"

        private val ID = Regex("[A-Za-z0-9_-]+")
        private const val QUERY_LINES = 3
        private const val QUERY_TITLE = "Tasks"
        private const val TONIGHT_TITLE = "Tonight's read"
        private const val AHEAD_TITLE = "Dates ahead"
        private const val NOT_LOGGED = "Nothing logged today."
        private const val MAX_QUIET_DAYS = 3650L
        private val KINDS = listOf("heading", "query", "quiet_days", "tonight", "tracker", "ahead")
        private val WEEK =
            mapOf(
                "mon" to DayOfWeek.MONDAY,
                "tue" to DayOfWeek.TUESDAY,
                "wed" to DayOfWeek.WEDNESDAY,
                "thu" to DayOfWeek.THURSDAY,
                "fri" to DayOfWeek.FRIDAY,
                "sat" to DayOfWeek.SATURDAY,
                "sun" to DayOfWeek.SUNDAY,
            )
        private val TIME = Regex("""([01]\d|2[0-3]):([0-5]\d)""")

        /** Whether [id] can name a rule, or a tracker. */
        internal fun isId(id: String): Boolean = ID.matches(id)

        /** The days of the week a `days` list names, `mon` to `sun`; null when it names none, or one that is no day. */
        internal fun week(value: TomlValue?): Set<DayOfWeek>? {
            val said = (value as? TomlValue.Texts)?.value?.takeIf { it.isNotEmpty() } ?: return null
            return said.map { WEEK[it.trim().lowercase(Locale.ROOT)] ?: return null }.toSet()
        }

        /** Whether [key] is one a rule names (`notifications.rules.<id>.<key>`), whatever its value. */
        internal fun keyOf(key: String): Pair<String, String>? {
            if (!key.startsWith("$SECTION.")) return null
            val inner = key.removePrefix("$SECTION.")
            val id = inner.substringBeforeLast('.', "")
            if (!isId(id)) return null
            return id to inner.substringAfterLast('.')
        }

        /** Every rule [settings] holds, in the order the file writes their sections. */
        fun all(
            settings: ResolvedSettings,
            root: File? = null,
        ): List<NotificationRule> = all(settings.values, root)

        /**
         * Every rule of [values], each setting under its full dotted name. A
         * section whose id has a character the spec does not allow is no rule;
         * a rule with no `note`, `heading` or `at`, or with a key that does not
         * fit, is left out whole and the others stand. [root] is the vault's
         * folder when it is known, for the in-vault check of `note`.
         */
        fun all(
            values: Map<String, TomlValue>,
            root: File? = null,
        ): List<NotificationRule> {
            val sections = LinkedHashMap<String, MutableMap<String, TomlValue>>()
            values.forEach { (key, value) ->
                val (id, name) = keyOf(key) ?: return@forEach
                sections.getOrPut(id) { HashMap() }[name] = value
            }
            return sections.mapNotNull { (id, keys) -> rule(id, keys, root) }
        }

        private fun rule(
            id: String,
            keys: Map<String, TomlValue>,
            root: File?,
        ): NotificationRule? {
            // Exactly one kind.
            if (KINDS.count { it in keys } != 1) return null
            val heading =
                if ("heading" in keys) line(keys["heading"])?.takeIf { it.isNotBlank() } ?: return null else null
            val query =
                if ("query" in
                    keys
                ) {
                    (keys["query"] as? TomlValue.Texts)?.value?.takeIf { it.isNotEmpty() } ?: return null
                } else {
                    null
                }
            val quiet =
                if ("quiet_days" in keys) {
                    (keys["quiet_days"] as? TomlValue.Whole)?.value?.takeIf { it in 1..MAX_QUIET_DAYS }?.toInt()
                        ?: return null
                } else {
                    null
                }
            val tonight = "tonight" in keys
            if (tonight && keys["tonight"] != TomlValue.Flag(true)) return null
            val tracker = if ("tracker" in keys) line(keys["tracker"])?.takeIf(::isId) ?: return null else null
            val ahead = if ("ahead" in keys) daysAhead(keys["ahead"]) ?: return null else null
            // A note is needed by a heading and a quiet rule, and not read by the others.
            val note =
                if (heading != null || quiet != null) {
                    line(keys["note"])?.takeIf { it.isNotBlank() && SettingsFromVault.inVault(it, root) } ?: return null
                } else {
                    ""
                }
            val days = if ("days" in keys) week(keys["days"]) ?: return null else null
            val time = TIME.matchEntire(line(keys["at"]) ?: return null) ?: return null
            val (hour, minute) = time.destructured
            // Optional, but a value that is there has to fit, or the rule is left out whole.
            val title = optional(keys["title"]) ?: return null
            val message = optional(keys["message"]) ?: return null
            return NotificationRule(
                id = id,
                note = note,
                heading = heading,
                at = LocalTime.of(hour.toInt(), minute.toInt()),
                title = title.value,
                message = message.value,
                days = days,
                query = query,
                quietDays = quiet,
                tonight = tonight,
                tracker = tracker,
                ahead = ahead,
            )
        }

        /** An `ahead` list, each a whole number of days written as a text; null when it is empty, or one does not fit. */
        private fun daysAhead(value: TomlValue?): List<Int>? {
            val said = (value as? TomlValue.Texts)?.value?.takeIf { it.isNotEmpty() } ?: return null
            return said.map { it.trim().toIntOrNull()?.takeIf { days -> days in 0..MAX_QUIET_DAYS } ?: return null }
        }

        /** Text of one line, or null. */
        private fun line(value: TomlValue?): String? =
            (value as? TomlValue.Text)?.value?.takeIf { text -> text.none { it.isISOControl() } }

        /** An optional key's value, empty as none; null when it is there and does not fit. */
        private fun optional(value: TomlValue?): Optional? {
            if (value == null) return Optional(null)
            val text = line(value) ?: return null
            return Optional(text.takeIf { it.isNotBlank() })
        }

        private data class Optional(
            val value: String?,
        )
    }
}

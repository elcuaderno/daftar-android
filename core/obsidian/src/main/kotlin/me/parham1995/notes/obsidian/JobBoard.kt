package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.FrontMatterForm
import me.parham1995.notes.markdown.JobApplication
import me.parham1995.notes.markdown.JobSearch
import me.parham1995.notes.markdown.PropertyEdit
import me.parham1995.notes.markdown.PropertyFailure
import me.parham1995.notes.markdown.PropertySheet
import me.parham1995.notes.markdown.PropertyValue
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The `memory-quiet` warning of `daftar-cli check` for one note
 * (`job-board.md` in daftar-linux's `docs/specs/`, section 4).
 */
data class QuietNote(
    /** The line, from 1, of the property that says the note is going. */
    val line: Int,
    /** `job_stage: applied`. */
    val state: String,
    /** The newest date in the note: a property's, the state paragraph's or a history entry's. */
    val newest: LocalDate,
    /** Days from [newest] to the day it was checked. */
    val days: Int,
) {
    /** The audit's own words. */
    val message: String
        get() = "$state, and nothing in the note is dated after $newest ($days days): record what happened, or close it"
}

/**
 * Which notes are going, and how long they may be quiet: `active` of
 * `[check]` and `[audit]` together and `quiet_days` of `[audit]`, else of
 * `[check]`, in the vault's `.daftar.toml`; [STANDARD] for what it does not set.
 */
data class QuietRules(
    val active: List<Pair<String, String>>,
    val days: Int,
) {
    /**
     * The warning for the note with [text] on [today], or null: the note is
     * not going, has nothing dated, or has a date within [days].
     */
    fun quiet(
        text: String,
        today: LocalDate,
    ): QuietNote? {
        val lines = text.split('\n').map { it.removeSuffix("\r") }
        var body = 0
        if (lines.firstOrNull() == "---") {
            val end = lines.drop(1).indexOfFirst { it == "---" || it == "..." }
            if (end >= 0) body = end + 2
        }
        var going: Pair<Int, String>? = null
        var newest: LocalDate? = null

        fun see(value: String) {
            val day = runCatching { LocalDate.parse(value.take(DAY_LENGTH)) }.getOrNull() ?: return
            if (newest == null || day.isAfter(newest)) newest = day
        }
        lines.take(body).forEachIndexed { at, line ->
            val colon = line.indexOf(':')
            if (colon < 0) return@forEachIndexed
            val key = line.substring(0, colon).trim()
            val value = line.substring(colon + 1).trim().trim('"', '\'')
            if (active.any { it.first == key && it.second == value }) going = at to "$key: $value"
            see(value)
        }
        lines.drop(body).forEach { line ->
            if (!line.startsWith("**")) return@forEach
            (STATUS.find(line) ?: ENTRY.find(line))?.let { see(it.groupValues[1]) }
        }
        val (at, state) = going ?: return null
        val last = newest ?: return null
        val age = ChronoUnit.DAYS.between(last, today).toInt()
        return if (age > days) QuietNote(at + 1, state, last, age) else null
    }

    companion object {
        val STANDARD =
            QuietRules(
                active = listOf("job_stage" to "applied", "job_stage" to "screening", "job_stage" to "interviewing"),
                days = 30,
            )

        /** The rules of a `.daftar.toml` with [text]; [STANDARD] for what it does not set. */
        fun read(text: String?): QuietRules {
            if (text == null) return STANDARD
            val file = DaftarToml.parse(text)

            fun texts(key: String) = (file[key] as? TomlValue.Texts)?.value.orEmpty()

            fun whole(key: String) = (file[key] as? TomlValue.Whole)?.value?.toInt()
            val pairs = (texts("check.active") + texts("audit.active")).mapNotNull(::pair)
            val days = whole("audit.quiet_days") ?: whole("check.quiet_days")
            return QuietRules(
                active = pairs.ifEmpty { STANDARD.active },
                days = days ?: STANDARD.days,
            )
        }

        /** `key=value`, both trimmed; null when it has no `=`. */
        fun pair(text: String): Pair<String, String>? {
            val equals = text.indexOf('=')
            if (equals < 0) return null
            return text.substring(0, equals).trim() to text.substring(equals + 1).trim()
        }

        private const val DAY_LENGTH = 10
        private val STATUS = Regex("""^\*\*Where it stands \((\d{4}-\d{2}-\d{2})\):?\*\*""")
        private val ENTRY = Regex("""^\*\*(\d{4}-\d{2}-\d{2})(?![0-9A-Za-z_])""")
    }
}

/** One application as the job search's list shows it. */
data class JobCard(
    val application: JobApplication,
    /** `job_applied` as written, when it was read; it orders a stage's cards. */
    val applied: String? = null,
    /** The gone-quiet warning of a going note (section 4); null for a closed one. */
    val quiet: QuietNote? = null,
) {
    /** The next booked event, read as Madrid's clock, and whether a time was given; null with none. */
    val event: Pair<ZonedDateTime, Boolean>? = application.next?.let(JobSearch::parseTime)
}

/** A stage of the job search and its applications, in the card order. */
data class JobStage(
    val stage: String,
    val cards: List<JobCard>,
)

/** The job search by stage: the going and waiting stages, then the closed ones. */
data class JobStages(
    val going: List<JobStage>,
    val closed: List<JobStage>,
) {
    val isEmpty: Boolean get() = going.all { it.cards.isEmpty() } && closed.all { it.cards.isEmpty() }
}

/** When a booked event is, from where the person stands. */
sealed interface JobWhen {
    /** The event's time (or its day) has gone by: the note should say what happened. */
    data object Passed : JobWhen

    data object Today : JobWhen

    data object Tomorrow : JobWhen

    data class InDays(
        val days: Int,
    ) : JobWhen
}

/**
 * The Job Search place (`job-board.md` in daftar-linux's `docs/specs/`):
 * the stages in a search's order, the order of a stage's cards, when an
 * event is, and a move of a card to another stage.
 */
object JobBoard {
    /** The going stages in a search's order (section 2). */
    val ORDER = listOf("applied", "screening", "interviewing", "offer", "accepted")

    /** The stage property. */
    const val STAGE = "job_stage"

    /** The day applied. */
    const val APPLIED = "job_applied"

    /**
     * [cards] by stage: the stages of [ORDER] that are not closed, each
     * present even when empty, then a going stage the order does not know,
     * by name; then the closed stages in the settings' order. In a stage,
     * a booked event first, the soonest first; then the newest `job_applied`;
     * then by company, then by path.
     */
    fun stages(
        search: JobSearch,
        cards: List<JobCard>,
    ): JobStages {
        val byStage = cards.groupBy { it.application.stage }
        val known = ORDER.filterNot(search::isClosed)
        val others = byStage.keys.filter { it !in known && !search.isClosed(it) }.sorted()

        fun stage(name: String) = JobStage(name, byStage[name].orEmpty().sortedWith(CARD_ORDER))
        return JobStages(
            going = (known + others).map(::stage),
            closed = search.closedStages.map(::stage),
        )
    }

    /** The order of a stage's cards. */
    val CARD_ORDER: Comparator<JobCard> =
        compareBy<JobCard> { it.event == null }
            .thenBy { it.event?.first }
            .thenByDescending { it.applied.orEmpty() }
            .thenBy { it.application.company.lowercase(Locale.ROOT) }
            .thenBy { it.application.path }

    /**
     * The cards of [search]'s applications on [today]: a closed one as the
     * index has it, never read; every other one with its `job_applied` and
     * its gone-quiet warning, from its text as [read] gives it.
     */
    fun cards(
        search: JobSearch,
        rules: QuietRules,
        today: LocalDate,
        read: (String) -> String?,
    ): List<JobCard> =
        search.applications.map { application ->
            if (search.isClosed(application.stage)) return@map JobCard(application)
            val text = read(application.path) ?: return@map JobCard(application)
            JobCard(application, frontMatterValue(text, APPLIED), rules.quiet(text, today))
        }

    /** When the event of [card] is, seen at [now]; null with no event. A day alone is today all that day. */
    fun whenOf(
        card: JobCard,
        now: ZonedDateTime,
    ): JobWhen? {
        val (at, hasTime) = card.event ?: return null
        val here = now.withZoneSameInstant(JobSearch.ZONE)
        val days = ChronoUnit.DAYS.between(here.toLocalDate(), at.toLocalDate()).toInt()
        return when {
            days < 0 -> JobWhen.Passed
            hasTime && at.isBefore(here) -> JobWhen.Passed
            days == 0 -> JobWhen.Today
            days == 1 -> JobWhen.Tomorrow
            else -> JobWhen.InDays(days)
        }
    }

    /**
     * The value of the property [key] in the front matter of [text], as
     * written, its quotes taken off; null when it is not there. The key is
     * matched in any case.
     */
    fun frontMatterValue(
        text: String,
        key: String,
    ): String? {
        val lines = text.split('\n').map { it.removeSuffix("\r") }
        if (lines.firstOrNull()?.trimEnd() != "---") return null
        for (line in lines.drop(1)) {
            val trimmed = line.trimEnd()
            if (trimmed == "---" || trimmed == "...") return null
            val colon = trimmed.indexOf(':')
            if (colon > 0 && trimmed.substring(0, colon).trim().equals(key, ignoreCase = true)) {
                return trimmed
                    .substring(colon + 1)
                    .trim()
                    .trim('"', '\'')
                    .ifEmpty { null }
            }
        }
        return null
    }

    /**
     * The change that moves the note with [note] from the stage [from] to
     * [to], as the properties form writes it: the front matter it was read
     * from, which the write is anchored on, and the edit of the stage's line,
     * which keeps its key as written and its quotes. Refused with a
     * [PropertyFailure] when the note has no stage of [from] any more, and
     * when its front matter is one the form cannot write back the same.
     */
    fun stageEdit(
        note: String,
        from: String,
        to: String,
    ): Pair<String, PropertyEdit> {
        val form = PropertySheet.read(note)
        val sheet = form.sheet ?: throw PropertyFailure((form as FrontMatterForm.Source).reason)
        val key = sheet.properties.firstOrNull { it.key.trim().equals(STAGE, ignoreCase = true) }?.key
        val written = key?.let { sheet.value(it) }?.items?.firstOrNull()
        val now = written?.trim()?.lowercase(Locale.ROOT)
        if (key == null || now != from.trim().lowercase(Locale.ROOT)) {
            throw PropertyFailure("The stage is ${now ?: "not set"} now, not $from.")
        }
        return sheet.original to PropertyEdit.Set(key, PropertyValue.Text(to))
    }

    /** [note] with its stage moved from [from] to [to] ([stageEdit]); [note] itself when it is there already. */
    fun moved(
        note: String,
        from: String,
        to: String,
    ): String {
        if (from.trim().equals(to.trim(), ignoreCase = true)) return note
        val (frontMatter, edit) = stageEdit(note, from, to)
        return PropertySheet.edit(note, edit, frontMatter)
    }
}

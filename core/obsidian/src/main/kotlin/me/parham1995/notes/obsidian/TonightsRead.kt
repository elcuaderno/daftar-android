package me.parham1995.notes.obsidian

import me.parham1995.notes.markdown.ReadingTime
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * Tonight's read: one note to read each night, the same on every device.
 * `tonights-read.md` in daftar-linux's `docs/specs/`, which the Mac and
 * `daftar-cli` follow too; change a rule here and theirs have to follow.
 *
 * The vault's `[tonight]` says which folders the notes come from and how
 * long one may be. With no folder it is off ([isOn]).
 */
data class TonightsRead(
    val folders: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
    val minWords: Int = MIN_WORDS,
    val maxWords: Int = MAX_WORDS,
) {
    val isOn: Boolean get() = folders.isNotEmpty()

    /**
     * Whether the note at [path] is one of those a night is picked from. A
     * folder note (`X/X.md`) is not: it is mostly a list of the others.
     */
    fun takes(path: String): Boolean =
        folders.any { holds(it, path) } && exclude.none { holds(it, path) } && !isFolderNote(path)

    private fun isFolderNote(path: String): Boolean {
        val folder = path.substringBeforeLast('/', "").substringAfterLast('/')
        return folder.isNotEmpty() && path.substringAfterLast('/') == "$folder.md"
    }

    /** Whether a note of [words] words is of a length to read tonight. */
    fun fits(words: Int): Boolean = words in minWords..maxWords

    private fun holds(
        entry: String,
        path: String,
    ): Boolean = path == entry || path.startsWith("$entry/")

    companion object {
        const val FOLDERS = "tonight.folders"
        const val EXCLUDE = "tonight.exclude"
        const val MIN = "tonight.min_words"
        const val MAX = "tonight.max_words"

        /** The most either limit may say. */
        const val MOST_WORDS = 100_000L

        private const val MIN_WORDS = 600
        private const val MAX_WORDS = 3_000

        /** A note begun before midnight is still tonight's until this hour. */
        private const val TURNS_OVER = 4L
        private const val PER_MINUTE = 220.0

        private const val OFFSET = 0xcbf29ce484222325uL
        private const val PRIME = 0x100000001b3uL

        /** 2^64 over the golden ratio: a step that keeps the nights of a year far apart on the ring. */
        private const val STEP = 0x9E3779B97F4A7C15uL

        private const val RULE = "---"
        private val FENCE = Regex("""^ {0,3}(`{3,}|~{3,})(.*)$""")

        fun of(settings: ResolvedSettings): TonightsRead =
            TonightsRead(
                folders = paths(settings.texts(FOLDERS)),
                exclude = paths(settings.texts(EXCLUDE)),
                minWords = settings.whole(MIN)?.toInt() ?: MIN_WORDS,
                maxWords = settings.whole(MAX)?.toInt() ?: MAX_WORDS,
            )

        private fun paths(said: List<String>?): List<String> =
            said.orEmpty().map { it.trim().trim('/') }.filter { it.isNotEmpty() }

        /** The night [now] is in: it turns over at four, not at midnight. */
        fun night(now: LocalDateTime): LocalDate = now.minusHours(TURNS_OVER).toLocalDate()

        /** Where the note at [path] stands on the ring of [year]: FNV-1a, 64 bits. */
        internal fun place(
            year: Int,
            path: String,
        ): ULong =
            "$year\n$path".encodeToByteArray().fold(
                OFFSET,
            ) { hash, byte -> (hash xor byte.toUByte().toULong()) * PRIME }

        /** Where [night] stands on the ring. */
        internal fun place(night: LocalDate): ULong = night.toEpochDay().toULong() * STEP

        /** [paths] in the order [night] goes through them: from its own place on the ring, once round. */
        fun order(
            paths: List<String>,
            night: LocalDate,
        ): List<String> {
            val from = place(night)
            val ring = paths.map { place(night.year, it) to it }.sortedWith(compareBy({ it.first }, { it.second }))
            val first = ring.indexOfFirst { it.first >= from }.coerceAtLeast(0)
            return (ring.drop(first) + ring.take(first)).map { it.second }
        }

        /** The words of a note's [text] that are read: neither its front matter nor its fenced code. */
        fun words(text: String): Int {
            val lines = text.lines()
            val end = if (lines.first().trimEnd() == RULE) lines.drop(1).indexOfFirst { it.trimEnd() == RULE } else -1
            var fence: String? = null
            // Joined, not counted line by line, only so that the words are found once.
            val prose =
                lines.drop(if (end < 0) 0 else end + 2).filter { line ->
                    val open = fence
                    val (marks, rest) = FENCE.find(line)?.destructured ?: return@filter open == null
                    when {
                        open == null -> fence = marks
                        marks.startsWith(open) && rest.isBlank() -> fence = null
                    }
                    false
                }
            return ReadingTime.words(prose.joinToString("\n"))
        }

        /** The minutes [words] take to read, at least one. */
        fun minutes(words: Int): Int = maxOf(1, (words / PER_MINUTE).roundToInt())
    }
}

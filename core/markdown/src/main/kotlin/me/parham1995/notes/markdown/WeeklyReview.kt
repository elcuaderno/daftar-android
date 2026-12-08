package me.parham1995.notes.markdown

import java.time.LocalDate

/** A weekly review note: its path, and the first and last day it covers. */
data class ReviewNote(
    val path: String,
    val from: LocalDate,
    val to: LocalDate,
)

/**
 * The weekly review notes (`weekly-review.md` in daftar-linux's
 * `docs/specs/`, section 1). The phone only finds the newest, for Today's
 * links row; writing a review is `daftar-cli`'s.
 */
object WeeklyReview {
    const val FOLDER = "Reviews"

    private val NAME = Regex("""^(\d{4}-\d{2}-\d{2}) to (\d{4}-\d{2}-\d{2})\.md$""")

    /** The review note at [path], when it is one: directly in `Reviews/`, two real days, the first not after the second. */
    fun of(path: String): ReviewNote? {
        val folder = path.substringBeforeLast('/', "")
        if (!folder.equals(FOLDER, ignoreCase = true)) return null
        val match = NAME.matchEntire(path.substringAfterLast('/')) ?: return null
        val from = runCatching { LocalDate.parse(match.groupValues[1]) }.getOrNull() ?: return null
        val to = runCatching { LocalDate.parse(match.groupValues[2]) }.getOrNull() ?: return null
        return ReviewNote(path, from, to).takeIf { !from.isAfter(to) }
    }

    /** The newest review among [paths]: the one whose last day is the latest; null when there is none. */
    fun newest(paths: Iterable<String>): ReviewNote? = paths.mapNotNull(::of).maxByOrNull { it.to }
}

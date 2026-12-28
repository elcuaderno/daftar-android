package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.OpenCodeBlock
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

/** The tests every app must have of `trackers.md` in daftar-linux's `docs/specs/`, by name. */
class TrackersTest {
    private val settings =
        """
        [trackers.weight]
        name = "Weight"
        note = "Diet/Weight.md"
        heading = "Alex"
        kind = "number"
        unit = "Kg"
        line = "- {date:D MMM YYYY}: {value} Kg"
        days = ["wed"]

        [trackers.exercise]
        name = "Exercise"
        note = "Exercise/Exercise Log.md"
        heading = "Log"
        kind = "text"
        options = ["A", "B", "C", "Walk"]
        line = "| {date:YYYY-MM-DD} | {value} | yes | | |"

        [trackers.prayer]
        name = "Prayer"
        note = "Religious/Prayer Log.md"
        kind = "check"
        line = "- {date:YYYY-MM-DD}"
        """.trimIndent()

    private val weightNote =
        "## Sara\n\n- 4 Jun 2025: 60.00 Kg\n\n## Alex\n\n- 21 Oct 2026: 80.50 Kg (start)\n- 22 Oct 2026: 79.40 Kg\n"

    private val exerciseNote =
        "## Log\n\n| Date | Session | Alex | Sara | Notes |\n| --- | --- | --- | --- | --- |\n" +
            "| 2026-12-26 | A 30/30 | yes | no | late start |\n"

    private fun all(toml: String = settings) = Tracker.all(SettingsFromVault.resolved(toml))

    private fun tracker(id: String) = all().single { it.id == id }

    private val weight = tracker("weight")
    private val exercise = tracker("exercise")
    private val prayer = tracker("prayer")

    private fun day(text: String): LocalDate = LocalDate.parse(text)

    @Test
    fun aTrackerIsReadFromItsSection() {
        assertThat(all().map { it.name }).containsExactly("Weight", "Exercise", "Prayer").inOrder()
        listOf(
            "line = \"- {date:D MMM YYYY}: {value} Kg\"" to "",
            "kind = \"number\"" to "kind = \"mood\"",
            "Diet/Weight.md" to "../x.md",
            "kind = \"number\"" to "kind = \"check\"",
            "- {date:D MMM YYYY}: {value} Kg" to "- {value}",
        ).forEach { (from, to) ->
            assertThat(all(settings.replaceFirst(from, to)).map { it.id })
                .containsExactly("exercise", "prayer")
                .inOrder()
        }
        assertThat(all(settings.replace("name = \"Prayer\"", "order = -1")).map { it.name })
            .containsExactly("prayer", "Weight", "Exercise")
            .inOrder()
    }

    @Test
    fun aLineIsReadBack() {
        assertThat(weight.value(weightNote, day("2026-10-21"))).isEqualTo("80.50")
        assertThat(weight.value(weightNote, day("2026-10-22"))).isEqualTo("79.40")
        assertThat(weight.value(weightNote, day("2025-06-04"))).isNull()
    }

    @Test
    fun aRowIsReadByItsCells() {
        val padded = exerciseNote.replace("| 2026-12-26 | A 30/30 |", "|  2026-12-26  |   A 30/30   |")
        listOf(exerciseNote, padded).forEach {
            assertThat(exercise.value(it, day("2026-12-26"))).isEqualTo("A 30/30")
        }
    }

    @Test
    fun theFirstNumberCounts() {
        val note = "## Alex\n\n- 30 May 2025: 70.70 Kg / 72.35 Kg (two)\n- 31 May 2025: none\n"
        assertThat(weight.value(note, day("2025-05-30"))).isEqualTo("70.70")
        assertThat(weight.value(note, day("2025-05-31"))).isNull()
    }

    @Test
    fun aLineGoesAfterTheLastItem() {
        val added = weight.logged(day("2026-12-30"), "78.8")
        assertThat(added(weightNote)).isEqualTo("$weightNote- 30 Dec 2026: 78.8 Kg\n")
        val windows = weightNote.replace("\n", "\r\n")
        assertThat(added(windows)).isEqualTo("$windows- 30 Dec 2026: 78.8 Kg\r\n")
        val above = "$weightNote    after a walk\n\n## Later\n\n- x\n"
        assertThat(added(above))
            .isEqualTo("$weightNote    after a walk\n- 30 Dec 2026: 78.8 Kg\n\n## Later\n\n- x\n")
    }

    @Test
    fun aRowGoesAfterTheLastRow() {
        assertThat(exercise.logged(day("2026-12-27"), "Walk")(exerciseNote))
            .isEqualTo("$exerciseNote| 2026-12-27 | Walk | yes | | |\n")
    }

    @Test
    fun aDayIsWrittenOnce() {
        assertThat(weight.logged(day("2026-10-21"), "79")(weightNote))
            .isEqualTo(weightNote.replace("80.50 Kg (start)", "79 Kg (start)"))
        assertThat(exercise.logged(day("2026-12-26"), "B")(exerciseNote))
            .isEqualTo(exerciseNote.replace("A 30/30", "B"))
        assertThat(weight.logged(day("2026-10-21"), "80.50")(weightNote)).isNull()
    }

    @Test
    fun digitsOfAnyKeyboard() {
        listOf("۷۸٫۸", "78,8", " 78.8 ", "٧٨٫٨").forEach { assertThat(weight.cleaned(it)).isEqualTo("78.8") }
        listOf("about 78", "", "-3", "78.8.1").forEach { typed ->
            assertThat(weight.cleaned(typed)).isNull()
            assertThrows(TrackerFailure::class.java) { weight.logged(day("2026-12-30"), typed)(weightNote) }
        }
        assertThat(exercise.cleaned("A | B")).isNull()
    }

    @Test
    fun aCheckIsALine() {
        val note = "- 2026-12-26\n"
        assertThat(prayer.value(note, day("2026-12-26"))).isEqualTo("")
        assertThat(prayer.value(note, day("2026-12-27"))).isNull()
        assertThat(prayer.value("- 2026-12-261\n", day("2026-12-26"))).isNull()
        assertThat(prayer.value("- 2026-12-26 (late)\n", day("2026-12-26"))).isEqualTo("")
        assertThat(prayer.logged(day("2026-12-26"), "")(note)).isNull()
    }

    @Test
    fun aMissingPlaceIsNamed() {
        fun said(
            tracker: Tracker,
            note: String?,
        ) = assertThrows(TrackerFailure::class.java) { tracker.logged(day("2026-12-30"), "9")(note) }.message
        assertThat(said(weight, null)).isEqualTo("No note Diet/Weight.md")
        assertThat(said(weight, "## Sara\n")).isEqualTo("No heading Alex in Diet/Weight.md")
        assertThat(said(exercise, "## Log\n\nNothing yet.\n")).isEqualTo("No table under Log")
    }

    @Test
    fun onlyTheDaysAskedFor() {
        assertThat(weight.asksOn(day("2026-12-30"))).isTrue()
        assertThat(weight.asksOn(day("2026-12-27"))).isFalse()
        assertThat(prayer.asksOn(day("2026-12-27"))).isTrue()
        val sunday = weight.logged(day("2026-12-27"), "78")(weightNote)
        assertThat(weight.value(sunday, day("2026-12-27"))).isEqualTo("78")
    }

    @Test
    fun aTrackerRuleRings() {
        fun rule(id: String) =
            NotificationRule
                .all(
                    SettingsFromVault.resolved("[notifications.rules.weigh]\ntracker = \"$id\"\nat = \"09:00\"\n"),
                ).single()
        val asked = day("2026-12-30")
        assertThat(rule("weight").tracker).isEqualTo("weight")
        assertThat(rule("weight").trackerBody(weight, weightNote, asked)).isEqualTo("Nothing logged today.")
        assertThat(rule("weight").trackerBody(weight, "$weightNote- 30 Dec 2026: 78 Kg\n", asked)).isNull()
        assertThat(rule("weight").trackerBody(weight, weightNote, day("2026-12-27"))).isNull()
        assertThat(rule("sleep").trackerBody(null, null, asked)).isNull()
    }

    @Test
    fun anEmptyListGetsItsFirstLine() {
        val added = prayer.logged(day("2026-12-27"), "")
        assertThat(added("# Prayers\n")).isEqualTo("# Prayers\n\n- 2026-12-27\n")
        assertThat(added("")).isEqualTo("- 2026-12-27\n")
        assertThat(added("---\nday: 1\n---\n")).isEqualTo("---\nday: 1\n---\n\n- 2026-12-27\n")
        assertThat(added("```text\nx\n```")).isEqualTo("```text\nx\n```\n\n- 2026-12-27\n")
        assertThat(weight.logged(day("2026-12-30"), "9")("## Alex\n\n## Sara\n"))
            .isEqualTo("## Alex\n\n- 30 Dec 2026: 9 Kg\n\n## Sara\n")
    }

    @Test
    fun aFenceAndTheFrontMatterAreNotRead() {
        val note = "---\nday: 1\n---\n\n```text\n- 2026-12-26\n```\n"
        assertThat(prayer.value(note, day("2026-12-26"))).isNull()
        assertThat(prayer.logged(day("2026-12-27"), "")(note)).isEqualTo("$note\n- 2026-12-27\n")
    }

    @Test
    fun theEntriesAreTheDaysThatHaveOne() {
        assertThat(weight.entries(weightNote, day("2026-10-23"), 3))
            .containsExactly(
                TrackerEntry(day("2026-10-21"), "80.50"),
                TrackerEntry(day("2026-10-22"), "79.40"),
            ).inOrder()
        assertThat(weight.entries(null, day("2026-10-23"), 3)).isEmpty()
    }

    @Test
    fun anOpenCodeBlockIsRefused() {
        val refused =
            assertThrows(OpenCodeBlock::class.java) {
                prayer.logged(day("2026-12-27"), "")("# Log\n\n```text\nx\n")
            }
        assertThat(refused).hasMessageThat().isEqualTo("A code block in Religious/Prayer Log.md is not closed")
    }

    @Test
    fun aDayWithNoValueGetsIt() {
        val none = "$weightNote- 30 Dec 2026: none Kg\n"
        assertThat(weight.logged(day("2026-12-30"), "79")(none)).isEqualTo("$weightNote- 30 Dec 2026: 79 Kg\n")
        val log = exercise.logged(day("2026-12-27"), "B")
        assertThat(log("$exerciseNote| 2026-12-27 |  | yes |\n")).isEqualTo("$exerciseNote| 2026-12-27 | B | yes |\n")
        assertThat(log("$exerciseNote| 2026-12-27 |\n")).isEqualTo("$exerciseNote| 2026-12-27 | B |\n")
        assertThat(log("$exerciseNote| 2026-12-27\n")).isEqualTo("$exerciseNote| 2026-12-27 | B |\n")
    }
}

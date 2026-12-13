package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.QuickAdd.Kind
import org.junit.Test
import java.time.LocalDate

/** The one-line New Task (`quick-add.md` in daftar-linux's `docs/specs/`, section 4). */
class QuickAddTest {
    /** A Wednesday. */
    private val today = LocalDate.of(2026, 12, 9)

    private val areas = listOf(Area("hatchup", "HatchUp"), Area("job-search", "Job search"))

    private fun read(
        line: String,
        kept: Set<Int> = emptySet(),
    ) = QuickAdd.read(line, today, areas, kept)

    @Test
    fun aLineWithNothingToReadIsItsText() {
        val read = read("  Call   Sara about the trip ")
        assertThat(read.text).isEqualTo("Call Sara about the trip")
        assertThat(read.pieces).isEmpty()
    }

    @Test
    fun theProposalsExampleReadsEveryPart() {
        val read = read("Call Sara tomorrow p2 @hatchup every week")
        assertThat(read.text).isEqualTo("Call Sara")
        assertThat(read.scheduled).isEqualTo(LocalDate.of(2026, 12, 10))
        assertThat(read.priority).isEqualTo("⏫")
        assertThat(read.area).isEqualTo("hatchup")
        assertThat(read.recurring).isEqualTo("every week")
        assertThat(read.pieces.map { it.kind })
            .containsExactly(Kind.SCHEDULED, Kind.PRIORITY, Kind.AREA, Kind.RECURRING)
            .inOrder()
    }

    @Test
    fun daysAreReadFromToday() {
        assertThat(read("x today").scheduled).isEqualTo(today)
        assertThat(read("x tmr").scheduled).isEqualTo(LocalDate.of(2026, 12, 10))
        // A weekday is the next one, or today when today is that day.
        assertThat(read("x friday").scheduled).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(read("x wed").scheduled).isEqualTo(today)
        assertThat(read("x on mon").scheduled).isEqualTo(LocalDate.of(2026, 12, 14))
        assertThat(read("x on mon").text).isEqualTo("x")
        assertThat(read("x next friday").scheduled).isEqualTo(LocalDate.of(2026, 12, 18))
        assertThat(read("x next week").scheduled).isEqualTo(LocalDate.of(2026, 12, 14))
        assertThat(read("x in 3 days").scheduled).isEqualTo(LocalDate.of(2026, 12, 12))
        assertThat(read("x in a week").scheduled).isEqualTo(LocalDate.of(2026, 12, 16))
        assertThat(read("x in 2 months").scheduled).isEqualTo(LocalDate.of(2027, 2, 9))
        assertThat(read("x 2027-01-05").scheduled).isEqualTo(LocalDate.of(2027, 1, 5))
        assertThat(read("x dec 20").scheduled).isEqualTo(LocalDate.of(2026, 12, 20))
        // A day of the year already past is next year's.
        assertThat(read("x 3 March").scheduled).isEqualTo(LocalDate.of(2027, 3, 3))
    }

    @Test
    fun dueAndByWriteTheDueDate() {
        val read = read("Pay rent due friday")
        assertThat(read.text).isEqualTo("Pay rent")
        assertThat(read.due).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(read.scheduled).isNull()
        assertThat(read("Send it by dec 31").due).isEqualTo(LocalDate.of(2026, 12, 31))
        // Due with no day after it is a word.
        assertThat(read("Find what is due").text).isEqualTo("Find what is due")
    }

    @Test
    fun aRuleWithNoDateStartsOnItsFirstDay() {
        assertThat(read("Water plants daily").scheduled).isEqualTo(today)
        assertThat(read("Water plants daily").recurring).isEqualTo("every day")
        val monday = read("Standup every monday")
        assertThat(monday.recurring).isEqualTo("every monday")
        assertThat(monday.scheduled).isEqualTo(LocalDate.of(2026, 12, 14))
        assertThat(read("Rent every 2 weeks").recurring).isEqualTo("every 2 weeks")
        assertThat(read("Gym every weekday").recurring).isEqualTo("every weekday")
        // A rule with a day of its own keeps that day.
        assertThat(read("Review every week friday").scheduled).isEqualTo(LocalDate.of(2026, 12, 11))
    }

    @Test
    fun onlyTheFirstOfEachKindIsRead() {
        val read = read("Move friday meeting to monday p1 p3")
        assertThat(read.scheduled).isEqualTo(LocalDate.of(2026, 12, 11))
        assertThat(read.priority).isEqualTo("🔺")
        assertThat(read.text).isEqualTo("Move meeting to monday p3")
    }

    @Test
    fun anAreaIsNamedByItsIdOrName() {
        assertThat(read("Prep @JobSearch").area).isEqualTo("job-search")
        assertThat(read("Prep @job-search").area).isEqualTo("job-search")
        // An unknown area and an email stay in the text.
        assertThat(read("Mail @nobody").text).isEqualTo("Mail @nobody")
        assertThat(read("Mail sara@example.com").text).isEqualTo("Mail sara@example.com")
    }

    @Test
    fun aChipTurnedOffKeepsItsWords() {
        val first = read("Plan the monday meeting")
        val monday = first.pieces.single()
        val kept = read("Plan the monday meeting", kept = setOf(monday.start))
        assertThat(kept.text).isEqualTo("Plan the monday meeting")
        assertThat(kept.scheduled).isNull()
    }

    @Test
    fun wordsThatAreNotDaysStayText() {
        assertThat(read("Read in 2 parts").text).isEqualTo("Read in 2 parts")
        assertThat(read("Call 31 feb").scheduled).isNull()
        assertThat(read("Write every word").recurring).isNull()
    }

    @Test
    fun theLineWrittenIsOneTheTasksPluginReads() {
        val read = read("Call Sara tomorrow p2 every week")
        val line =
            TaskLine.written(
                TaskFields(
                    text = read.text,
                    priority = read.priority,
                    recurring = read.recurring,
                    created = today.toString(),
                    scheduled = read.scheduled?.toString(),
                ),
            )
        assertThat(line).isEqualTo("- [ ] Call Sara ⏫ 🔁 every week ➕ 2026-12-09 ⏳ 2026-12-10")
    }
}

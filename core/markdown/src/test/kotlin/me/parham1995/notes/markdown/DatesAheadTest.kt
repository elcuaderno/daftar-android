package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/**
 * The tests every app must have of `dates-ahead.md` in daftar-linux's
 * `docs/specs/`, by name; `anAheadRuleRings` is with the other rules, in
 * `:core:obsidian`.
 */
class DatesAheadTest {
    private val today = LocalDate.of(2026, 12, 27)

    private fun marked(text: String) = DateFields.read(text, "Papers").map { it.day.toString() to it.label }

    private fun list(text: String) =
        DatesAhead.of(DateFields.read(text, "Papers").map { MarkedDay("House/Papers.md", it) }, today)

    @Test
    fun aFieldIsReadOnAnyLine() {
        assertThat(marked("- **Expires:** 2030-02-10 [expires:: 2030-02-10 Residence card]"))
            .containsExactly("2030-02-10" to "Residence card")
        assertThat(marked("| a [expires:: 2030-02-10 A] | [yearly:: 1990-05-04 B] |"))
            .containsExactly("2030-02-10" to "A", "1990-05-04" to "B")
            .inOrder()
        assertThat(marked("[Expires ::2030-02-10]")).containsExactly("2030-02-10" to "Papers")
    }

    @Test
    fun aDayThatIsNotRealIsText() {
        assertThat(marked("[expires:: 2030-02-30]")).isEmpty()
        assertThat(marked("[expires:: soon]")).isEmpty()
    }

    @Test
    fun codeIsNotRead() {
        assertThat(marked("```text\n[expires:: 2030-02-10]\n```")).isEmpty()
        assertThat(marked("`[expires:: 2030-02-10]`")).isEmpty()
        assertThat(marked("a %% [expires:: 2030-02-10] %% b\n\n%%\n[expires:: 2030-02-10]\n%%")).isEmpty()
        // What closes is read again after it.
        assertThat(marked("```text\nx\n```\n`x` %%y%% [expires:: 2030-02-10 A]")).hasSize(1)
    }

    @Test
    fun aLabelIsNeverTheLine() {
        val text = "# Alex Identity\n\n## Passport\n\n- Number X123 [expires:: 2030-03-15]"
        val found = DateFields.read(text, "Alex Identity").single()
        assertThat(found.label).isEqualTo("Passport · Alex Identity")
        assertThat(found.toString()).doesNotContain("X123")
        assertThat(found.line).isEqualTo(4)
        // Under the title itself, the title alone.
        assertThat(DateFields.read("# Lease\n\n[expires:: 2030-03-15]", "Lease").single().label).isEqualTo("Lease")
    }

    @Test
    fun aYearlyDayComesAgain() {
        fun next(day: String) = list("[yearly:: $day B]").ahead.single().let { it.day.toString() to it.years }
        assertThat(next("1990-05-04")).isEqualTo("2027-05-04" to 37)
        assertThat(next("1990-12-27")).isEqualTo("2026-12-27" to 36)
        assertThat(next("2000-02-29")).isEqualTo("2027-02-28" to 27)
        assertThat(next("2027-03-01")).isEqualTo("2027-03-01" to null)
    }

    @Test
    fun expiredIsKeptApart() {
        val list =
            list(
                "[expires:: 2026-12-26 a] [expires:: 2026-12-27 b] [expires:: 2027-12-27 c] [expires:: 2027-12-28 d]",
            )
        assertThat(list.expired.map { it.label }).containsExactly("a")
        assertThat(list.ahead.map { it.label }).containsExactly("b", "c").inOrder()
    }

    @Test
    fun aPropertyIsRead() {
        val found = DateFields.read("---\nexpires: 2027-02-01\n---\n", "Lease").single()
        assertThat(found).isEqualTo(DateField(DateKind.EXPIRES, LocalDate.of(2027, 2, 1), "Lease", 0))
        val several = "---\nexpires: [2027-02-01, 2028-02-01]\nyearly: 1990-05-04\n---\n"
        assertThat(marked(several)).containsExactly("2027-02-01" to "Papers", "1990-05-04" to "Papers")
    }

    @Test
    fun aLabelKeepsItsCodeSpans() {
        assertThat(marked("[expires:: 2030-02-10 The `a]b` key]")).containsExactly("2030-02-10" to "The `a]b` key")
    }

    @Test
    fun howFarIsWhole() {
        fun far(day: String) = HowFar.of(today, LocalDate.parse(day)).said
        assertThat(far("2026-12-27")).isEqualTo("today")
        assertThat(far("2026-12-28")).isEqualTo("tomorrow")
        assertThat(HowFar.of(today, today.plusDays(59)).said).isEqualTo("in 59 days")
        assertThat(far("2027-02-25")).isEqualTo("in 1 month")
        assertThat(far("2027-02-27")).isEqualTo("in 2 months")
    }

    @Test
    fun todayNamesTheNearOnes() {
        val list =
            list("[expires:: 2027-01-26 a] [expires:: 2027-01-27 b] [yearly:: 1990-12-28 c] [yearly:: 1990-12-29 d]")
        assertThat(DatesAhead.soon(list.ahead).map { it.label }).containsExactly("c", "a").inOrder()
    }

    private fun inlines(text: String): List<MdInline> =
        (MarkdownParser.parseNote(text).blocks.single() as MdBlock.Paragraph).inlines

    @Test
    fun theReaderDrawsAMark() {
        val drawn = inlines("Card [expires:: 2030-02-10 [[Card]] of Sara] here")
        assertThat(drawn).hasSize(3)
        val mark = drawn[1] as MdInline.DateMark
        assertThat(mark.day).isEqualTo(LocalDate.of(2030, 2, 10))
        assertThat(mark.label).isEqualTo("[[Card]] of Sara")
        assertThat(plainText(drawn)).isEqualTo("Card  here")
        assertThat(inlines("[expires:: soon]")).containsExactly(MdInline.Text("[expires:: soon]"))
    }

    /** A task's text is what its line is found again by, so the field stays in it as written. */
    @Test
    fun aTaskKeepsItsField() {
        val raw = "- [ ] Renew [expires:: 2030-02-10 Residence card] 📅 2028-12-01"
        val task = TaskExtractor.extract(MarkdownParser.parseNote(raw)).single()
        assertThat(task.text).isEqualTo("Renew [expires:: 2030-02-10 Residence card]")
        assertThat(task.due).isEqualTo("2028-12-01")
        assertThat(TaskLine.reschedule(raw, "2028-12-02")?.line).isEqualTo(raw.replace("2028-12-01", "2028-12-02"))
    }
}

package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate

/** The tests every app must have of `guided-review.md` in daftar-linux's `docs/specs/`, by name. */
class GuidedReviewTest {
    private val today = LocalDate.of(2026, 12, 27)
    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD)))

    private fun work(
        vararg lines: String,
        path: String = "Tasks/Work.md",
    ): WorkItems =
        WorkItems(
            TaskExtractor
                .extract(MarkdownParser.parseNote(lines.joinToString("\n")))
                .map { WorkTask.of(path, it) },
            emptyList(),
            statuses,
        )

    @Test
    fun theLateTasksAreTheOnesToDecide() {
        val late =
            GuidedReview.late(
                work(
                    "- [ ] A 📅 2026-12-10",
                    "- [ ] B ⏳ 2026-11-01",
                    "- [ ] C ⏳ 2026-12-01 📅 2027-01-05",
                    "- [/] D 📅 2026-12-10",
                    "- [w] E ⏳ 2026-12-01",
                    "- [ ] F [waiting:: Sara] ⏳ 2026-12-01",
                    "- [ ] G [reason:: no parts] ⏳ 2026-12-01",
                    "- [x] H 📅 2026-12-10 ✅ 2026-12-10",
                    "- [ ] I 📅 2026-12-27",
                ),
                today,
            )
        assertThat(late.map { it.task.text to it.daysLate }).containsExactly("B" to 56L, "A" to 17L).inOrder()
        assertThat(late.map { it.isLongLate }).containsExactly(true, false).inOrder()
    }

    @Test
    fun aDayChangesOnlyTheLateField() {
        assertThat(TaskLine.withLateDay("- [ ] Call ⏫ ⏳ 2026-12-06 📅 2026-12-10 ^c", "2026-12-30"))
            .isEqualTo("- [ ] Call ⏫ ⏳ 2026-12-06 📅 2026-12-30 ^c")
        assertThat(TaskLine.withLateDay("- [ ] Call ⏳ 2026-12-06", "2026-12-30"))
            .isEqualTo("- [ ] Call ⏳ 2026-12-30")
        // As it is written, in an order and with a spacing of its own.
        val raw = "  * [ ] Call [waiting:: a]  [waiting:: b]  📅2026-12-10  ➕ 2026-12-01 ⏫  ⏳ 2026-12-06  ^c "
        assertThat(TaskLine.withLateDay(raw, "2026-12-30")).isEqualTo(raw.replace("12-10", "12-30"))
        assertThat(TaskLine.undate(raw))
            .isEqualTo("  * [ ] Call [waiting:: a]  [waiting:: b]  ➕ 2026-12-01 ⏫  ^c ")
    }

    @Test
    fun somedayTakesTheDaysOff() {
        val edit = VaultEdits.setLateDay(0, "Call", "2026-12-10", null)
        assertThat(edit("- [ ] Call ➕ 2026-12-01 ⏳ 2026-12-06 📅 2026-12-10")).isEqualTo("- [ ] Call ➕ 2026-12-01")
        assertThrows(RepeatNeedsDay::class.java) { edit("- [ ] Call 🔁 every week 📅 2026-12-10") }
    }

    @Test
    fun theLightestDayIsTheEarliestOfTheFewest() {
        val lines =
            listOf("12-28", "12-28", "12-29", "12-31")
                .map { "- [ ] A ⏳ 2026-$it" } + List(3) { "- [ ] B 📅 2027-01-02" }

        fun lightest(lines: List<String>) = GuidedReview.lightest(work(*lines.toTypedArray()), today)
        assertThat(lightest(lines)).isEqualTo(LocalDate.of(2026, 12, 30))
        assertThat(lightest(lines + "- [ ] C ⏳ 2026-12-30")).isEqualTo(LocalDate.of(2027, 1, 1))
        assertThat(lightest(emptyList())).isEqualTo(LocalDate.of(2026, 12, 28))
    }

    @Test
    fun theShoppingListIsNotLate() {
        val work = work("- [ ] Bread ⏳ 2026-12-01", path = "Tasks/Shopping.md")
        assertThat(GuidedReview.late(work, today)).hasSize(1)
        assertThat(GuidedReview.late(work, today, shopping = "Tasks/Shopping.md")).isEmpty()
        // The vault's own tasks know which note it is.
        val named = WorkItems(work.tasks, emptyList(), statuses, shopping = "Tasks/Shopping.md")
        assertThat(GuidedReview.late(named, today)).isEmpty()
    }

    @Test
    fun threePrioritiesAtMost() {
        fun week(first: String) =
            work(
                "- [ ] A $first 📅 2026-12-28",
                "- [ ] B 🔺 📅 2026-12-28",
                "- [ ] C ⏫ 📅 2026-12-29",
                "- [ ] D 📅 2026-12-29",
            ).tasks
        assertThat(GuidedReview.mayChoose(week("⏫"))).isFalse()
        assertThat(GuidedReview.mayChoose(week("🔼"))).isTrue()
    }

    @Test
    fun aTaskThatMovedIsRefused() {
        val edit = VaultEdits.setLateDay(0, "Call Sara", "2026-12-06", "2026-12-30")
        assertThat(edit("- [ ] Call Sara ⏳ 2026-12-06")).isEqualTo("- [ ] Call Sara ⏳ 2026-12-30")
        assertThrows(TaskNotFound::class.java) { edit("- [ ] Call Reza ⏳ 2026-12-06") }
        // Given another day at the desk: the answer was for the day that is gone.
        assertThrows(TaskNotFound::class.java) { edit("- [ ] Call Sara ⏳ 2027-02-01") }
        // The same answer, landed once already.
        assertThat(edit("- [ ] Call Sara ⏳ 2026-12-30")).isNull()
    }

    @Test
    fun aStarGivesAndTakesThePriority() {
        assertThat(TaskLine.withPriority("- [ ] Call 🔁 every week 📅 2026-12-10 ^c", "⏫"))
            .isEqualTo("- [ ] Call ⏫ 🔁 every week 📅 2026-12-10 ^c")
        assertThat(TaskLine.withPriority("- [ ] Call 🔽 📅 2026-12-10", "⏫")).isEqualTo("- [ ] Call ⏫ 📅 2026-12-10")
        assertThat(TaskLine.withPriority("- [ ] Call 🔺 📅 2026-12-10", null)).isEqualTo("- [ ] Call 📅 2026-12-10")
        assertThat(TaskLine.withPriority("- [ ] Call ⏫", "⏫")).isNull()
    }

    @Test
    fun aTaskIsFoundAgainAtItsTurn() {
        val first = GuidedReview.late(work("- [ ] A 📅 2026-12-10", "- [ ] A 📅 2026-12-10"), today)[1]
        val now = GuidedReview.late(work("- [ ] New", "- [ ] A 📅 2026-12-10", "- [ ] A 📅 2026-12-10"), today)
        assertThat(GuidedReview.again(first, now)?.task?.line).isEqualTo(1)
        assertThat(GuidedReview.again(first, emptyList())).isNull()
    }

    @Test
    fun theWeekStartsToday() {
        val work =
            work("- [ ] A 📅 2027-01-03", "- [ ] B ⏳ 2026-12-27", "- [ ] C 📅 2027-01-04", "- [ ] D 📅 2026-12-20")
        assertThat(GuidedReview.week(work, today).map { it.day })
            .containsExactly(today, LocalDate.of(2027, 1, 3))
            .inOrder()
    }
}

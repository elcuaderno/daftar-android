package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TaskLineTest {
    @Test
    fun `ticks an open task and dates it`() {
        assertThat(TaskLine.complete("- [ ] Deploy the thing ➕ 2026-09-01", "2026-09-19"))
            .isEqualTo("- [x] Deploy the thing ➕ 2026-09-01 ✅ 2026-09-19")
    }

    @Test
    fun `in progress is an open state`() {
        assertThat(TaskLine.isOpen("    - [/] halfway")).isTrue()
        assertThat(TaskLine.complete("    - [/] halfway", "2026-09-19"))
            .isEqualTo("    - [x] halfway ✅ 2026-09-19")
    }

    @Test
    fun `a done or cancelled line cannot be completed again`() {
        assertThat(TaskLine.complete("- [x] done ✅ 2026-09-10", "2026-09-19")).isNull()
        assertThat(TaskLine.complete("- [-] cancelled", "2026-09-19")).isNull()
        assertThat(TaskLine.complete("not a task at all", "2026-09-19")).isNull()
    }

    @Test
    fun `a repeating task is recognised so it can be left alone`() {
        assertThat(TaskLine.isRecurring("- [ ] water the plants 🔁 every week ⏳ 2026-09-19")).isTrue()
        assertThat(TaskLine.isRecurring("- [ ] water the plants ⏳ 2026-09-19")).isFalse()
    }

    @Test
    fun `reads back exactly what the index stored`() {
        val raw = "    - [ ] Move [[Clusters|the five clusters]] to **Argo** ➕ 2026-09-01 ⏳ 2026-09-04"
        // Parsed on its own the indentation would read as a continuation, so
        // the reference here is the same line without it -- which is exactly
        // what indexedText does before parsing.
        val indexed = TaskExtractor.extract(MarkdownParser.parseNote(raw.trimStart())).single()

        assertThat(TaskLine.indexedText(raw)).isEqualTo(indexed.text)
        assertThat(TaskLine.indexedText(raw)).isEqualTo("Move the five clusters to Argo")
    }

    @Test
    fun `a repeat comes back, and the one just done is kept below it`() {
        val out = TaskLine.completeRecurring("- [ ] water the plants 🔁 every week ⏳ 2026-09-19", "2026-09-20")

        assertThat(out)
            .containsExactly(
                "- [ ] water the plants 🔁 every week ⏳ 2026-09-26",
                "- [x] water the plants 🔁 every week ⏳ 2026-09-19 ✅ 2026-09-20",
            ).inOrder()
    }

    @Test
    fun `every date moves together, so the gaps between them survive`() {
        val out =
            TaskLine.completeRecurring(
                "- [ ] rent 🔁 every month 🛫 2026-09-15 ⏳ 2026-09-18 📅 2026-09-20",
                "2026-09-20",
            )

        // Due leads: 20 September to 20 October is 30 days, and start and
        // scheduled move by the same 30.
        assertThat(out!!.first())
            .isEqualTo("- [ ] rent 🔁 every month 🛫 2026-10-15 ⏳ 2026-10-18 📅 2026-10-20")
    }

    @Test
    fun `when done counts from the day it was ticked`() {
        val out =
            TaskLine.completeRecurring(
                "- [ ] weigh in 🔁 every week when done ⏳ 2026-09-10",
                "2026-09-20",
            )

        assertThat(out!!.first()).isEqualTo("- [ ] weigh in 🔁 every week when done ⏳ 2026-09-27")
    }

    @Test
    fun `a repeat left for weeks comes back in the future, not in the past`() {
        val out = TaskLine.completeRecurring("- [ ] bins 🔁 every day ⏳ 2026-09-10", "2026-09-20")

        assertThat(out!!.first()).isEqualTo("- [ ] bins 🔁 every day ⏳ 2026-09-21")
    }

    @Test
    fun `the created date is left where it was`() {
        val out = TaskLine.completeRecurring("- [ ] tidy 🔁 every week ➕ 2026-01-01 ⏳ 2026-09-19", "2026-09-20")

        assertThat(out!!.first()).contains("➕ 2026-01-01")
        assertThat(out.first()).contains("⏳ 2026-09-26")
    }

    @Test
    fun `a rule it will not act on is ticked with no next occurrence rather than guessed at`() {
        assertThat(TaskLine.completeRecurring("- [ ] standup 🔁 every weekday ⏳ 2026-09-19", "2026-09-20"))
            .containsExactly("- [x] standup 🔁 every weekday ⏳ 2026-09-19 ✅ 2026-09-20")
        assertThat(TaskLine.completeRecurring("- [ ] x 🔁 every jalali week ⏳ 2026-09-19 ^id", "2026-09-20"))
            .containsExactly("- [x] x 🔁 every jalali week ⏳ 2026-09-19 ✅ 2026-09-20 ^id")
    }

    @Test
    fun `a repeat with no date has no next occurrence to describe`() {
        assertThat(TaskLine.completeRecurring("- [ ] someday 🔁 every week", "2026-09-20"))
            .containsExactly("- [x] someday 🔁 every week ✅ 2026-09-20")
    }

    @Test
    fun `a task that does not repeat is not this function's business`() {
        assertThat(TaskLine.completeRecurring("- [ ] plain ⏳ 2026-09-19", "2026-09-20")).isNull()
        assertThat(TaskLine.completeRecurring("- [x] done 🔁 every week ⏳ 2026-09-19", "2026-09-20")).isNull()
    }

    @Test
    fun `a task repeats by jalali only with a jalali rule it reads`() {
        fun jalali(line: String) = TaskExtractor.extract(MarkdownParser.parseNote(line)).single().repeatsByJalali
        assertThat(jalali("- [ ] Pay 🔁 every jalali month ⏳ 2027-01-02")).isTrue()
        assertThat(jalali("- [x] Pay 🔁 Every 3 Jalali Months when done ⏳ 2027-01-02 ✅ 2027-01-02")).isTrue()
        assertThat(jalali("- [ ] Pay 🔁 every jalali year 📅 2027-03-20")).isTrue()
        assertThat(jalali("- [ ] Pay 🔁 every month ⏳ 2027-01-02")).isFalse()
        assertThat(jalali("- [ ] Pay 🔁 every jalali week ⏳ 2027-01-02")).isFalse()
        assertThat(jalali("- [ ] Pay ⏳ 2027-01-02")).isFalse()
    }

    @Test
    fun `a jalali repeat keeps the day of the jalali month`() {
        fun next(
            line: String,
            today: String,
        ): String? = TaskLine.completeRecurring(line, today)?.first()

        // Dey 10 to Bahman 10; every month would give 2027-01-31.
        assertThat(next("- [ ] Pay 🔁 every jalali month ⏳ 2026-12-31", "2026-12-31"))
            .isEqualTo("- [ ] Pay 🔁 every jalali month ⏳ 2027-01-30")
        // Shahrivar 31 to Mehr 30.
        assertThat(next("- [ ] Pay 🔁 every jalali month ⏳ 2026-09-22", "2026-09-22"))
            .isEqualTo("- [ ] Pay 🔁 every jalali month ⏳ 2026-10-22")
        // 1403-12-30 to 1404-12-29: 1404 is not leap.
        assertThat(next("- [ ] Pay 🔁 every jalali year ⏳ 2025-03-20", "2025-03-20"))
            .isEqualTo("- [ ] Pay 🔁 every jalali year ⏳ 2026-03-20")
        // Shahrivar 10, stepped past Mehr 10 and Aban 10 to Azar 10.
        assertThat(next("- [ ] Pay 🔁 every jalali month ⏳ 2026-09-01", "2026-11-03"))
            .isEqualTo("- [ ] Pay 🔁 every jalali month ⏳ 2026-12-01")
        // From today, Aban 10, to Azar 10.
        assertThat(next("- [ ] Pay 🔁 every jalali month when done ⏳ 2026-10-01", "2026-11-01"))
            .isEqualTo("- [ ] Pay 🔁 every jalali month when done ⏳ 2026-12-01")
        // 📅 leads, Dey 12 to Bahman 12, 30 days; ⏳ moves by the same 30; ➕ never moves.
        assertThat(next("- [ ] Pay 🔁 every jalali month ➕ 2026-12-01 ⏳ 2026-12-31 📅 2027-01-02", "2026-12-31"))
            .isEqualTo("- [ ] Pay 🔁 every jalali month ➕ 2026-12-01 ⏳ 2027-01-30 📅 2027-02-01")
        // Dey 10 1405 to Farvardin 10 1406.
        assertThat(next("- [ ] Pay 🔁 every 3 jalali months ⏳ 2026-12-31", "2026-12-31"))
            .isEqualTo("- [ ] Pay 🔁 every 3 jalali months ⏳ 2027-03-30")

        assertThat(TaskLine.completeRecurring("- [ ] Pay 🔁 every jalali month ⏳ 2026-12-31", "2026-12-31")!!.last())
            .isEqualTo("- [x] Pay 🔁 every jalali month ⏳ 2026-12-31 ✅ 2026-12-31")
    }

    @Test
    fun `a jalali repeat moves the day named in its text`() {
        val next = { line: String, today: String -> TaskLine.completeRecurring(line, today)!!.first() }
        val named = "- [ ] Pay instalment of ۱۶ بهمن ۱۴۰۵ 🔁 every jalali month ⏳ 2027-02-05"
        assertThat(TaskLine.completeRecurring(named, "2027-02-05"))
            .containsExactly(
                "- [ ] Pay instalment of ۱۶ اسفند ۱۴۰۵ 🔁 every jalali month ⏳ 2027-03-07",
                "- [x] Pay instalment of ۱۶ بهمن ۱۴۰۵ 🔁 every jalali month ⏳ 2027-02-05 ✅ 2027-02-05",
            ).inOrder()
        // The ⏳ day named, 📅 leading.
        assertThat(next("- [ ] Pay of ۱۶ اسفند ۱۴۰۵ 🔁 every jalali month ⏳ 2027-03-07 📅 2027-03-08", "2027-03-07"))
            .isEqualTo("- [ ] Pay of ۱۶ فروردین ۱۴۰۶ 🔁 every jalali month ⏳ 2027-04-05 📅 2027-04-06")
        val withId = "- [ ] Pay of ۱۶ بهمن ۱۴۰۵ 🔁 every jalali month ⏳ 2027-02-05 🆔 pay1"
        assertThat(TaskLine.completeRecurring(withId, "2027-02-05"))
            .containsExactly(
                "- [ ] Pay of ۱۶ اسفند ۱۴۰۵ 🔁 every jalali month ⏳ 2027-03-07 🆔 pay1",
                "- [x] Pay of ۱۶ بهمن ۱۴۰۵ 🔁 every jalali month ⏳ 2027-02-05 ✅ 2027-02-05",
            ).inOrder()
        // Not a planned day: the text stays as written.
        assertThat(next("- [ ] Pay of ۱۷ اسفند ۱۴۰۵ 🔁 every jalali month ⏳ 2027-03-07", "2027-03-07"))
            .isEqualTo("- [ ] Pay of ۱۷ اسفند ۱۴۰۵ 🔁 every jalali month ⏳ 2027-04-05")
    }

    @Test
    fun `a repeat moves the day named in its text`() {
        val next = { line: String, today: String -> TaskLine.completeRecurring(line, today)!!.first() }
        val rent = "- [ ] Pay rent for 16 Dec 2026 🔁 every month ⏳ 2026-12-16"
        assertThat(TaskLine.completeRecurring(rent, "2026-12-16"))
            .containsExactly(
                "- [ ] Pay rent for 16 Jan 2027 🔁 every month ⏳ 2027-01-16",
                "- [x] Pay rent for 16 Dec 2026 🔁 every month ⏳ 2026-12-16 ✅ 2026-12-16",
            ).inOrder()
        assertThat(next("- [ ] Report of 30 September 2026 🔁 every week ⏳ 2026-09-30", "2026-09-30"))
            .isEqualTo("- [ ] Report of 7 October 2026 🔁 every week ⏳ 2026-10-07")
        assertThat(next("- [ ] Pay 06 Jan 2027 🔁 every day ⏳ 2027-01-06", "2027-01-06"))
            .isEqualTo("- [ ] Pay 07 Jan 2027 🔁 every day ⏳ 2027-01-07")
        val renew = "- [ ] Renew 2026-12-16 to 2027-01-15 🔁 every year ⏳ 2026-12-16 📅 2027-01-15"
        assertThat(next(renew, "2026-12-16"))
            .isEqualTo("- [ ] Renew 2027-12-16 to 2028-01-15 🔁 every year ⏳ 2027-12-16 📅 2028-01-15")
        // A Jalali day names the new day under any rule.
        assertThat(next("- [ ] Pay of ۱۶ اسفند ۱۴۰۵ 🔁 every month ⏳ 2027-03-07", "2027-03-07"))
            .isEqualTo("- [ ] Pay of ۱۸ فروردین ۱۴۰۶ 🔁 every month ⏳ 2027-04-07")
        // Another day, or a planned one inside a longer word, stays.
        val other = "- [ ] Pay 17 Dec 2026 and 116 Dec 2026 🔁 every month ⏳ 2026-12-16"
        assertThat(next(other, "2026-12-16"))
            .isEqualTo("- [ ] Pay 17 Dec 2026 and 116 Dec 2026 🔁 every month ⏳ 2027-01-16")
        assertThat(next("- [ ] Pay 16 Dec 20260 🔁 every month ⏳ 2026-12-16", "2026-12-16"))
            .isEqualTo("- [ ] Pay 16 Dec 20260 🔁 every month ⏳ 2027-01-16")
    }

    @Test
    fun `a jalali repeat off the calendar is finished without a next one`() {
        assertThat(TaskLine.completeRecurring("- [ ] Far 🔁 every 9000 jalali years ⏳ 2026-12-31", "2026-12-31"))
            .containsExactly("- [x] Far 🔁 every 9000 jalali years ⏳ 2026-12-31 ✅ 2026-12-31")
        assertThat(TaskLine.withStatus("- [ ] Far 🔁 every 9000 jalali years ⏳ 2026-12-31", 'x', "2026-12-31"))
            .containsExactly("- [x] Far 🔁 every 9000 jalali years ⏳ 2026-12-31 ✅ 2026-12-31")
    }

    @Test
    fun `a jalali week or day is refused, so the task is finished with no next one`() {
        assertThat(TaskLine.completeRecurring("- [ ] Pay 🔁 every jalali week ⏳ 2026-12-31", "2026-12-31"))
            .containsExactly("- [x] Pay 🔁 every jalali week ⏳ 2026-12-31 ✅ 2026-12-31")
        assertThat(TaskLine.completeRecurring("- [ ] Pay 🔁 every jalali day ⏳ 2026-12-31", "2026-12-31"))
            .containsExactly("- [x] Pay 🔁 every jalali day ⏳ 2026-12-31 ✅ 2026-12-31")
    }

    @Test
    fun `indentation of a nested repeat is kept on both lines`() {
        val out = TaskLine.completeRecurring("    - [ ] child 🔁 every day ⏳ 2026-09-19", "2026-09-20")

        assertThat(out!!).hasSize(2)
        assertThat(out.all { it.startsWith("    - [") }).isTrue()
    }

    @Test
    fun `a box with no space after it is not a task`() {
        listOf("- [x](https://example.com) a link", "- [A](Notes/A.md)", "- [ ]glued").forEach { line ->
            assertThat(TaskLine.isTask(line)).isFalse()
            assertThat(TaskLine.toggled(line, "2026-11-10")).isNull()
        }
        listOf("- [ ]", "- [ ] ", "- [ ]\ta tab", "1. [/] numbered").forEach { line ->
            assertThat(TaskLine.isTask(line)).isTrue()
        }
    }

    @Test
    fun `a signifier with a variation selector is read`() {
        // Some keyboards write U+FE0F after an emoji; the Tasks plugin reads the date all the same.
        assertThat(TaskLine.toggled("- [ ] Water 🔁\uFE0F every week ⏳\uFE0F 2026-11-10", "2026-11-10")?.first())
            .isEqualTo("- [ ] Water 🔁 every week ⏳ 2026-11-17")
        assertThat(TaskLine.toggled("- [x] Both ✅\uFE0F 2026-11-01 📅 2026-11-02", "2026-11-10"))
            .containsExactly("- [ ] Both 📅 2026-11-02")
        assertThat(TaskLine.reschedule("- [ ] Water ⏳\uFE0F 2026-11-10", "2026-11-12")?.line)
            .isEqualTo("- [ ] Water ⏳\uFE0F 2026-11-12")
    }

    @Test
    fun `an emoji with prose after it stays in the sentence`() {
        val line = "- [ ] Book ✅ the table for dinner ⏳ 2026-10-04"
        assertThat(TaskLine.indexedText(line)).isEqualTo("Book ✅ the table for dinner")
        assertThat(TaskLine.withStatus(line, '/', "2026-10-04"))
            .containsExactly("- [/] Book ✅ the table for dinner ⏳ 2026-10-04")
        assertThat(TaskLine.complete(line, "2026-10-04"))
            .isEqualTo("- [x] Book ✅ the table for dinner ⏳ 2026-10-04 ✅ 2026-10-04")
        assertThat(TaskLine.indexedText("- [ ] Call 📅 tomorrow morning")).isEqualTo("Call 📅 tomorrow morning")
        assertThat(TaskLine.indexedText("- [ ] 🔺 urgent thing")).isEqualTo("🔺 urgent thing")
        assertThat(TaskLine.indexedText("- [ ] Talk ⛔ ask again next week")).isEqualTo("Talk ⛔ ask again next week")
        // A second field of a kind is text, so neither is dropped.
        assertThat(TaskLine.indexedText("- [ ] Pay 📅 2026-12-01 then 📅 2026-12-05"))
            .isEqualTo("Pay 📅 2026-12-01 then")
    }

    @Test
    fun `a rule's on completion mark is a signifier`() {
        assertThat(TaskLine.toggled("- [ ] Bins 🔁 every day 🏁 delete 📅 2026-10-25", "2026-10-25")?.first())
            .isEqualTo("- [ ] Bins 🔁 every day 🏁 delete 📅 2026-10-26")
        assertThat(TaskLine.withId("- [ ] Bins 🏁 delete 🔁 every day 📅 2026-10-25", "b1"))
            .isEqualTo("- [ ] Bins 🔁 every day 🏁 delete 🆔 b1 📅 2026-10-25")
    }

    @Test
    fun `a new task is written from its fields`() {
        assertThat(TaskLine.written(TaskFields())).isNull()
        assertThat(TaskLine.written(TaskFields(text = "  \n "))).isNull()
        var fields = TaskFields(text = "  Call Sara\n about the trip ")
        assertThat(TaskLine.written(fields)).isEqualTo("- [ ] Call Sara about the trip")
        fields =
            fields.copy(priority = "⏫", created = "2026-11-11", scheduled = "2026-11-14", recurring = "every week")
        assertThat(TaskLine.written(fields))
            .isEqualTo("- [ ] Call Sara about the trip ⏫ 🔁 every week ➕ 2026-11-11 ⏳ 2026-11-14")
        // What it writes is a task the rest of the app reads as one.
        val line = TaskLine.written(fields)!!
        assertThat(TaskLine.isTask(line)).isTrue()
        assertThat(TaskLine.indexedText(line)).isEqualTo("Call Sara about the trip")
        assertThat(TaskLine.written(fields.copy(status = '/'))).startsWith("- [/] Call")
    }
}

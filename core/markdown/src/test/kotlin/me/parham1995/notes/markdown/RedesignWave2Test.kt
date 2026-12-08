package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The redesign's wave 2 on the phone (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17), the rules of core/markdown by the spec's
 * names: the place counts (10, 11), the Inbox (14), Today (16 to 20, 22),
 * the focus's empty state (48), Undo (49 to 51) and the robustness line
 * (65). Today is 2026-12-01, a Tuesday.
 */
class RedesignWave2Test {
    private val today = LocalDate.of(2026, 12, 1)

    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    private fun tasks(
        path: String,
        text: String,
    ): List<WorkTask> = TaskExtractor.extract(MarkdownParser.parseNote(text)).map { WorkTask.of(path, it) }

    private fun items(vararg notes: Pair<String, String>): WorkItems =
        WorkItems(notes.flatMap { (path, text) -> tasks(path, text) }, emptyList(), statuses)

    private val hatchup = Area("hatchup", "HatchUp", tasks = listOf("Tasks/HatchUp.md"))
    private val baly = Area("baly", "Baly", tasks = listOf("Tasks/Baly.md"))

    private val inbox =
        "## 2026-11-30\n\n- Call the bank\n    - about the card\n- Book the dentist\n\nA loose paragraph.\n\n## 2026-12-01\n"

    private val hatchupTasks =
        """
        - [ ] a 📅 2026-11-30
        - [ ] b ⏳ 2026-11-28
        - [ ] c 📅 2026-12-01
        - [ ] d ⏳ 2026-12-01 📅 2026-12-05
        - [/] e
        - [w] f [waiting:: Arian]
        - [x] g ✅ 2026-11-29
        """.trimIndent()

    private val jobs =
        JobSearch(
            listOf(
                JobApplication("Companies/A/A.md", "applied"),
                JobApplication("Companies/B/B.md", "screening"),
                JobApplication("Companies/C/C.md", "rejected"),
            ),
        )

    @Test
    fun eachPlaceCountsWhatItsRowSays() {
        val items = items("Tasks/HatchUp.md" to hatchupTasks)
        val counts = PlaceCounts.of(items, AreaMap(listOf(hatchup)), today, inbox = inbox, jobs = jobs)
        assertThat(counts.inbox).isEqualTo(3)
        assertThat(counts.today).isEqualTo(2)
        assertThat(counts.tasks).isEqualTo(5)
        assertThat(counts.areas["hatchup"]).isEqualTo(6)
        assertThat(counts.jobSearch).isEqualTo(1)
        val waitingToo =
            JobSearch(jobs.applications, waiting = listOf("applied", "screening"))
        assertThat(PlaceCounts.of(items, AreaMap(listOf(hatchup)), today, jobs = waitingToo).jobSearch).isEqualTo(0)
        // No inbox note is 0.
        assertThat(PlaceCounts.of(items, AreaMap(listOf(hatchup)), today).inbox).isEqualTo(0)
    }

    @Test
    fun theFocusNarrowsTheWorkCounts() {
        val items = items("Tasks/HatchUp.md" to hatchupTasks, "Tasks/Baly.md" to "- [ ] z 📅 2026-12-01")
        val map = AreaMap(listOf(hatchup, baly))
        val all = PlaceCounts.of(items, map, today, inbox = inbox)
        val focused = PlaceCounts.of(items, map, today, Focus.On("hatchup"), inbox = inbox)
        assertThat(all.today).isEqualTo(3)
        assertThat(focused.today).isEqualTo(2)
        assertThat(focused.areas["baly"]).isEqualTo(1)
        assertThat(all.inbox).isEqualTo(3)
        assertThat(focused.inbox).isEqualTo(3)
    }

    /**
     * The spec's list shows the first item as `Call the bank about the
     * card`; `Inbox::items`, which this ports, keeps the sub-item's list
     * mark in the joined text, so it reads `Call the bank - about the card`.
     */
    @Test
    fun theInboxListsItsItemsAndOpensTheNote() {
        val groups = Inbox.grouped(inbox)
        assertThat(groups.map { it.first }).containsExactly("2026-11-30")
        val items = groups.single().second
        assertThat(items.map { it.shown })
            .containsExactly("Call the bank about the card", "Book the dentist", "A loose paragraph.")
            .inOrder()
        assertThat(items[1].line).isEqualTo(4)
        assertThat(
            Inbox.grouped("## A\n\n- one\n\n## B\n\n- two\n").map { it.first },
        ).containsExactly("B", "A").inOrder()
        assertThat(Inbox.listed(inbox)).isEqualTo(items)
        assertThat(Inbox.path(null)).isEqualTo("Scratchpad.md")
        assertThat(Inbox.path(" Inbox/Later ")).isEqualTo("Inbox/Later.md")
    }

    @Test
    fun itemsAreListItemsParagraphsAndBlocks() {
        val note =
            "## 2026-10-29\n\n- Ask the host about a managed database\n" +
                "- [ ] Plan the secret rotation\n    with dynamic keys\n- Try the charts\n\n" +
                "## 2026-10-30\n\nRead the paper on queues.\nIt is about lag.\n\nTo do in the cluster:\n\n" +
                "- the playbooks\n- the network policy\n\n```sh\nkubectl get pods\n```\n"
        assertThat(Inbox.items(note).map { it.line + 1 to it.text })
            .containsExactly(
                3 to "Ask the host about a managed database",
                4 to "[ ] Plan the secret rotation with dynamic keys",
                6 to "Try the charts",
                10 to "Read the paper on queues. It is about lag.",
                13 to "To do in the cluster: - the playbooks - the network policy",
                18 to "```sh kubectl get pods ```",
            ).inOrder()
        val text = "---\ntags: [inbox]\n---\nLoose line\n\n---\n\n## Later\n* one\n\n  still one\n\n* two\r\n"
        assertThat(Inbox.items(text).map { Triple(it.line + 1, it.text, it.heading) })
            .containsExactly(
                Triple(4, "Loose line", null),
                Triple(9, "one still one", "Later"),
                Triple(13, "two", "Later"),
            ).inOrder()
    }

    private val seventeen =
        """
        - [ ] A 📅 2026-11-28
        - [ ] B ⏳ 2026-12-01
        - [/] C
        - [/] D ⏳ 2026-11-25
        - [ ] E ⏳ 2026-11-27
        - [w] F [waiting:: Arian] ⏳ 2026-11-20
        - [ ] G [reason:: visa first] ⏳ 2026-11-26
        - [ ] H 📅 2026-12-03
        - [w] I ⏳ 2026-12-10
        - [ ] J
        """.trimIndent()

    private fun texts(
        items: WorkItems,
        indexes: List<Int>,
    ) = indexes.map { items.tasks[it].text }

    @Test
    fun doTodayListsEachTaskOnce() {
        val items = items("Tasks/Personal.md" to seventeen)
        val lists = TodayLists.of(items, today)
        assertThat(texts(items, lists.doToday.map { it.task })).containsExactly("A", "B", "D", "C").inOrder()
        assertThat(lists.doToday.first().late).isEqualTo(3)
        assertThat(texts(items, lists.slipped)).containsExactly("E")
        assertThat(lists.waiting.map { it.who to texts(items, it.tasks) })
            .containsExactly("Arian" to listOf("F"), null to listOf("G"))
            .inOrder()
        assertThat(lists.chips())
            .containsExactly(
                TodayChip.IN_PROGRESS to 2,
                TodayChip.SLIPPED to 1,
                TodayChip.WAITING to 2,
            ).inOrder()
        val shown = lists.doToday.map { it.task } + lists.slipped + lists.waiting.flatMap { it.tasks }
        assertThat(shown).containsNoDuplicates()
        assertThat(texts(items, shown)).containsNoneOf("H", "I", "J")
    }

    @Test
    fun theFocusNarrowsToday() {
        val items = items("Tasks/Personal.md" to seventeen, "Tasks/HatchUp.md" to "- [ ] K 📅 2026-12-01")
        val personal = Area("personal", "Personal", tasks = listOf("Tasks/Personal.md"))
        val map = AreaMap(listOf(hatchup, personal))
        val lists = TodayLists.of(items, today) { map.shows(Focus.On("hatchup"), it.path) }
        assertThat(texts(items, lists.doToday.map { it.task })).containsExactly("K")
        assertThat(lists.hasSlippedOrWaiting).isFalse()
    }

    @Test
    fun theShortTodayHasItsPartsInOrder() {
        val busy = TodayLists.of(items("Tasks/Personal.md" to seventeen), today)
        val calm = TodayLists()

        fun short(
            lists: TodayLists,
            timeline: Boolean = true,
            applications: Boolean = true,
        ) = TodayPage.sections(TodayFacts(timeline, calendar = true, lists, applications), TodayLayout.SHORT)
        assertThat(short(busy))
            .containsExactly(
                TodaySection.TIMELINE,
                TodaySection.DO_TODAY,
                TodaySection.JOBS,
                TodaySection.SLIPPED_WAITING,
                TodaySection.LINKS,
            ).inOrder()
        assertThat(short(calm))
            .containsExactly(TodaySection.TIMELINE, TodaySection.CALM, TodaySection.JOBS, TodaySection.LINKS)
            .inOrder()
        assertThat(short(busy, timeline = false).first()).isEqualTo(TodaySection.MEETINGS)
        assertThat(short(busy, applications = false)).doesNotContain(TodaySection.JOBS)
        val full = TodayPage.sections(TodayFacts(true, true, busy, true, upcoming = true), TodayLayout.FULL)
        assertThat(full)
            .containsExactly(
                TodaySection.TIMELINE,
                TodaySection.OVERDUE,
                TodaySection.DUE_TODAY,
                TodaySection.IN_PROGRESS,
                TodaySection.MEETINGS,
                TodaySection.SLIPPED,
                TodaySection.WAITING,
                TodaySection.UPCOMING,
                TodaySection.JOBS,
            ).inOrder()
    }

    @Test
    fun theJobPartSaysWhenNothingIsBooked() {
        val now = ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, JobSearch.ZONE)
        val past = JobSearch(listOf(JobApplication("Companies/Perk/Perk.md", "screening", next = "2026-11-20T10:00")))
        assertThat(past.isEmpty).isFalse()
        assertThat(past.next(now)).isNull()
        val ahead =
            JobSearch(
                listOf(
                    JobApplication(
                        "Companies/Perk/Perk.md",
                        "screening",
                        next = "2026-12-03T15:30",
                        nextStep = "Recruiter call",
                    ),
                ),
            )
        val next = ahead.next(now)!!
        assertThat(next.event.application.company).isEqualTo("Perk")
        assertThat(next.more).isEqualTo(0)
        assertThat(JobSearch(emptyList()).isEmpty).isTrue()
        // A day alone is ahead all that day.
        val todayOnly = JobSearch(listOf(JobApplication("Companies/X/X.md", "offer", next = "2026-12-01")))
        assertThat(todayOnly.next(now.withHour(20))).isNotNull()
    }

    @Test
    fun aTimeIsReadWithOrWithoutItsClock() {
        assertThat(JobSearch.parseTime("2026-11-10T15:30")?.second).isTrue()
        assertThat(JobSearch.parseTime("2026-11-10 15:30:20")?.first?.second).isEqualTo(20)
        assertThat(JobSearch.parseTime("\"2026-11-10\"")?.second).isFalse()
        assertThat(JobSearch.parseTime("2026-11-10T25:00")).isNull()
        assertThat(JobSearch.parseTime("2026-02-30")).isNull()
        assertThat(JobSearch.parseTime("soon")).isNull()
        assertThat(
            JobSearch
                .parseTime("2026-11-10T15:30")!!
                .first
                .toInstant()
                .toString(),
        ).isEqualTo("2026-11-10T14:30:00Z")
    }

    @Test
    fun theLinksNameTheNewestReview() {
        val newest =
            WeeklyReview.newest(listOf("Reviews/2026-11-14 to 2026-11-20.md", "Reviews/2026-11-21 to 2026-11-27.md"))
        assertThat(newest?.path).isEqualTo("Reviews/2026-11-21 to 2026-11-27.md")
        assertThat(WeeklyReview.newest(listOf("Notes/a.md"))).isNull()
    }

    @Test
    fun theNewestReviewIsTheOneThatEndsLast() {
        val paths =
            listOf(
                "Reviews/2026-10-24 to 2026-10-30.md",
                "Reviews/2026-10-31 to 2026-11-06.md",
                "Reviews/Old/2027-01-01 to 2027-01-07.md",
                "Reviews/Notes.md",
                "Reviews/2026-13-01 to 2026-13-07.md",
                "Elsewhere/2027-02-01 to 2027-02-07.md",
                "Reviews/2026-11-06 to 2026-10-31.md",
            )
        assertThat(WeeklyReview.newest(paths)?.path).isEqualTo("Reviews/2026-10-31 to 2026-11-06.md")
        assertThat(WeeklyReview.newest(emptyList())).isNull()
    }

    @Test
    fun theLayoutIsTheSetting() {
        assertThat(TodayLayout.parse("full")).isEqualTo(TodayLayout.FULL)
        assertThat(TodayLayout.parse("Full")).isEqualTo(TodayLayout.SHORT)
        assertThat(TodayLayout.parse("compact")).isEqualTo(TodayLayout.SHORT)
        assertThat(TodayLayout.parse(null)).isEqualTo(TodayLayout.SHORT)
    }

    /** The card's counts and rows; the tick and its Undo are the store's and the view's (`HomeTodayCardTest`). */
    @Test
    fun theHomeCardShowsThreeRows() {
        val items = items("Tasks/Personal.md" to seventeen)
        val lists = TodayLists.of(items, today)
        assertThat(Triple(lists.overdue, lists.due, lists.inProgress)).isEqualTo(Triple(1, 1, 2))
        assertThat(texts(items, lists.doToday.take(3).map { it.task })).containsExactly("A", "B", "D").inOrder()
        val b = "- [ ] B ⏳ 2026-12-01"
        assertThat(TaskLine.toggled(b, "2026-12-01", statuses)).containsExactly("- [x] B ⏳ 2026-12-01 ✅ 2026-12-01")
    }

    @Test
    fun theFocusSaysWhatItHides() {
        val state = EmptyStates.narrowed("HatchUp", unfocusedEmpty = false)!!
        assertThat(state.title).isEqualTo("Nothing in HatchUp")
        assertThat(state.line).isEqualTo("The focus shows HatchUp only.")
        assertThat(state.action).isEqualTo(EmptyAction.ClearFocus)
        assertThat(EmptyStates.narrowed("HatchUp", unfocusedEmpty = true)).isNull()
    }

    @Test
    fun theInboxSaysWhyItIsEmpty() {
        assertThat(EmptyStates.inbox(true, "Scratchpad.md").title).isEqualTo("Inbox zero")
        assertThat(EmptyStates.inbox(true, "Scratchpad.md").action).isEqualTo(EmptyAction.Capture)
        val none = EmptyStates.inbox(false, "Scratchpad.md")
        assertThat(none.title).isEqualTo("No inbox yet")
        assertThat(none.line).isEqualTo("Capture writes to Scratchpad.md, and each item waits here until it moves.")
        // A read-only vault offers no Capture.
        assertThat(EmptyStates.inbox(true, "Scratchpad.md", writable = false).action).isNull()
        assertThat(EmptyStates.settingsSearch(" zzz ").title).isEqualTo("No setting matches “zzz”")
    }

    // Undo (17.9), on the Mac's fixture.

    private val undoDay = LocalDate.of(2026, 10, 26)
    private val note =
        "# Work\n\n- [ ] Book the train 📅 2026-10-26\n- [ ] Water the plants 🔁 every week 📅 2026-10-26\n- [/] Write the report\n\nThe end.\n"

    private fun ticked(
        text: String,
        line: Int,
    ): String {
        val lines = text.split('\n').toMutableList()
        val raw = lines[line]
        val cr = raw.endsWith("\r")
        val done = TaskLine.toggled(raw.removeSuffix("\r"), undoDay.toString())!!.map { if (cr) "$it\r" else it }
        lines.removeAt(line)
        lines.addAll(line, done)
        return lines.joinToString("\n")
    }

    private fun receipt(
        old: String,
        new: String,
        what: EditUndo.What = EditUndo.What.Tick,
    ) = EditUndo.receipt("Work.md", old, new, what, TaskStatuses.DEFAULT, undoDay)

    @Test
    fun aTickIsTakenBackToTheSameBytes() {
        val new = ticked(note, 2)
        val undo = receipt(note, new)!!
        assertThat(undo.line).isEqualTo(2)
        assertThat(undo.before).containsExactly("- [ ] Book the train 📅 2026-10-26")
        assertThat(undo.after).containsExactly("- [x] Book the train 📅 2026-10-26 ✅ 2026-10-26")
        assertThat(undo.said).isEqualTo("Completed: Book the train")
        assertThat(undo.action).isEqualTo("Complete Task")
        assertThat(EditUndo.reverted(new, undo)).isEqualTo(note)
    }

    @Test
    fun aRepeatingTaskThatBecameTwoLinesIsOneAgain() {
        val new = ticked(note, 3)
        val undo = receipt(note, new)!!
        assertThat(undo.before).hasSize(1)
        assertThat(undo.after).hasSize(2)
        assertThat(undo.said).isEqualTo("Completed: Water the plants")
        assertThat(EditUndo.reverted(new, undo)).isEqualTo(note)
    }

    @Test
    fun nothingChangedIsNoReceipt() {
        assertThat(receipt(note, note)).isNull()
    }

    @Test
    fun aNoteWithCarriageReturnsKeepsThem() {
        val old = note.replace("\n", "\r\n")
        val new = ticked(old, 3)
        val undo = receipt(old, new)!!
        assertThat(undo.after.all { it.endsWith("\r") }).isTrue()
        assertThat(undo.said).isEqualTo("Completed: Water the plants")
        assertThat(EditUndo.reverted(new, undo)).isEqualTo(old)
    }

    @Test
    fun aLineEditedInBetweenIsRefused() {
        val new = ticked(note, 2)
        val undo = receipt(note, new)!!
        val later = new.replace("Book the train", "Book the night train")
        assertThrows(TextMoved::class.java) { EditUndo.reverted(later, undo) }
        assertThrows(TextMoved::class.java) { EditUndo.reverted(note, undo) }
        assertThrows(TextMoved::class.java) { EditUndo.reverted("", undo) }
    }

    @Test
    fun aLineAddedAboveIsRefused() {
        val new = ticked(note, 2)
        val undo = receipt(note, new)!!
        assertThrows(TextMoved::class.java) { EditUndo.reverted("A new first line\n$new", undo) }
    }

    @Test
    fun aChangeElsewhereInTheNoteIsKept() {
        val new = ticked(note, 2)
        val undo = receipt(note, new)!!
        val later = new.replace("The end.", "The end, written since.")
        assertThat(EditUndo.reverted(later, undo)).isEqualTo(note.replace("The end.", "The end, written since."))
    }

    @Test
    fun aNewTaskGoesAgain() {
        val new = VaultEdits.addUnder("Work", "- [ ] Call the bank ➕ 2026-10-26")(note)!!
        val undo = receipt(note, new, EditUndo.What.Added("Work"))!!
        assertThat(undo.said).isEqualTo("Added the task to Work.")
        assertThat(undo.action).isEqualTo("Add Task")
        assertThat(EditUndo.reverted(new, undo)).isEqualTo(note)
        listOf("", "One line").forEach { old ->
            val added = VaultEdits.append("- [ ] Call the bank")(old)!!
            assertThat(EditUndo.reverted(added, receipt(old, added, EditUndo.What.Added("Work"))!!)).isEqualTo(old)
        }
    }

    @Test
    fun sortedTasksGoBackToTheirOrder() {
        val old = "## A\n\n- [ ] one\n- [x] two ✅ 2026-10-20\n- [ ] three\n- [-] four\n\ntext\n"
        val new = TaskSorter.sort(old)!!
        val undo = receipt(old, new, EditUndo.What.Sorted("Work"))!!
        assertThat(undo.said).isEqualTo("Sorted the tasks of Work.")
        assertThat(EditUndo.reverted(new, undo)).isEqualTo(old)
    }

    @Test
    fun linesOnlyTakenAwayKeepALineToKnowThePlaceBy() {
        val cases = listOf("a\nb\nc" to "a\nc", "a\nb" to "b", "a\nb" to "a", "a\nb\n" to "", "a\na\na" to "a")
        cases.forEach { (old, new) ->
            val undo = receipt(old, new, EditUndo.What.Form)!!
            assertThat(undo.after).isNotEmpty()
            assertThat(EditUndo.reverted(new, undo)).isEqualTo(old)
        }
        val bare = EditUndo("x.md", 0, listOf("a"), emptyList(), "", "")
        assertThrows(TextMoved::class.java) { EditUndo.reverted("b", bare) }
    }

    @Test
    fun eachEditSaysWhatItDid() {
        val review =
            TaskStatuses.of(
                emptyList(),
                listOf(TaskStatus('r', "In Review", 'x', StatusType.IN_PROGRESS, TaskCategory.STARTED)),
            )

        fun label(
            what: EditUndo.What,
            line: String,
            statuses: TaskStatuses = TaskStatuses.DEFAULT,
        ): Pair<String, String> {
            val new = note.replace("- [ ] Book the train 📅 2026-10-26", line)
            val undo = EditUndo.receipt("Work.md", note, new, what, statuses, undoDay)!!
            assertThat(EditUndo.reverted(new, undo)).isEqualTo(note)
            return undo.said to undo.action
        }
        assertThat(label(EditUndo.What.Status, "- [x] Book the train 📅 2026-10-26 ✅ 2026-10-26"))
            .isEqualTo("Completed: Book the train" to "Complete Task")
        assertThat(label(EditUndo.What.Status, "- [-] Book the train [reason:: No train] 📅 2026-10-26 ❌ 2026-10-26"))
            .isEqualTo("Cancelled: Book the train" to "Cancel Task")
        assertThat(label(EditUndo.What.Status, "- [/] Book the train 📅 2026-10-26"))
            .isEqualTo("In Progress: Book the train" to "Change Status")
        assertThat(label(EditUndo.What.Postpone, "- [ ] Book the train 📅 2026-10-28"))
            .isEqualTo("Postponed to Wed: Book the train" to "Postpone Task")
        assertThat(label(EditUndo.What.Move("2026-10-27"), "- [ ] Book the train 📅 2026-10-27"))
            .isEqualTo("Moved to tomorrow: Book the train" to "Move Task")
        assertThat(label(EditUndo.What.Move(null), "- [ ] Book the train"))
            .isEqualTo("No date: Book the train" to "Move Task")
        assertThat(label(EditUndo.What.Status, "- [r] Book the train 📅 2026-10-26", review))
            .isEqualTo("In Review: Book the train" to "Change Status")
        val done = ticked(note, 2)
        val open = done.replace("- [x] Book the train 📅 2026-10-26 ✅ 2026-10-26", "- [ ] Book the train 📅 2026-10-26")
        assertThat(receipt(done, open)?.said).isEqualTo("Reopened: Book the train")
        assertThat(label(EditUndo.What.Form, "- [ ] Book the train ⏫ 📅 2026-10-26"))
            .isEqualTo("Changed: Book the train" to "Edit Task")
        val epic = "---\ntype: epic\nstatus: active\n---\n# Pathinnova\n"
        val moved = epic.replace("status: active", "status: done")
        val undo = EditUndo.receipt("Pathinnova.md", epic, moved, EditUndo.What.EpicMove("Pathinnova", "done"))!!
        assertThat(undo.said to undo.action).isEqualTo("Moved Pathinnova to Done." to "Move Epic")
        assertThat(EditUndo.reverted(moved, undo)).isEqualTo(epic)
    }

    @Test
    fun aLongTaskIsCutInTheNotice() {
        val long = "- [ ] " + "word ".repeat(30) + "[[Some Note|its label]]"
        val said = receipt(long, ticked(long, 0))!!.said
        assertThat(said).startsWith("Completed: word word")
        assertThat(said).endsWith("…")
        assertThat(said.length).isAtMost("Completed: ".length + EditUndo.LONGEST)
    }

    @Test
    fun aNoticeStaysAsLongAsItTakesToRead() {
        assertThat(NoticeTime.seconds("Pulled")).isEqualTo(5.0)
        assertThat(NoticeTime.seconds("Completed: Book the train", undo = true)).isEqualTo(8.0)
        assertThat(NoticeTime.seconds("Nothing was written.", failure = true)).isEqualTo(8.0)
        assertThat(NoticeTime.seconds("word ".repeat(500))).isEqualTo(20.0)
        assertThat(NoticeTime.seconds("Nothing was pushed.", failure = true, choice = true)).isEqualTo(20.0)
        var last = 0.0
        (1..80).forEach { words ->
            val now = NoticeTime.seconds("word ".repeat(words))
            assertThat(now).isAtLeast(last)
            last = now
        }
    }

    /** Section 17.13: made-up input never fails, Today shows each task once, and an undo never changes a line outside its receipt. */
    @Test
    fun theRedesignsRulesNeverFail() {
        val random = java.util.Random(7)
        val pieces =
            listOf(
                "- [ ] t",
                "- [x] d",
                "- [/] p",
                "- [w] w",
                "📅 2026-11-30",
                "⏳ 2026-12-01",
                "[waiting:: x]",
                "# h",
                "",
                "text",
            )
        repeat(200) {
            val text =
                (1..random.nextInt(12)).joinToString("\n") {
                    pieces[random.nextInt(pieces.size)] + " " +
                        pieces[random.nextInt(pieces.size)]
                }
            Inbox.items(text)
            val items = items("Tasks/X.md" to text)
            val lists = TodayLists.of(items, today)
            val shown = lists.doToday.map { it.task } + lists.slipped + lists.waiting.flatMap { it.tasks }
            assertThat(shown).containsNoDuplicates()
            PlaceCounts.of(items, AreaMap(listOf(hatchup), listOf("Tasks/X.md")), today, inbox = text)
            assertThat(AreaMap(listOf(hatchup, baly)).areaOf(text.take(20))?.id).isAnyOf(null, "hatchup", "baly")
            val other = text.replaceFirst("t", "T")
            val undo = EditUndo.receipt("x.md", text, other, EditUndo.What.Form)
            if (undo != null) assertThat(EditUndo.reverted(other, undo)).isEqualTo(text)
        }
    }
}

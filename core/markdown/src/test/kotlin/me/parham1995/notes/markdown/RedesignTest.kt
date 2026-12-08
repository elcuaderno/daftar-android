package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.LocalDate

/**
 * The redesign's wave 1 on the phone (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17): Upcoming (15), the page header (23 to 25) and
 * the empty states (40 to 47), by the spec's names. Today is 2026-12-01, a
 * Tuesday.
 */
class RedesignTest {
    private val today = LocalDate.of(2026, 12, 1)

    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    private fun items(
        text: String,
        path: String = "Tasks/Personal.md",
        statuses: TaskStatuses = this.statuses,
    ): WorkItems =
        WorkItems(
            TaskExtractor.extract(MarkdownParser.parseNote(text)).map { WorkTask.of(path, it) },
            emptyList(),
            statuses,
        )

    private fun WorkItems.days() =
        upcoming(today).associate { day ->
            day.day.toString() to
                day.tasks.map { tasks[it].text }
        }

    /**
     * The spec writes `i` as `- [w] i ⏳ 2026-12-03 [waiting:: Arian]`; this
     * app reads a task's dates only after its fields, the order
     * `work-items.md` section 3 writes them in, so the field is put first.
     */
    @Test
    fun upcomingIsTheNextSevenDays() {
        val items =
            items(
                """
                - [ ] a 📅 2026-11-30
                - [ ] b ⏳ 2026-11-28
                - [ ] c ⏳ 2026-11-25 📅 2026-12-04
                - [ ] d 📅 2026-12-01
                - [ ] e ⏳ 2026-12-02
                - [ ] f 📅 2026-12-08
                - [ ] g 📅 2026-12-09
                - [x] h 📅 2026-12-03 ✅ 2026-11-30
                - [w] i [waiting:: Arian] ⏳ 2026-12-03
                - [ ] j 🛫 2026-12-05
                """.trimIndent(),
            )
        val days = items.days()
        assertThat(days.keys).containsExactly("2026-12-02", "2026-12-03", "2026-12-04", "2026-12-08").inOrder()
        assertThat(days.values.toList()).containsExactly(listOf("e"), listOf("i"), listOf("c"), listOf("f")).inOrder()
        val count = items.upcoming(today).sumOf { it.tasks.size }
        assertThat(PageHeader.say(PageHeader.Page.Upcoming(count))).isEqualTo("4 tasks in 7 days")

        val order = items("- [ ] p ⏳ 2026-12-02\n- [ ] q 📅 2026-12-02\n").days()
        assertThat(order["2026-12-02"]).containsExactly("q", "p").inOrder()
    }

    /**
     * The Today part of test 10 (`eachPlaceCountsWhatItsRowSays`), which the
     * Home tab's badge shows in wave 1: a overdue and c due; b has slipped,
     * d's later `📅` wins over its `⏳` today, and e and f have no day.
     */
    @Test
    fun theTodayCountIsOverdueAndDue() {
        val tasks =
            TaskExtractor.extract(
                MarkdownParser.parseNote(
                    """
                    - [ ] a 📅 2026-11-30
                    - [ ] b ⏳ 2026-11-28
                    - [ ] c 📅 2026-12-01
                    - [ ] d ⏳ 2026-12-01 📅 2026-12-05
                    - [/] e
                    - [w] f [waiting:: Arian]
                    """.trimIndent(),
                ),
            )
        assertThat(tasks.filter { TodayCount.counts(it.due, it.scheduled, today) }.map { it.text })
            .containsExactly("a", "c")
            .inOrder()
        assertThat(TodayCount.counts("not a date", "2026-12-01", today)).isTrue()
    }

    @Test
    fun theSummaryCountsWhatThePageShows() {
        val items =
            items(
                "- [ ] a\n- [ ] b ⏳ 2026-12-02\n- [ ] c 🛫 2026-11-30\n- [w] d\n" +
                    "- [ ] e [waiting:: Arian]\n- [ ] f ⛔ g1\n- [ ] g 🆔 g1\n",
                path = "Tasks/T.md",
            )
        val ready = items.ready(today)
        assertThat(
            PageHeader.say(PageHeader.Page.Ready(ready.sumOf { it.tasks.size }, ready.map { it.path }.distinct().size)),
        ).isEqualTo("4 tasks to do now · in 1 note")
        val waiting = items.waiting()
        assertThat(
            PageHeader.say(
                PageHeader.Page.Waiting(
                    waiting.sumOf { it.tasks.size },
                    waiting.count {
                        it.who !=
                            null
                    },
                ),
            ),
        ).isEqualTo("2 tasks waiting · on 1 person")
        assertThat(PageHeader.say(PageHeader.Page.Epics(1, 0))).isEqualTo("1 open")
    }

    @Test
    fun aZeroPartIsLeftOutButTheFirst() {
        assertThat(PageHeader.say(PageHeader.Page.Ready(0, 0))).isEqualTo("0 tasks to do now")
        assertThat(PageHeader.say(PageHeader.Page.Board(3, 0))).isEqualTo("3 open")
        assertThat(PageHeader.say(PageHeader.Page.Board(31, 6))).isEqualTo("31 open · 6 closed in 14 days")
        assertThat(
            PageHeader.say(PageHeader.Page.Board(31, 6, allClosed = true, note = "Work")),
        ).isEqualTo("31 open · 6 closed · in Work")
    }

    @Test
    fun oneIsSingular() {
        assertThat(PageHeader.say(PageHeader.Page.Ready(1, 1))).isEqualTo("1 task to do now · in 1 note")
        assertThat(PageHeader.say(PageHeader.Page.Inbox(1))).isEqualTo("1 item")
        assertThat(
            PageHeader.say(PageHeader.Page.Today(today, meetings = 1)),
        ).isEqualTo("Tuesday 1 December · 1 meeting")
    }

    @Test
    fun todaysSummaryNamesTheDay() {
        assertThat(PageHeader.say(PageHeader.Page.Today(today, due = 2))).isEqualTo("Tuesday 1 December · 2 due")
        assertThat(PageHeader.say(PageHeader.Page.Today(today, due = 2, jalali = Jalali.long(today))))
            .isEqualTo("Tuesday 1 December (${Jalali.long(today)}) · 2 due")
        assertThat(PageHeader.say(PageHeader.Page.Today(today, meetings = 3, due = 2, free = "3h 30m")))
            .isEqualTo("Tuesday 1 December · 3 meetings · 2 due · free 3h 30m")
    }

    @Test
    fun everyPlaceHasOneEmptyState() {
        fun check(
            state: EmptyState,
            icon: String,
            title: String,
            line: String,
            action: EmptyAction?,
        ) {
            assertThat(state.icon).isEqualTo(icon)
            assertThat(state.title).isEqualTo(title)
            assertThat(state.line).isEqualTo(line)
            assertThat(state.action).isEqualTo(action)
        }
        check(
            EmptyStates.calendar(
                weekNoteThere = false,
                folder = "Calendar",
                phone = true,
                weekNote = "Calendar/2026-W49.md",
            )!!,
            "calendar",
            "No calendar chosen",
            "Choose the phone's calendars and Daftar writes Calendar/2026-W49.md for the other devices.",
            EmptyAction.ChooseCalendars,
        )
        check(
            EmptyStates.upcoming(),
            "upcoming",
            "Nothing coming up",
            "No open task is due or scheduled in the next 7 days.",
            EmptyAction.NewTask,
        )
        check(
            EmptyStates.epics(),
            "epics",
            "No epics",
            "An epic is a note whose front matter has type: epic; its tasks name it, sit under a heading that links to it, or are in it.",
            EmptyAction.NewEpicNote,
        )
        check(
            EmptyStates.epics(closed = 9),
            "epics",
            "Every epic is closed",
            "9 closed epics are folded in Closed.",
            EmptyAction.ShowClosed,
        )
        assertThat(EmptyStates.epics(closed = 1).line).isEqualTo("1 closed epic is folded in Closed.")
        assertThat(
            EmptyStates.epicNoteText(listOf("active", "done")),
        ).isEqualTo("---\ntype: epic\nstatus: active\n---\n")
        check(
            EmptyStates.jobSearch(today),
            "jobs",
            "No applications",
            "An application is a note with a job_stage property, such as job_stage: applied.",
            EmptyAction.NewNote("", "---\njob_stage: applied\njob_applied: 2026-12-01\n---\n"),
        )
        check(
            EmptyStates.cards("Learning/Interview-Preparation", 0, null, today),
            "cards",
            "No cards",
            "A card is a heading in Learning/Interview-Preparation, and its section is the answer.",
            null,
        )
        check(
            EmptyStates.cards("d", 212, LocalDate.of(2026, 12, 4), today),
            "cards",
            "No cards are due",
            "The next is due Fri 4 Dec.",
            null,
        )
        check(
            EmptyStates.cards("d", 212, today.plusDays(1), today, reviewed = 7),
            "cards",
            "Done for now",
            "7 cards reviewed. The next is due tomorrow.",
            EmptyAction.Close,
        )
        check(
            EmptyStates.firstRun(phone = true),
            "vault",
            "Choose a vault",
            "A vault is a folder of Markdown notes, usually a Git repository.",
            EmptyAction.AddVault,
        )
        assertThat(EmptyStates.firstRun(phone = false).action).isEqualTo(EmptyAction.OpenVault)
        check(
            EmptyStates.noNotes("org"),
            "vault",
            "This vault has no notes yet",
            "org holds no Markdown file.",
            EmptyAction.NewNote(),
        )
        check(
            EmptyStates.notSynced(),
            "vault",
            "Not synced yet",
            "Pull down to sync, or wait for the first sync to finish.",
            null,
        )
    }

    @Test
    fun theBoardSaysWhyItIsEmpty() {
        val checklists = EmptyStates.board(query = "call", checklistsHidden = true)
        assertThat(checklists.title).isEqualTo("No task matches “call”")
        assertThat(checklists.action).isEqualTo(EmptyAction.ShowChecklists)
        val inNote = EmptyStates.board(query = "call", note = "Work")
        assertThat(inNote.line).isEqualTo("In Work. Clear the filter, or look in all notes.")
        assertThat(inNote.action).isEqualTo(EmptyAction.ShowAllNotes)
        assertThat(EmptyStates.board(query = "call").action).isEqualTo(EmptyAction.ClearFilter)
        assertThat(EmptyStates.board(query = "call").line).isEqualTo("Clear the filter to see every task.")
        assertThat(EmptyStates.board(note = "Work").title).isEqualTo("No open tasks in Work")
        assertThat(EmptyStates.board(checklistsHidden = true).title).isEqualTo("No dated tasks")
        val closed = EmptyStates.board(anyOpen = false)
        assertThat(closed.title).isEqualTo("Nothing open")
        assertThat(closed.action).isEqualTo(EmptyAction.NewTask)
        val none = EmptyStates.board(anyTask = false, anyOpen = false)
        assertThat(none.title).isEqualTo("No tasks")
        assertThat(none.line).isEqualTo("A task is a line like - [ ] Call Sara 📅 2026-11-02 in any note.")
        assertThat(EmptyStates.board(query = "  call  ").title).isEqualTo("No task matches “call”")
    }

    @Test
    fun waitingNamesTheVaultsOnHoldSymbol() {
        assertThat(EmptyStates.waiting(statuses.onHold?.symbol).line).startsWith("Mark a task [w], or add")
        assertThat(
            EmptyStates.waiting(TaskStatuses.DEFAULT.onHold?.symbol).line,
        ).startsWith("Add [waiting:: Name] to a task")
    }

    @Test
    fun readySaysWhenTheNextTaskStarts() {
        val items = items("- [w] a\n- [ ] b ⏳ 2026-12-04\n- [ ] c ⛔ x1\n- [ ] d 🆔 x1 🛫 2026-12-02\n")
        assertThat(items.ready(today)).isEmpty()
        val state = EmptyStates.ready(items.waiting().sumOf { it.tasks.size }, items.nextStart(today), today)
        assertThat(state.line).isEqualTo("No task can be started today. 1 waits on someone. The next starts tomorrow.")
        assertThat(EmptyStates.ready(2, null, today).line).isEqualTo("No task can be started today. 2 wait on someone.")
        assertThat(state.action).isEqualTo(EmptyAction.ShowUpcoming)
    }

    @Test
    fun todaySaysTheNextDatedTask() {
        val items = items("- [ ] Pay rent 📅 2026-12-03\n- [ ] File taxes ⏳ 2026-12-10\n")
        val first = items.upcoming(today).firstOrNull()?.let { items.tasks[it.tasks.first()] }
        val state = EmptyStates.doToday(first?.text, first?.let(WorkItems::dayOf), today)
        assertThat(state.line).isEqualTo("Next: Pay rent Thu 3 Dec.")
        assertThat(state.action).isEqualTo(EmptyAction.ShowUpcoming)
        assertThat(EmptyStates.doToday(null, null, today).line).isEqualTo("No open task has a date.")
    }

    @Test
    fun searchOffersMeaningOrANewNote() {
        val meaning = EmptyStates.search("  tram pass ", meaning = true)
        assertThat(meaning.title).isEqualTo("No results for “tram pass”")
        assertThat(meaning.action).isEqualTo(EmptyAction.SearchByMeaning)
        assertThat(
            EmptyStates.search("  tram pass ", meaning = false).action,
        ).isEqualTo(EmptyAction.NewNote(name = "tram pass"))
    }

    @Test
    fun calendarNotSyncedOffersSync() {
        val missing = EmptyStates.calendar(weekNoteThere = false, folder = "Calendar")
        assertThat(missing?.title).isEqualTo("Calendar not synced today")
        assertThat(missing?.line)
            .isEqualTo("There is no week note for today in Calendar/. Daftar on the phone writes it when it syncs.")
        assertThat(missing?.action).isEqualTo(EmptyAction.SyncNow)
        assertThat(EmptyStates.calendar(weekNoteThere = true, folder = "Calendar")).isNull()
    }

    @Test
    fun aReadOnlyVaultOffersNoWrite() {
        assertThat(EmptyStates.board(anyTask = false, anyOpen = false, writable = false).action).isNull()
        assertThat(EmptyStates.epics(writable = false).action).isNull()
        assertThat(EmptyStates.upcoming(writable = false).action).isNull()
        assertThat(
            EmptyStates.calendar(weekNoteThere = false, folder = "Calendar")?.action,
        ).isEqualTo(EmptyAction.SyncNow)
    }
}

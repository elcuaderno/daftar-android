package me.parham1995.notes.markdown

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/**
 * Work items: the inline fields, the ID, dependencies, epics, and the Ready
 * and Waiting lists. The tests every Daftar app must have
 * (`work-items.md` in daftar-linux's `docs/specs/`, section 12), by the
 * spec's names; `onHoldIsOpenAndStarted` is in core/obsidian's
 * `WorkSettingsTest`, where the statuses are read from the settings, and the
 * archive and the audit are `daftar-cli`'s.
 */
class WorkItemsTest {
    private val today = LocalDate.of(2026, 12, 1)
    private val day = today.toString()

    /** The statuses of a vault with `[w]` "Waiting", on hold. */
    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    private fun task(line: String): ParsedTask = TaskExtractor.extract(MarkdownParser.parseNote(line)).single()

    private fun tasksOf(
        path: String,
        text: String,
    ): List<WorkTask> = TaskExtractor.extract(MarkdownParser.parseNote(text)).map { WorkTask.of(path, it) }

    /** Resolves a wikilink by the note's name, as a vault with one note of each name does. */
    private fun resolver(paths: List<String>): (String, String) -> String? =
        { target, _ -> paths.firstOrNull { it.substringAfterLast('/').removeSuffix(".md").equals(target, true) } }

    private fun items(
        tasks: List<WorkTask>,
        notes: List<WorkNote> = emptyList(),
        settings: WorkSettings = WorkSettings(),
    ): WorkItems = WorkItems(tasks, notes, statuses, settings, resolver(notes.map { it.path } + tasks.map { it.path }))

    private fun WorkItems.texts(indexes: List<Int>) = indexes.map { tasks[it].text }

    private fun WorkItems.named(text: String) = tasks.indexOfFirst { it.text == text }

    @Test
    fun inlineFieldsAreReadByKey() {
        val shipped =
            task("- [w] Ship [reason:: staging first] [waiting:: [[Alireza]]] [epic:: [[Bayat]]] ⏳ 2026-12-02")
        assertThat(shipped.text).isEqualTo("Ship")
        assertThat(shipped.reason).isEqualTo("staging first")
        assertThat(shipped.waiting).isEqualTo("[[Alireza]]")
        assertThat(shipped.epic).isEqualTo("[[Bayat]]")
        assertThat(shipped.scheduled).isEqualTo("2026-12-02")
        val twice = task("- [ ] A [waiting:: x] B [waiting:: y]")
        assertThat(twice.text).isEqualTo("A B [waiting:: y]")
        assertThat(twice.waiting).isEqualTo("x")
        // The line as written says the same.
        val fields = TaskLine.fieldsOf("- [ ] A [waiting:: x] B [waiting:: y]")!!
        assertThat(fields.text).isEqualTo("A B [waiting:: y]")
        assertThat(fields.waiting).isEqualTo("x")
        assertThat(TaskLine.indexedText("- [ ] A [waiting:: x] B [waiting:: y]")).isEqualTo("A B [waiting:: y]")
    }

    @Test
    fun inlineFieldsAreWrittenInOrder() {
        val line = "- [ ] T [epic:: [[Old]]] 📅 2026-12-05"
        val written =
            TaskLine.withFields(line, mapOf(InlineFields.WAITING to "Arian", InlineFields.EPIC to "[[E]]"))
        assertThat(written).isEqualTo("- [ ] T [waiting:: Arian] [epic:: [[E]]] 📅 2026-12-05")
        // Read in another order, written in theirs.
        assertThat(TaskLine.withReason("- [ ] T [epic:: E] [waiting:: W]", "R"))
            .isEqualTo("- [ ] T [reason:: R] [waiting:: W] [epic:: E]")
        // An empty value takes the field off; nothing to change is null.
        assertThat(TaskLine.withFields("- [ ] T [waiting:: W] 📅 2026-12-05", mapOf(InlineFields.WAITING to " ")))
            .isEqualTo("- [ ] T 📅 2026-12-05")
        assertThat(TaskLine.withFields("- [ ] T 📅 2026-12-05", mapOf(InlineFields.EPIC to null))).isNull()
        // Through the vault edit, found by its line.
        assertThat(
            VaultEdits.setFields(0, "T", mapOf(InlineFields.WAITING to "Arian", InlineFields.EPIC to "[[E]]"))(line),
        ).isEqualTo("- [ ] T [waiting:: Arian] [epic:: [[E]]] 📅 2026-12-05")
    }

    @Test
    fun aWriteOfAFieldRoundTripsPastASecondFieldWithItsKey() {
        // A later field with a key is text when read, so a write takes it
        // out: else it comes first and is read back as the value.
        val line = "- [ ] A [waiting:: x] B [waiting:: y]"
        val written = TaskLine.withFields(line, mapOf(InlineFields.WAITING to "Arian"))!!
        assertThat(written).isEqualTo("- [ ] A B [waiting:: Arian]")
        assertThat(task(written).waiting).isEqualTo("Arian")
        val epics = "- [ ] T [epic:: [[Old]]] U [epic:: [[Other]]]"
        assertThat(task(TaskLine.withFields(epics, mapOf(InlineFields.EPIC to "[[E]]"))!!).epic).isEqualTo("[[E]]")
        // A field cleared takes its later copies with it.
        val cleared = TaskLine.withFields(epics, mapOf(InlineFields.EPIC to null))!!
        assertThat(cleared).isEqualTo("- [ ] T U")
        assertThat(task(cleared).epic).isNull()
        // A write of another key keeps the value read.
        assertThat(task(TaskLine.withReason(line, "r")!!).waiting).isEqualTo("x")
        // A status change takes every waiting and reason field out.
        assertThat(TaskLine.toggled(line, day, statuses)).containsExactly("- [x] A B ✅ 2026-12-01")
        assertThat(VaultEdits.setStatus(0, "A B [waiting:: y]", '/', day, statuses)(line)).isEqualTo("- [/] A B")
        assertThat(TaskLine.withStatus("- [ ] A [reason:: r] [reason:: s] [epic:: E]", '-', day, statuses))
            .containsExactly("- [-] A [epic:: E] ❌ 2026-12-01")
    }

    @Test
    fun aStatusChangeDropsWaitingButKeepsTheEpic() {
        val line = "- [w] T [waiting:: Arian] [epic:: [[E]]] ⏳ 2026-11-20"
        assertThat(VaultEdits.setStatus(0, "T", '/', day, statuses)(line))
            .isEqualTo("- [/] T [epic:: [[E]]] ⏳ 2026-11-20")
        assertThat(TaskLine.toggled(line, day, statuses))
            .containsExactly("- [x] T [epic:: [[E]]] ⏳ 2026-11-20 ✅ 2026-12-01")
        // A change that gives whom it waits for writes it.
        assertThat(TaskLine.withStatus("- [ ] T", 'w', day, statuses, waiting = "Amir"))
            .containsExactly("- [w] T [waiting:: Amir]")
        // The same status with a new one changes it alone.
        assertThat(TaskLine.withStatus(line, 'w', day, statuses, waiting = "Amir"))
            .containsExactly("- [w] T [waiting:: Amir] [epic:: [[E]]] ⏳ 2026-11-20")
    }

    @Test
    fun aLongPrefixStillGivesAnId() {
        // A long prefix is cut to 24 characters, so the ID it gives is still
        // read as one, and the signifiers written before it stay signifiers.
        assertThat(TaskIds.prefix("Hatchup Pathinnova Staff Panel Release")).isEqualTo("hatchuppathinnovastaffpa")
        val id = WorkItems.newId("Hatchup Pathinnova Staff Panel Release", { false }, Random(7)::nextInt)
        assertThat(id).hasLength(29)
        val parsed = task(TaskLine.withId("- [ ] Pay ⏫ 🔁 every month ⏳ 2026-12-01", id)!!)
        assertThat(parsed.id).isEqualTo(id)
        assertThat(
            listOf(parsed.text, parsed.priority, parsed.recurring),
        ).containsExactly("Pay", "⏫", "every month").inOrder()
    }

    @Test
    fun aNewIdTakesTheNotesPrefix() {
        val random = Random(7)
        val pick: (Int) -> Int = { random.nextInt(it) }
        val alphabet = "[23456789abcdefghjkmnpqrstuvwxyz]"
        assertThat(WorkItems.newId("HU!", { false }, pick)).matches("^hu-$alphabet{4}$")
        assertThat(WorkItems.newId(null, { false }, pick)).matches("^$alphabet{6}$")
        assertThat(WorkItems.newId("!!", { false }, pick)).matches("^$alphabet{6}$")
        // A draw a task has already is drawn again.
        val draws = ArrayDeque(listOf(0, 0, 0, 0, 1, 1, 1, 1))
        val taken = setOf("hu-2222")
        assertThat(WorkItems.newId("hu", { it in taken }, { draws.removeFirst() })).isEqualTo("hu-3333")
    }

    @Test
    fun aRepeatingTaskKeepsItsIdOnTheOpenOccurrence() {
        val line = "- [ ] Pay 🔁 every month ⛔ a1 🆔 hu-k3f9 ⏳ 2026-12-01"
        assertThat(TaskLine.toggled(line, day))
            .containsExactly(
                "- [ ] Pay 🔁 every month ⛔ a1 🆔 hu-k3f9 ⏳ 2027-01-01",
                "- [x] Pay 🔁 every month ⏳ 2026-12-01 ✅ 2026-12-01",
            ).inOrder()
        val parsed = task("- [ ] Pay 🔁 every month ⛔ a1 🆔 hu-k3f9 ⏳ 2026-12-01")
        assertThat(parsed.id).isEqualTo("hu-k3f9")
        assertThat(parsed.dependsOn).containsExactly("a1")
    }

    @Test
    fun blockedAndBlocking() {
        val text = "- [ ] A 🆔 a1\n- [ ] B ⛔ a1, zz\n- [x] C 🆔 c1\n- [ ] D ⛔ c1\n"
        val items = items(tasksOf("Tasks/T.md", text))
        val (a, b, c, d) = listOf("A", "B", "C", "D").map { items.named(it) }
        assertThat(items.isBlocked(b)).isTrue()
        assertThat(items.blockers(b)).containsExactly(a)
        assertThat(items.isBlocking(a)).isTrue()
        assertThat(items.isBlocked(d)).isFalse()
        assertThat(items.isBlocking(c)).isFalse()
        assertThat(items.blockedMark(b)).isEqualTo(BlockedMark(a, "A", 0))
        // Ticking A frees B.
        val ticked = text.replace("- [ ] A 🆔 a1", TaskLine.toggled("- [ ] A 🆔 a1", day)!!.single())
        val after = items(tasksOf("Tasks/T.md", ticked))
        assertThat(after.isBlocked(after.named("B"))).isFalse()
        assertThat(after.isBlocking(after.named("A"))).isFalse()
    }

    @Test
    fun aBlockedRowNamesItsFirstBlockerCut() {
        val long = "x".repeat(45)
        val text = "- [ ] $long 🆔 a1\n- [ ] two 🆔 a2\n- [ ] B ⛔ a1,a2\n"
        val items = items(tasksOf("Tasks/T.md", text))
        val mark = items.blockedMark(items.named("B"))!!
        assertThat(mark.text).isEqualTo("x".repeat(40) + "…")
        assertThat(mark.more).isEqualTo(1)
    }

    @Test
    fun addingADependencyGivesTheBlockerAnId() {
        val note = "---\nprefix: hu\n---\n- [ ] A ⏳ 2026-12-02\n- [ ] B ⛔ x9 📅 2026-12-05\n"
        val id = WorkItems.newId("hu", { false }) { 3 }
        val blocked = VaultEdits.block(4, "B", 3, "A", id)(note)!!
        assertThat(blocked.lines()[3]).isEqualTo("- [ ] A 🆔 $id ⏳ 2026-12-02")
        assertThat(blocked.lines()[4]).isEqualTo("- [ ] B ⛔ x9,$id 📅 2026-12-05")
        assertThat(id).matches("^hu-....$")
        // Again: the list holds it, and the blocker keeps the ID it has.
        assertThat(VaultEdits.block(4, "B", 3, "A", "hu-zzzz")(blocked)).isNull()
        // A task cannot wait on itself.
        assertThrows(SelfBlock::class.java) { VaultEdits.block(3, "A", 3, "A", id)(note) }
        // Across two notes, each half on its own.
        assertThat(VaultEdits.addId(0, "A", "hu-k3f9")("- [ ] A ⏳ 2026-12-02"))
            .isEqualTo("- [ ] A 🆔 hu-k3f9 ⏳ 2026-12-02")
        assertThat(VaultEdits.setDependency(0, "B", "hu-k3f9")("- [ ] B 📅 2026-12-05"))
            .isEqualTo("- [ ] B ⛔ hu-k3f9 📅 2026-12-05")
        assertThat(TaskLine.withDependency("- [ ] B 🆔 b1 📅 2026-12-05", "a1"))
            .isEqualTo("- [ ] B ⛔ a1 🆔 b1 📅 2026-12-05")
        // A 🆔 that is no ID is never written over, and nothing waits on it.
        assertThrows(IdTaken::class.java) { VaultEdits.addId(0, "A", "hu-k3f9")("- [ ] A 🆔 a.b") }
        // Taking it away leaves the blocker's ID, and the ⛔ goes with its last ID.
        assertThat(TaskLine.withoutDependency("- [ ] B ⛔ x9,hu-k3f9 📅 2026-12-05", "hu-k3f9"))
            .isEqualTo("- [ ] B ⛔ x9 📅 2026-12-05")
        assertThat(TaskLine.withoutDependency("- [ ] B ⛔ hu-k3f9 📅 2026-12-05", "hu-k3f9"))
            .isEqualTo("- [ ] B 📅 2026-12-05")
        assertThat(VaultEdits.setDependency(0, "B", "x9", remove = true)("- [ ] B ⛔ x9")).isEqualTo("- [ ] B")
    }

    @Test
    fun aLongBlockedByListStaysMetadata() {
        // Three prefixed IDs are past 32 characters, and the list is still the ⛔.
        val three = "- [ ] B ⛔ hatchup-aaaa,hatchup-bbbb,hatchup-cccc ⏳ 2026-12-05"
        assertThat(TaskLine.withDependency("- [ ] B ⛔ hatchup-aaaa,hatchup-bbbb ⏳ 2026-12-05", "hatchup-cccc"))
            .isEqualTo(three)
        val parsed = task(three)
        assertThat(parsed.text).isEqualTo("B")
        assertThat(parsed.dependsOn).containsExactly("hatchup-aaaa", "hatchup-bbbb", "hatchup-cccc").inOrder()
        assertThat(parsed.scheduled).isEqualTo("2026-12-05")
        // A fourth joins the same list instead of starting a second ⛔.
        assertThat(TaskLine.withDependency(three, "hatchup-dddd"))
            .isEqualTo("- [ ] B ⛔ hatchup-aaaa,hatchup-bbbb,hatchup-cccc,hatchup-dddd ⏳ 2026-12-05")
        // Any other value keeps its limit.
        assertThat(task("- [ ] C 🆔 ${"a".repeat(33)}").text).contains("🆔")
    }

    @Test
    fun theIdAndTheDependencyAreWrittenInThePluginsOrder() {
        // ⛔ then 🆔 after the rule and before the dates, as Linux and the Mac write them.
        assertThat(TaskLine.withId("- [ ] A 📅 2026-12-05 ⛔ x9", "hu-k3f9"))
            .isEqualTo("- [ ] A ⛔ x9 🆔 hu-k3f9 📅 2026-12-05")
        assertThat(TaskLine.withId("- [ ] A ⏳ 2026-12-02 🔁 every week", "hu-k3f9"))
            .isEqualTo("- [ ] A 🔁 every week 🆔 hu-k3f9 ⏳ 2026-12-02")
        assertThat(TaskLine.withDependency("- [ ] A 📅 2026-12-05 🆔 a1 ^b1", "x9"))
            .isEqualTo("- [ ] A ⛔ x9 🆔 a1 📅 2026-12-05 ^b1")
        assertThat(TaskLine.withoutDependency("- [ ] A ⏫ 📅 2026-12-05 ⛔ x9,y8", "x9"))
            .isEqualTo("- [ ] A ⏫ ⛔ y8 📅 2026-12-05")
        // The text before the signifiers, fields and all, is kept as written.
        assertThat(TaskLine.withId("- [ ] A  _b_ [waiting:: Bo] ⏳ 2026-12-02", "hu-k3f9"))
            .isEqualTo("- [ ] A  _b_ [waiting:: Bo] 🆔 hu-k3f9 ⏳ 2026-12-02")
    }

    @Test
    fun theKeyComesStraightAfterTheBracket() {
        val spaced = task("- [ ] T [ waiting:: Bob]")
        assertThat(spaced.text).isEqualTo("T [ waiting:: Bob]")
        assertThat(spaced.waiting).isNull()
        assertThat(TaskLine.fieldsOf("- [ ] T [ waiting:: Bob]")!!.waiting).isNull()
        // Space before the `::` is still a field.
        assertThat(task("- [ ] T [waiting ::Bob]").waiting).isEqualTo("Bob")
    }

    @Test
    fun aTaskInAQuoteIsNoSubTaskOfOneOutside() {
        // Linux's case, and a quote and a callout nested under a task's item.
        val note =
            "- [x] Ship ✅ 2026-11-01\n\n> - [ ] Write the post\n>     - [ ] Draft\n- [ ] After\n    - [ ] Under\n" +
                "    > - [ ] Quoted under After\n\n- [ ] Plan\n    > [!todo]\n    >\n    > - [ ] In a callout\n"
        val tasks = TaskExtractor.extract(MarkdownParser.parseNote(note))
        val byLine = tasks.associateBy { it.line }

        fun parent(text: String) = tasks.single { it.text == text }.parentLine?.let { byLine.getValue(it).text }
        assertThat(parent("Write the post")).isNull()
        assertThat(parent("Draft")).isEqualTo("Write the post")
        assertThat(parent("Under")).isEqualTo("After")
        assertThat(parent("Quoted under After")).isNull()
        assertThat(parent("In a callout")).isNull()
    }

    @Test
    fun aPlainListItemEndsATasksTree() {
        // Linux's case less `words of c`, which commonmark reads as the rest of d's paragraph.
        val note = "- [x] a\n- plain\n    - [ ] b\n- [ ] c\n    - plain under c\n        - [ ] d\n    - [ ] e\n"
        val tasks = TaskExtractor.extract(MarkdownParser.parseNote(note))

        val byLine = tasks.associateBy { it.line }

        fun parent(text: String) = tasks.single { it.text == text }.parentLine?.let { byLine.getValue(it).text }
        assertThat(parent("b")).isNull()
        assertThat(parent("d")).isEqualTo("c")
        assertThat(parent("e")).isEqualTo("c")
        // So d is in c's epic.
        val items =
            items(
                tasksOf("Tasks/T.md", "- [ ] c [epic:: [[E2]]]\n    - plain under c\n        - [ ] d\n"),
                listOf(WorkNote("E2.md", "E2", type = "epic")),
            )
        assertThat(items.epic(items.named("d"))?.name).isEqualTo("E2")
    }

    @Test
    fun theIndexReadsTheFieldsAsWritten() {
        // A value is the text between the brackets, its markup as written.
        val bob = task("- [w] T [waiting:: _Bob_] ⏳ 2026-12-02")
        assertThat(bob.waiting).isEqualTo("_Bob_")
        assertThat(bob.text).isEqualTo("T")
        assertThat(task("- [ ] T [epic:: [[E|_the_ epic]]] ^b1").epic).isEqualTo("[[E|_the_ epic]]")
        assertThat(task("> - [ ] Q [reason:: *why* not]").reason).isEqualTo("*why* not")
        // A `]` in a code span closes the field, as it does in the line.
        val code = task("- [ ] T [reason:: see `a]b` first]")
        assertThat(code.reason).isEqualTo("see `a")
        assertThat(code.text).isEqualTo("T b` first]")
        assertThat(TaskLine.fieldsOf("- [ ] T [reason:: see `a]b` first]")!!.reason).isEqualTo("see `a")
        // A field inside emphasis is one in the line too.
        val emphasis = task("- [ ] T _[waiting:: Bo]_")
        assertThat(emphasis.waiting).isEqualTo("Bo")
        assertThat(emphasis.text).isEqualTo("T _ _")
        // And what reads as one in the parse alone is none in the line.
        val open = task("- [ ] T [reason:: `[`")
        assertThat(open.reason).isNull()
        assertThat(open.text).isEqualTo("T [reason:: [")
    }

    @Test
    fun theEpicComesFromFieldParentHeadingOrNote() {
        val note =
            """
            ## [[E1]]

            - [ ] a
                - [ ] b
            - [ ] c [epic:: [[E2]]]
                - [ ] d

            ## [[E1]] and more

            - [ ] e

            ## [[NotAnEpic]]

            - [ ] f
            """.trimIndent()
        val notes =
            listOf(
                WorkNote("Epics/E1.md", "E1", type = "epic"),
                WorkNote("Epics/E2.md", "E2", type = "Epic"),
                WorkNote("NotAnEpic.md", "NotAnEpic"),
            )
        val inside = tasksOf("Epics/E2.md", "- [ ] g\n")
        val items = items(tasksOf("Tasks/T.md", note) + inside, notes)

        fun epicOf(text: String) = items.epic(items.named(text))?.name
        assertThat(epicOf("a")).isEqualTo("E1")
        assertThat(epicOf("b")).isEqualTo("E1")
        assertThat(epicOf("c")).isEqualTo("E2")
        assertThat(epicOf("d")).isEqualTo("E2")
        assertThat(epicOf("e")).isNull()
        assertThat(epicOf("f")).isNull()
        assertThat(epicOf("g")).isEqualTo("E2")
        // A field by the epic's name or an alias, and one that names no epic.
        val named =
            items(
                tasksOf("Tasks/U.md", "- [ ] h [epic:: e1]\n- [ ] i [epic:: Launch]\n- [ ] j [epic:: [[Nope]]]\n"),
                notes + WorkNote("Epics/E3.md", "E3", type = "epic", aliases = listOf("Launch")),
            )
        assertThat(named.epic(named.named("h"))?.name).isEqualTo("E1")
        assertThat(named.epic(named.named("i"))?.name).isEqualTo("E3")
        assertThat(named.epic(named.named("j"))).isNull()
    }

    @Test
    fun anEpicsProgressLeavesCanceledOut() {
        val notes = listOf(WorkNote("E.md", "E", type = "epic"))
        val text = "- [x] a\n- [x] b\n- [-] c\n- [ ] d\n- [w] e\n- [ ] f ⛔ g1\n- [ ] g 🆔 g1\n"
        val items = items(tasksOf("E.md", text), notes)
        // g blocks f, and is open itself.
        val progress = items.progress("E.md")
        assertThat(progress).isEqualTo(Progress(done = 2, canceled = 1, open = 4, blocked = 1, waiting = 1))
        assertThat(progress.total).isEqualTo(6)
        // The spec's six: with g's own task left out, open 3 and total 5.
        val spec =
            items(
                tasksOf("E.md", "- [x] a\n- [x] b\n- [-] c\n- [ ] d\n- [w] e\n- [ ] f ⛔ g1\n") +
                    tasksOf("Other.md", "- [ ] g 🆔 g1\n"),
                notes,
            )
        assertThat(
            spec.progress("E.md"),
        ).isEqualTo(Progress(done = 2, canceled = 1, open = 3, blocked = 1, waiting = 1))
        assertThat(spec.progress("E.md").total).isEqualTo(5)
        val dropped = items(tasksOf("E.md", "- [-] only\n"), notes).progress("E.md")
        assertThat(dropped.total).isEqualTo(0)
        assertThat(dropped.ratio).isNull()
    }

    @Test
    fun theEpicsBoardHasAColumnPerStatus() {
        val notes =
            listOf(
                WorkNote("B.md", "Beta", type = "epic", status = "active"),
                WorkNote("A.md", "Alpha", type = "epic", status = "active", target = "2026-12-20"),
                WorkNote("C.md", "Gamma", type = "epic", status = "Shipped"),
                WorkNote("D.md", "Delta", type = "epic", status = "done"),
            )
        val board = items(emptyList(), notes).board()
        assertThat(board.columns.map { it.status }).containsExactly("backlog", "planned", "active").inOrder()
        assertThat(board.closed.map { it.status }).containsExactly("done", "dropped").inOrder()
        assertThat(
            board.columns
                .single { it.status == "active" }
                .cards
                .map { it.epic.name },
        ).containsExactly("Alpha", "Beta")
            .inOrder()
        assertThat(
            board.columns
                .single { it.status == "backlog" }
                .cards
                .map { it.epic.name },
        ).containsExactly("Gamma")
        assertThat(
            board.closed
                .single { it.status == "done" }
                .cards
                .map { it.epic.name },
        ).containsExactly("Delta")
        assertThat(
            board.closed
                .single { it.status == "done" }
                .cards
                .single()
                .epic.closed,
        ).isTrue()
    }

    @Test
    fun theEpicsBoardOrdersNamesByTheirNumbers() {
        val notes =
            listOf(
                WorkNote("Phase 10.md", "Phase 10", type = "epic", status = "active"),
                WorkNote("Phase 9.md", "Phase 9", type = "epic", status = "active"),
            )
        val active = items(emptyList(), notes).board().columns.single { it.status == "active" }
        assertThat(active.cards.map { it.epic.name }).containsExactly("Phase 9", "Phase 10").inOrder()
    }

    @Test
    fun aMoveWritesOnlyTheStatusLine() {
        val statusesOfEpics = WorkSettings().epicStatuses
        val note = "---\ntype: epic\nstatus: \"active\"\n---\n# E\nstatus: active\n"
        val moved = VaultEdits.setEpicStatus("active", "done", statusesOfEpics)(note)
        assertThat(moved).isEqualTo("---\ntype: epic\nstatus: \"done\"\n---\n# E\nstatus: active\n")
        assertThrows(PropertyFailure::class.java) {
            VaultEdits.setEpicStatus("active", "planned", statusesOfEpics)(moved)
        }
        assertThat(VaultEdits.setEpicStatus("backlog", "planned", statusesOfEpics)("---\ntype: epic\n---\n"))
            .isEqualTo("---\ntype: epic\nstatus: planned\n---\n")
        // A move to the status it has writes nothing.
        assertThat(VaultEdits.setEpicStatus("active", "active", statusesOfEpics)(note)).isNull()
    }

    @Test
    fun readyAndWaiting() {
        val text =
            "- [ ] a\n- [ ] b ⏳ 2026-12-02\n- [ ] c 🛫 2026-11-30\n- [w] d\n" +
                "- [ ] e [waiting:: Arian]\n- [ ] f ⛔ g1\n- [ ] g 🆔 g1\n"
        val items = items(tasksOf("Tasks/T.md", text))
        val ready = items.ready(today)
        assertThat(ready.flatMap { items.texts(it.tasks) }).containsExactly("a", "c", "e", "g").inOrder()
        val waiting = items.waiting()
        assertThat(waiting.map { it.who }).containsExactly("Arian", null).inOrder()
        assertThat(items.texts(waiting[0].tasks)).containsExactly("e")
        assertThat(items.texts(waiting[1].tasks)).containsExactly("d")
        // A wikilink is grouped by its text, in any case.
        assertThat(WorkItems.waitingName("[[People/Amir|Amir R]]")).isEqualTo("Amir R")
        assertThat(WorkItems.waitingName("[[People/Amir]]")).isEqualTo("Amir")
    }

    /** `shopping-list.md`, section 4: the shopping list's note is in none of the lists and none of their counts. */
    @Test
    fun theListsLeaveItOut() {
        val on = LocalDate.of(2026, 12, 27)
        val list =
            "- [ ] Lamp ⏳ 2026-12-01\n- [ ] Rope 📅 2026-12-27\n- [/] Paint\n- [ ] Soap ⏳ 2026-12-29\n"

        fun items(
            shopping: String?,
            more: String = "",
        ) = WorkItems(
            tasksOf("Tasks/Shopping.md", list + more) + tasksOf("Tasks/Home.md", "- [ ] Call Sara ⏳ 2026-12-27\n"),
            emptyList(),
            statuses,
            shopping = shopping,
        )
        val named = items("Tasks/Shopping.md", more = "- [w] Tea\n")
        val today = TodayLists.of(named, on)
        assertThat(named.texts(today.doToday.map { it.task })).containsExactly("Call Sara")
        assertThat(today.hasSlippedOrWaiting).isFalse()
        assertThat(named.waiting()).isEmpty()
        assertThat(named.upcoming(on)).isEmpty()
        assertThat(named.nextStart(on)).isNull()
        assertThat(named.ready(on).flatMap { named.texts(it.tasks) }).containsExactly("Call Sara")
        assertThat(GuidedReview.late(named, on)).isEmpty()
        assertThat(
            PlaceCounts.of(named, AreaMap(listOf(Area(id = "home", name = "Home", folders = listOf("Tasks")))), on),
        ).isEqualTo(PlaceCounts(today = 1, tasks = 1, areas = mapOf("home" to 1, Areas.NONE to 0)))
        val two = "- [ ] Tea ⏳ 2026-12-28\n- [ ] Rice ⏳ 2026-12-28\n"
        assertThat(GuidedReview.lightest(items("Tasks/Shopping.md", two), on)).isEqualTo(on.plusDays(1))

        // With no setting all five are listed.
        val all = items(null)
        val lists = TodayLists.of(all, on)
        assertThat(
            all.texts(lists.doToday.map { it.task } + lists.slipped + all.upcoming(on).flatMap { it.tasks }),
        ).containsExactly("Call Sara", "Rope", "Paint", "Lamp", "Soap")
        assertThat(GuidedReview.lightest(items(null, two), on)).isEqualTo(on.plusDays(3))
    }

    @Test
    fun anItemToBuyStillHoldsATask() {
        val items =
            WorkItems(
                tasksOf("Tasks/Shopping.md", "- [ ] Paint 🆔 p1\n") +
                    tasksOf("Tasks/Home.md", "- [ ] Paint the door ⛔ p1\n"),
                emptyList(),
                shopping = "Tasks/Shopping.md",
            )
        assertThat(items.texts(items.blockers(items.named("Paint the door")))).containsExactly("Paint")
        assertThat(items.ready(today)).isEmpty()
    }

    @Test
    fun queriesForTheNewFields() {
        val notes = listOf(WorkNote("E1.md", "E1", type = "epic"), WorkNote("E2.md", "E2", type = "epic"))
        val epics =
            "## [[E1]]\n\n- [ ] a\n    - [ ] b\n- [ ] c [epic:: [[E2]]]\n    - [ ] d2\n\n" +
                "## [[E1]] and more\n\n- [ ] e2\n"
        val ready =
            "- [ ] a3\n- [ ] b3 ⏳ 2026-12-02\n- [ ] c3 🛫 2026-11-30\n- [w] d\n" +
                "- [ ] e [waiting:: Arian]\n- [ ] f ⛔ g1\n- [ ] g 🆔 g1\n"
        val tasks =
            tasksOf("Tasks/Seven.md", "- [ ] A 🆔 a1\n- [ ] B ⛔ a1, zz\n- [x] C 🆔 c1\n- [ ] D ⛔ c1\n") +
                tasksOf("Tasks/Nine.md", epics) +
                tasksOf("Tasks/Thirteen.md", ready)
        val items = items(tasks, notes)
        val viewed =
            items.tasks.indices.map { i ->
                val task = items.tasks[i]
                val status = statuses.of(task.status)
                items.queryTask(i, QueryTask(task.text, status.type.state, task.path, task.section, status = status))
            }

        fun run(query: String) = TasksQuery.parse(query).run(viewed, today) { it }.map { it.text }
        assertThat(run("is blocked")).containsExactly("B", "f")
        assertThat(run("has id")).containsExactly("A", "C", "g")
        assertThat(run("waiting includes arian")).containsExactly("e")
        assertThat(run("epic includes E1")).containsExactly("a", "b")
        assertThat(run("status.category is started")).containsExactly("d")
        assertThat(run("is blocking")).containsExactly("A", "g")
        assertThat(run("id is A1")).containsExactly("A")
        assertThat(run("no epic")).doesNotContain("c")
        val grouped = TasksQuery.parse("group by epic")
        assertThat(viewed.map { grouped.groupsOf(it).single() }.toSet()).containsExactly("E1", "E2", "No epic")
        assertThat(
            TasksQuery.parse("group by waiting").groupsOf(viewed.single { it.text == "e" }),
        ).containsExactly("Arian")
        assertThat(TasksQuery.parse("group by status.category").groupsOf(viewed.single { it.text == "d" }))
            .containsExactly("started")
        // The expressions see them too; a description does not see the fields.
        assertThat(run("filter by function task.isBlocked")).containsExactly("B", "f")
        assertThat(run("filter by function task.epic === 'E2'")).containsExactly("c", "d2")
        assertThat(run("filter by function task.dependsOn.includes('zz')")).containsExactly("B")
        assertThat(run("description includes waiting")).isEmpty()
    }

    @Test
    fun theBoardHasAWaitingColumnWhenTheVaultHasAnOnHoldStatus() {
        val facts =
            listOf('w', ' ').map { symbol ->
                TaskBoard.Facts(TaskState.UNCHECKED, "T.md", "T", 0, null, null, null, null, statuses.of(symbol))
            }
        val columns = TaskBoard.columns(facts, TaskBoard.Grouping.STATUS, today, statuses = statuses) { it }
        assertThat(columns.map { it.id }).containsExactly("todo", "doing", "waiting", "done", "cancelled").inOrder()
        assertThat(columns.single { it.id == "waiting" }.tasks.map { it.status.symbol }).containsExactly('w')
        assertThat(columns.single { it.id == "waiting" }.drop).isEqualTo(TaskBoard.Drop.Status('w'))
        val plain = TaskBoard.columns(emptyList<TaskBoard.Facts>(), TaskBoard.Grouping.STATUS, today) { it }
        assertThat(plain.map { it.id }).doesNotContain("waiting")
    }

    @Test
    fun theRobustnessLine() {
        val random = Random(1995)
        val pieces =
            listOf(
                "- [ ] ",
                "- [w] ",
                "  - [x] ",
                "* [/] ",
                "1. [-] ",
                "T",
                "[reason:: r]",
                "[waiting:: [[A]]]",
                "[epic:: e]",
                "[waiting:: ",
                "]",
                "[",
                "🆔 a1",
                "🆔 a.b",
                "⛔ a1,",
                "⛔",
                "🔁 every week",
                "⏳ 2026-12-01",
                "📅 2026-13-40",
                " ",
                "^id",
                "[[x|y]]",
                "`c`",
            )
        repeat(3000) {
            val line = (1..random.nextInt(1, 9)).joinToString(" ") { pieces[random.nextInt(pieces.size)] }
            TaskLine.fieldsOf(line)
            TaskLine.idField(line)
            val note = "## [[E]]\n\nbefore\n$line\nafter\n"
            val parsed = tasksOf("T.md", note)
            items(parsed, listOf(WorkNote("E.md", "E", type = "epic"))).let { items ->
                items.tasks.indices.forEach {
                    items.blockedMark(it)
                    items.epic(it)
                }
                items.ready(today)
                items.waiting()
            }
            val text = TaskLine.indexedText(line) ?: return@repeat
            val edits =
                listOf(
                    VaultEdits.setFields(3, text, mapOf(InlineFields.WAITING to "W ] x", InlineFields.EPIC to "[[E]]")),
                    VaultEdits.setDependency(3, text, "z9"),
                    VaultEdits.setDependency(3, text, "a1", remove = true),
                    VaultEdits.addId(3, text, "q1"),
                    VaultEdits.block(3, text, 3, text, "q1"),
                )
            edits.forEach { edit ->
                // A refusal is an answer; any other failure is not.
                val after =
                    try {
                        edit(note)
                    } catch (refused: TaskNotFound) {
                        null
                    } catch (refused: IdTaken) {
                        null
                    } catch (refused: SelfBlock) {
                        null
                    } ?: return@forEach
                val before = note.lines()
                val lines = after.lines()
                assertThat(lines.size).isEqualTo(before.size)
                before.indices.filter { it != 3 }.forEach { assertThat(lines[it]).isEqualTo(before[it]) }
            }
        }
    }
}

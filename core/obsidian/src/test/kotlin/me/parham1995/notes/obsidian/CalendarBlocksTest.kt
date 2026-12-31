package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import org.junit.Test
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * `day-planning.md` §5 in daftar-linux's `docs/specs/`, tests 16 to 19: the
 * blocks of section 4, which only Android writes, against a calendar kept in
 * a list.
 *
 * Every fixture here is made up. The repository is public; the vault is not.
 */
class CalendarBlocksTest {
    private val today = LocalDate.of(2026, 12, 9)
    private val utc = ZoneOffset.UTC
    private val path = "Tasks/Avee Health.md"
    private val areas = AreaMap(listOf(Area(id = "avee", tasks = listOf(path), blockCalendar = "parham@avee.health")))

    /** The phone's calendars, as a list of events. */
    private class FakeStore(
        private val calendars: Set<String> = setOf("parham@avee.health", "parham.alvani@gmail.com"),
    ) : BlockStore {
        val events = mutableListOf<BlockEvent>()
        private var next = 1L

        override fun writable(): Set<String> = calendars

        // The real store asks the provider for a `daftar-block:` line; this one hands back everything in time.
        override fun blocks(
            from: Long,
            until: Long?,
        ): List<BlockEvent> = events.filter { it.start >= from && (until == null || it.start < until) }

        override fun insert(event: BlockEvent) {
            events += event.copy(id = next++)
        }

        override fun update(event: BlockEvent) {
            val at = events.indexOfFirst { it.id == event.id }
            events[at] = events[at].copy(start = event.start, end = event.end, title = event.title)
        }

        override fun delete(id: Long) {
            events.removeAll { it.id == id }
        }
    }

    private fun at(time: String): Long =
        today
            .atTime(LocalTime.parse(time))
            .toInstant(utc)
            .toEpochMilli()

    private fun items(text: String): WorkItems =
        WorkItems(
            TaskExtractor.extract(MarkdownParser.parseNote(text)).map { WorkTask.of(path, it) },
            emptyList(),
        )

    private fun pass(
        store: FakeStore,
        text: String,
    ): BlockChanges {
        val wanted = CalendarBlocks.wanted(items(text), areas, "Busy", store.writable(), today, utc)
        val from = CalendarBlocks.dayStart(today, utc)
        val until = CalendarBlocks.dayStart(today.plusDays(CalendarBlocks.DAYS + 1), utc)
        return CalendarBlocks.reconcile(store, wanted, from, until)
    }

    @Test
    fun aPlannedTaskGetsOneBlock() {
        val store = FakeStore()
        val task = "- [ ] 17:00-17:30 Review 🆔 rv1 📅 $today\n"
        assertThat(pass(store, task).made).isEqualTo(1)
        val block = store.events.single()
        assertThat(block.calendar).isEqualTo("parham@avee.health")
        assertThat(block.title).isEqualTo("Busy")
        assertThat(block.start to block.end).isEqualTo(at("17:00") to at("17:30"))
        assertThat(block.busy).isTrue()
        assertThat(block.private).isTrue()
        assertThat(block.description.lines().last()).isEqualTo("daftar-block: rv1")
        // A second pass makes no second event.
        assertThat(pass(store, task).any).isFalse()
        assertThat(store.events).hasSize(1)
    }

    @Test
    fun aBlockFollowsItsTask() {
        val store = FakeStore()
        val theirs =
            BlockEvent(
                calendar = "parham@avee.health",
                start = at("17:00"),
                end = at("18:00"),
                title = "Planning",
                description = "Agenda in the doc",
            )
        store.insert(theirs)
        pass(store, "- [ ] 17:00-17:30 Review 🆔 rv1 📅 $today\n")
        // The task's time becomes 18:00-18:30: the event moves.
        assertThat(pass(store, "- [ ] 18:00-18:30 Review 🆔 rv1 📅 $today\n").changed).isEqualTo(1)
        val moved = store.events.single { CalendarBlocks.isBlock(it.description) }
        assertThat(moved.start to moved.end).isEqualTo(at("18:00") to at("18:30"))
        // Ticked: the event is deleted.
        assertThat(pass(store, "- [x] 18:00-18:30 Review 🆔 rv1 📅 $today ✅ $today\n").deleted).isEqualTo(1)
        assertThat(store.events.none { CalendarBlocks.isBlock(it.description) }).isTrue()
        // An event with no `daftar-block:` line is never changed.
        assertThat(store.events.single()).isEqualTo(theirs.copy(id = 1))
        // Turned off: every block from today on goes, and still not theirs.
        pass(store, "- [ ] 18:00-18:30 Review 🆔 rv1 📅 $today\n")
        assertThat(CalendarBlocks.clear(store, CalendarBlocks.dayStart(today, utc)).deleted).isEqualTo(1)
        assertThat(store.events.single()).isEqualTo(theirs.copy(id = 1))
    }

    @Test
    fun theKeyIsTheIdElseAHash() {
        val task = items("- [ ] 17:00 Review 📅 $today\n").tasks.single()
        val sha = MessageDigest.getInstance("SHA-256").digest("$path\nReview".toByteArray())
        val expected = sha.joinToString("") { "%02x".format(it) }.take(16)
        assertThat(CalendarBlocks.key(task)).isEqualTo(expected)
        // Changing its time keeps its key.
        assertThat(CalendarBlocks.key(items("- [ ] 18:15-19:00 Review 📅 $today\n").tasks.single())).isEqualTo(expected)
        assertThat(CalendarBlocks.key(items("- [ ] 17:00 Review 🆔 rv1 📅 $today\n").tasks.single())).isEqualTo("rv1")
    }

    @Test
    fun anItemToBuyGetsNoBlock() {
        val task = items("- [ ] 17:00-17:30 Paint 📅 $today\n").tasks

        fun wanted(shopping: String?) =
            CalendarBlocks.wanted(
                WorkItems(task, emptyList(), shopping = shopping),
                areas,
                "Busy",
                setOf("parham@avee.health"),
                today,
                utc,
            )
        assertThat(wanted(null)).hasSize(1)
        assertThat(wanted(path)).isEmpty()
    }

    @Test
    fun weekNotesLeaveBlocksOut() {
        val monday = CalendarWeeks.mondayOf(today)
        val block =
            Occurrence(
                uid = "block",
                begin = at("09:00"),
                end = at("18:00"),
                allDay = false,
                title = "Busy",
                location = null,
                calendar = "parham@avee.health",
                description = "Planned in Daftar\ndaftar-block: rv1",
            )
        val note = CalendarWeeks.render(monday, listOf(block), utc)
        val wednesday = note.substringAfter("## Wednesday 9 December").substringBefore("## Thursday")
        assertThat(wednesday).contains("Free: 09:00–18:00.")
        assertThat(wednesday).contains("No events.")
        assertThat(note).doesNotContain("daftar-block")
        assertThat(CalendarWeeks.export("Calendar", today, listOf(block), utc).values.none { "Busy (" in it }).isTrue()
    }
}

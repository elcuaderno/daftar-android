package me.parham1995.notes.feature.life

import me.parham1995.notes.data.Shopping
import me.parham1995.notes.data.TrackerLog
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.calendar.WeekMeetings
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.feature.dates.DatesAheadUiState
import me.parham1995.notes.feature.review.ReviewCard
import me.parham1995.notes.feature.review.ReviewUiState
import me.parham1995.notes.feature.review.week
import me.parham1995.notes.feature.shopping.ShoppingItem
import me.parham1995.notes.feature.shopping.ShoppingShareUiState
import me.parham1995.notes.feature.shopping.ShoppingUiState
import me.parham1995.notes.feature.trackers.TrackersUiState
import me.parham1995.notes.markdown.DateFields
import me.parham1995.notes.markdown.DatesAhead
import me.parham1995.notes.markdown.GuidedReview
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.MarkedDay
import me.parham1995.notes.markdown.ShoppingList
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerEntry
import me.parham1995.notes.obsidian.TrackerKind
import java.time.DayOfWeek
import java.time.LocalDate

/** A garden's year, made up, for the pages that keep a life: one fixed day, so the pictures do not move. */
internal object LifeFixture {
    val today: LocalDate = LocalDate.of(2026, 12, 27)

    private val watering =
        Tracker("water", "Garden/Log.md", TrackerKind.CHECK, "- {date:YYYY-MM-DD}", name = "Watering")
    private val rain =
        Tracker(
            "rain",
            "Garden/Rain.md",
            TrackerKind.NUMBER,
            "- {date:YYYY-MM-DD}: {value} mm",
            name = "Rain gauge",
            unit = "mm",
        )
    private val bed =
        Tracker(
            "bed",
            "Garden/Beds.md",
            TrackerKind.TEXT,
            "- {date:YYYY-MM-DD}: {value}",
            name = "Bed worked on",
            options = listOf("North", "South", "Greenhouse"),
        )
    private val birds =
        Tracker(
            "birds",
            "Garden/Birds.md",
            TrackerKind.TEXT,
            "- {date:YYYY-MM-DD}: {value}",
            name = "پرنده‌ها",
            days = setOf(DayOfWeek.WEDNESDAY),
        )

    fun trackers(
        logged: Boolean = false,
        canWrite: Boolean = true,
    ) = TrackersUiState(
        loading = false,
        logs =
            listOf(
                TrackerLog(watering, days(1, 2, 4, 5, 8, 9, 11, 15, 16, 20, 23) + if (logged) days(0) else emptyList()),
                TrackerLog(
                    rain,
                    listOf(80 to "12", 66 to "18.5", 50 to "9", 37 to "22", 21 to "31", 12 to "27.5", 3 to "24")
                        .map { (ago, value) -> TrackerEntry(today.minusDays(ago.toLong()), value) } +
                        if (logged) listOf(TrackerEntry(today, "26")) else emptyList(),
                ),
                TrackerLog(
                    bed,
                    days(1, 3, 10, 17).map { it.copy(value = "North") } +
                        if (logged) listOf(TrackerEntry(today, "South")) else emptyList(),
                ),
                TrackerLog(birds, days(4, 11, 25).map { it.copy(value = "Robin") }),
            ),
        today = today,
        canWrite = canWrite,
    )

    private fun days(vararg ago: Int) = ago.sortedDescending().map { TrackerEntry(today.minusDays(it.toLong()), "") }

    fun dates() =
        DatesAheadUiState(
            loading = false,
            dates =
                DatesAhead.of(
                    listOf(
                        "Garden/Permits.md" to "[expires:: 2026-12-10 Water permit]",
                        "House/Papers.md" to "[expires:: 2027-01-21 Residence card, Alex]",
                        "People/Sara.md" to "[yearly:: 1990-12-28 Sara's birthday]",
                        "House/Lease.md" to "[expires:: 2027-06-30 Lease]",
                        "House/بیمه.md" to "[expires:: 2027-06-12 بیمهٔ خانه]",
                    ).flatMap { (path, text) -> DateFields.read(text, "").map { MarkedDay(path, it) } },
                    today,
                ),
            today = today,
        )

    fun shopping(canWrite: Boolean = true): ShoppingUiState {
        val text =
            "## Food\n\n- [ ] Bread\n- [ ] نان سنگک\n- [x] Milk ✅ 2026-12-27\n- [x] Rice ✅ 2026-12-12\n" +
                "- [x] Tea ✅ 2026-12-02\n\n## House\n\n- [ ] Lamp for the greenhouse\n"
        val list =
            Shopping(1, "Shopping.md", ShoppingList.toBuy(text), ShoppingList.bought(text), listOf("Rice", "Tea"))
        val items = list.toBuy.map { ShoppingItem(it) } + ShoppingItem(list.bought.first(), bought = true)
        return ShoppingUiState(
            loading = false,
            list = list,
            items = items.sortedBy { it.task.line },
            canWrite = canWrite,
            sections = listOf("Food", "House"),
            section = "Food",
        )
    }

    /** A list shared from a chat, with an item that is on the list under another heading. */
    fun share(section: String? = "House") =
        ShoppingShareUiState(
            loading = false,
            list = shopping().list?.copy(sections = listOf("Food", "House")),
            canWrite = true,
            section = section,
            look =
                ShoppingList.Look(
                    new = listOf("Eggs", "Soap (jabón)"),
                    here = listOf("Lamp for the greenhouse" to "House"),
                    elsewhere = listOf("Bread" to "Food", "نان سنگک" to "Food"),
                ),
        )

    const val SHARED = "Eggs\nSoap (jabón)\nLamp for the greenhouse\nBread\nنان سنگک"

    /** A review at the task on [line] of the garden's late ones. */
    fun review(
        line: Int = 0,
        canWrite: Boolean = true,
    ): ReviewUiState {
        val work = work()
        val late = GuidedReview.late(work.items, today)[line]
        return ReviewUiState(
            loading = false,
            canWrite = canWrite,
            card = ReviewCard(late, checkNotNull(work.rows[late.task.key]).toTaskRow(), line + 1),
            total = 4,
            lightest = GuidedReview.lightest(work.items, today),
        )
    }

    fun week(canWrite: Boolean = true) =
        ReviewUiState(
            loading = false,
            canWrite = canWrite,
            total = 4,
            week = week(work(), today),
            meetings = WeekMeetings(5, 270),
        )

    private fun work(): VaultWork {
        val text =
            "## Beds\n\n- [ ] Turn the compost ⏳ 2026-11-02\n- [ ] Mend the fence before the wind 📅 2026-12-18\n" +
                "- [ ] Water the seedlings 🔁 every week ⏳ 2026-12-20\n- [ ] سفارش پیاز گل ⏳ 2026-12-24\n" +
                "- [ ] Order bulbs ⏫ ⏳ 2026-12-27\n- [ ] Sharpen the shears ⏫ ⏳ 2026-12-28\n" +
                "- [ ] Prune the roses 🔺 📅 2026-12-29\n- [ ] Rake the leaves ⏳ 2026-12-29\n"
        val parsed = TaskExtractor.extract(MarkdownParser.parseNote(text))
        val tasks = parsed.mapIndexed { i, task -> WorkTask.of("Garden.md", task, key = i + 1L) }
        val rows =
            parsed.mapIndexed { i, task ->
                WorkTaskRow(
                    id = i + 1L,
                    noteId = 1,
                    text = task.text,
                    state = task.state.name,
                    section = task.section,
                    blockIndex = 0,
                    line = task.line,
                    actionableOn = task.due ?: task.scheduled,
                    recurring = task.recurring,
                    notePath = "Garden.md",
                    noteTitle = "Garden",
                    vaultId = 1,
                    status = task.status.toString(),
                    reason = null,
                    start = null,
                    scheduled = task.scheduled,
                    due = task.due,
                    priority = task.priority,
                    taskId = null,
                    dependsOn = "",
                    waiting = null,
                    epic = null,
                    parentLine = null,
                    headingLinks = "",
                )
            }
        return VaultWork(1, WorkItems(tasks, emptyList(), TaskStatuses.DEFAULT), rows.associateBy { it.id })
    }
}

package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.Area
import me.parham1995.notes.markdown.AreaMap
import me.parham1995.notes.markdown.DaySpan
import me.parham1995.notes.markdown.EditUndo
import me.parham1995.notes.markdown.Focus
import me.parham1995.notes.markdown.MarkdownParser
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.TaskExtractor
import me.parham1995.notes.markdown.TaskNotFound
import me.parham1995.notes.markdown.TaskStatus
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.VaultEdits
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * `day-planning.md` §5 in daftar-linux's `docs/specs/`, tests 1 to 15: the
 * same cases by the same names as Daftar for Linux and the Mac, in
 * camelCase. Times are in UTC and the viewer's zone is UTC.
 *
 * Every fixture here is made up. The repository is public; the vault is not.
 */
class DayPlanningTest {
    /** Wednesday. */
    private val day = LocalDate.of(2026, 12, 9)
    private val utc = ZoneOffset.UTC

    /** The statuses of a vault with `[w]` "Waiting", on hold. */
    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    private val avee =
        Area(
            id = "avee",
            name = "Avee Health",
            tasks = listOf("Tasks/Avee.md"),
            hours = listOf(DaySpan(17 * 60, 20 * 60)),
            order = 1,
        )
    private val hatchup = Area(id = "hatchup", name = "HatchUp", tasks = listOf("Tasks/HatchUp.md"), order = 2)

    private fun at(
        time: String,
        date: LocalDate = day,
    ): Long =
        date
            .atTime(LocalTime.parse(time))
            .toInstant(utc)
            .toEpochMilli()

    private fun meeting(
        from: String,
        to: String,
        title: String = "Meeting $from",
        calendars: List<String> = emptyList(),
        organizer: String? = null,
    ) = WeekMeeting(day, at(from), at(to), title, calendars, organizer = organizer)

    private fun tasksOf(
        path: String,
        text: String,
    ): List<WorkTask> =
        TaskExtractor.extract(MarkdownParser.parseNote(text)).mapIndexed { i, task ->
            WorkTask.of(path, task, key = (path.hashCode().toLong() shl 16) + i)
        }

    private fun items(vararg tasks: List<WorkTask>) = WorkItems(tasks.toList().flatten(), emptyList(), statuses)

    private fun plan(
        items: WorkItems,
        meetings: List<WeekMeeting> = emptyList(),
        areas: List<Area> = emptyList(),
        hours: WorkingHours = WorkingHours(),
        settings: PlanSettings = PlanSettings(),
        now: Long? = null,
        on: LocalDate = day,
    ) = DayPlanner.plan(on, items, meetings, AreaMap(areas), utc, hours, settings, now)

    private fun DayPlan.spans() = planned.associate { it.task.text to it.range }

    @Test
    fun aMeetingTakesTheAreaOfItsTitleFirst() {
        val areas =
            listOf(
                Area(id = "hatchup", name = "HatchUp", titles = listOf("standup")),
                Area(id = "personal", name = "Personal", calendars = listOf("sara@home.example")),
            )
        val calendar = listOf("sara@home.example")
        assertThat(MeetingAreas.areaOf(meeting("09:00", "09:15", "Standup Daily", calendar), areas)?.id)
            .isEqualTo("hatchup")
        assertThat(MeetingAreas.areaOf(meeting("13:00", "14:00", "Lunch", calendar), areas)?.id).isEqualTo("personal")
    }

    @Test
    fun anAddressBeatsADomain() {
        val areas =
            listOf(
                Area(id = "a", organizers = listOf("hatchup.capital"), order = 1),
                Area(id = "b", organizers = listOf("coordinator@hatchup.capital"), order = 2),
            )

        fun by(organizer: String) = MeetingAreas.areaOf(meeting("10:00", "11:00", organizer = organizer), areas)?.id
        assertThat(by("coordinator@hatchup.capital")).isEqualTo("b")
        assertThat(by("ali@hatchup.capital")).isEqualTo("a")
        assertThat(by("x@mail.hatchup.capital")).isEqualTo("a")
        assertThat(by("x@nothatchup.capital")).isNull()
    }

    @Test
    fun organizerMeMatchesOnlyByCalendar() {
        val mine = meeting("10:00", "11:00", calendars = listOf("sara@clinic.example"), organizer = WeekMeeting.ME)
        assertThat(MeetingAreas.areaOf(mine, listOf(Area(id = "avee", organizers = listOf("clinic.example"))))).isNull()
        val byCalendar =
            Area(id = "avee", organizers = listOf("clinic.example"), calendars = listOf("Sara@Clinic.Example "))
        assertThat(MeetingAreas.areaOf(mine, listOf(byCalendar))?.id).isEqualTo("avee")
        // As the week note writes it.
        val note =
            "# 2026-W50\n\n## Wednesday 9 December\n\nFree: none.\n\n" +
                "- 10:00–11:00 Review (sara@clinic.example)\n    - Organizer: me\n"
        val read =
            WeekNotes
                .parse(note, "Calendar/2026-W50.md", utc)
                .single()
                .meetings
                .single()
        assertThat(read.organizer).isEqualTo(WeekMeeting.ME)
    }

    @Test
    fun anAreaWithOnlyCalendarKeysIsAnArea() {
        val areas = AreaConfig.read("[areas.teaching]\ntitles = [\"class\"]\n")
        assertThat(areas.map { it.id }).containsExactly("teaching")
        assertThat(MeetingAreas.areaOf(meeting("10:00", "11:30", "Internet Engineering class"), areas)?.id)
            .isEqualTo("teaching")
        // An area that nothing gives anything is still ignored.
        assertThat(AreaConfig.read("[areas.empty]\nname = \"Empty\"\n")).isEmpty()
        // The settings allow every new key from the vault.
        listOf("calendars", "organizers", "titles", "hours", "days").forEach {
            assertThat(SettingsFromVault.mayBeSet("areas.teaching.$it")).isTrue()
        }
        assertThat(SettingsFromVault.mayBeSet("areas.teaching.block_calendar")).isTrue()
    }

    @Test
    fun theWorkingDayIsTheUnionOfTheHours() {
        val areas =
            AreaConfig.read(
                "[areas.avee]\ntasks = [\"Tasks/Avee.md\"]\nhours = [\"17:00-20:00\"]\n" +
                    "[areas.hatchup]\ntasks = [\"Tasks/HatchUp.md\"]\nhours = [\"09:00-13:00\", \"12:30-17:00\"]\n" +
                    "days = [\"MON\", \"tue\", \"wed\", \"thu\", \"fri\", \"someday\"]\n",
            )
        assertThat(WorkingDay.of(day, areas)).containsExactly(DaySpan(540, 1200))
        assertThat(WorkingDay.of(LocalDate.of(2026, 12, 12), areas)).isEmpty()
        val none = AreaConfig.read("[areas.avee]\ntasks = [\"Tasks/Avee.md\"]\n")
        assertThat(WorkingDay.of(day, none, WorkingHours.parse("08:00-16:30")!!)).containsExactly(DaySpan(480, 990))
        // No working day, no free time; the axis is the default range, for drawing only.
        val saturday = Timeline.build(LocalDate.of(2026, 12, 12), emptyList(), emptyList(), utc, areas = AreaMap(areas))
        assertThat(saturday.free).isEmpty()
        assertThat(saturday.axisStart to saturday.axisEnd).isEqualTo(540 to 1080)
    }

    @Test
    fun theFocusCountsFreeTimeInTheAreasHours() {
        val areas =
            listOf(avee.copy(calendars = listOf("sara@clinic.example")), hatchup.copy(titles = listOf("hatchup")))
        val meetings =
            listOf(
                meeting("17:30", "17:45", "HatchUp sync"),
                meeting("19:00", "20:00", "Review", listOf("sara@clinic.example")),
            )
        val timeline = Timeline.build(day, meetings, emptyList(), utc, areas = AreaMap(areas), focus = Focus.On("avee"))
        assertThat(timeline.free.map { it.start to it.end }).containsExactly(1020 to 1050, 1065 to 1140).inOrder()
        val byTitle = timeline.items.associateBy { it.title }
        assertThat(byTitle.getValue("HatchUp sync").dimmed).isTrue()
        assertThat(byTitle.getValue("Review").dimmed).isFalse()
        assertThat(byTitle.getValue("Review").area?.id).isEqualTo("avee")
    }

    @Test
    fun theBudgetCountsEachAreaOnce() {
        val areas = listOf(avee.copy(calendars = listOf("sara@clinic.example")))
        val calendar = listOf("sara@clinic.example")
        val meetings = listOf(meeting("17:30", "17:45", "A", calendar), meeting("17:40", "18:00", "B", calendar))
        val tasks = listOf(TimelineTask(1, "18:00-18:30 Review", day.toString(), path = "Tasks/Avee.md"))
        val map = AreaMap(areas)
        val timeline = Timeline.build(day, meetings, tasks, utc, areas = map)
        val budget = DayBudget.of(timeline, map)
        assertThat(budget).containsExactly(BudgetRow(areas.single(), 60, 180))
        assertThat(budget.single().over).isFalse()
        assertThat(Timeline.duration(budget.single().booked)).isEqualTo("1h")
    }

    @Test
    fun thePlanOrdersByPriorityThenLateness() {
        val items =
            items(
                tasksOf(
                    "Tasks/T.md",
                    "- [ ] B 📅 2026-12-09\n- [ ] A ⏫ 📅 2026-12-09\n- [ ] C ⏳ 2026-12-07\n- [ ] D 📅 2026-12-08\n",
                ),
            )
        val plan = plan(items, now = at("08:00"))
        assertThat(plan.planned.map { it.task.text to it.range })
            .containsExactly("A" to "09:00-09:30", "C" to "09:30-10:00", "D" to "10:00-10:30", "B" to "10:30-11:00")
            .inOrder()
    }

    @Test
    fun thePlanLeavesABufferAfterMeetings() {
        val items = items(tasksOf("Tasks/T.md", "- [ ] One 📅 2026-12-09\n"))
        val meetings = listOf(meeting("09:00", "09:50"))
        assertThat(plan(items, meetings).spans()).containsExactly("One", "10:00-10:30")
        assertThat(plan(items, meetings, settings = PlanSettings(buffer = 0, step = 5)).spans())
            .containsExactly("One", "09:50-10:20")
    }

    @Test
    fun thePlanStartsAfterNow() {
        val items = items(tasksOf("Tasks/T.md", "- [ ] One 📅 2026-12-09\n"))
        assertThat(plan(items, now = at("13:07")).spans()).containsExactly("One", "13:15-13:45")
        val tomorrow = items(tasksOf("Tasks/T.md", "- [ ] Two 📅 2026-12-10\n"))
        assertThat(
            plan(tomorrow, now = at("13:07"), on = day.plusDays(1)).spans(),
        ).containsExactly("Two", "09:00-09:30")
    }

    @Test
    fun aTaskGoesInItsAreasHours() {
        val areas = listOf(avee, hatchup.copy(hours = listOf(DaySpan(9 * 60, 17 * 60))))
        val items =
            items(
                tasksOf("Tasks/Avee.md", "- [ ] Avee work ⏫ 📅 2026-12-09\n"),
                tasksOf("Tasks/HatchUp.md", "- [ ] HatchUp work 📅 2026-12-09\n"),
            )
        assertThat(plan(items, areas = areas).spans())
            .containsExactly("HatchUp work", "09:00-09:30", "Avee work", "17:00-17:30")
    }

    @Test
    fun aTaskThatFitsNowhereIsListed() {
        val items = items(tasksOf("Tasks/T.md", "- [ ] Long 📅 2026-12-09\n"))
        val plan =
            plan(
                items,
                listOf(meeting("09:00", "09:40")),
                hours = WorkingHours.parse("09:00-10:00")!!,
                settings = PlanSettings(length = 60),
            )
        assertThat(plan.planned).isEmpty()
        assertThat(plan.unfit.map { it.text }).containsExactly("Long")
    }

    @Test
    fun thePlanKeepsTimedTasksAndSkipsWaiting() {
        val other = day.plusDays(1)
        val after = other.plusDays(1)
        val items =
            items(
                tasksOf(
                    "Tasks/T.md",
                    "- [ ] 09:00-10:00 Fixed 📅 $other\n- [ ] Next 📅 $other\n- [w] Wait 📅 $other\n" +
                        "- [ ] Later 🛫 $after 📅 $other\n",
                ),
            )
        assertThat(plan(items, now = at("08:00"), on = other).spans()).containsExactly("Next", "10:00-10:30")
    }

    @Test
    fun applyWritesARangeAtTheStartOfTheText() {
        val line = "- [ ] Write the review ⏫ 📅 2026-12-09"
        val note = "# Tasks\n\n$line\n"
        val planned = VaultEdits.setTime(2, "Write the review", "14:00-15:00")(note)!!
        assertThat(planned).isEqualTo("# Tasks\n\n- [ ] 14:00-15:00 Write the review ⏫ 📅 2026-12-09\n")
        // Undo gives the line back.
        val receipt = EditUndo.receipt("Tasks/T.md", note, planned, EditUndo.What.Plan)!!
        assertThat(receipt.said).isEqualTo("Planned: 14:00-15:00 Write the review")
        assertThat(EditUndo.reverted(planned, receipt)).isEqualTo(note)
        // Clear time on the planned line gives it back too.
        assertThat(VaultEdits.setTime(2, "14:00-15:00 Write the review", null)(planned)).isEqualTo(note)
    }

    @Test
    fun theShoppingListIsNotPlanned() {
        val tasks =
            tasksOf("Tasks/Shopping.md", "- [ ] 09:00-17:30 Paint 📅 $day\n- [ ] Rope 📅 $day\n") +
                tasksOf("Tasks/Home.md", "- [ ] Call Sara 📅 $day\n")

        fun planned(shopping: String?) = plan(WorkItems(tasks, emptyList(), statuses, shopping = shopping)).spans()
        // Its items are neither placed nor in the way of what is.
        val free = plan(items(tasksOf("Tasks/Home.md", "- [ ] Call Sara 📅 $day\n"))).spans()
        assertThat(planned("Tasks/Shopping.md")).isEqualTo(free)
        assertThat(planned(null)["Call Sara"]).isNotEqualTo(free["Call Sara"])
    }

    @Test
    fun applyRefusesALineThatMoved() {
        val note = "- [ ] First 📅 2026-12-09\n- [ ] Second 📅 2026-12-09\n"
        val plan = listOf(Triple(0, "First", "09:00-09:30"), Triple(1, "Second", "09:30-10:00"))
        // The first one's line changed before Apply.
        var text = note.replace("First", "First, and more")
        val refused = mutableListOf<String>()
        plan.forEach { (line, task, range) ->
            try {
                text = VaultEdits.setTime(line, task, range)(text) ?: text
            } catch (_: TaskNotFound) {
                refused += task
            }
        }
        assertThat(refused).containsExactly("First")
        assertThat(text).isEqualTo("- [ ] First, and more 📅 2026-12-09\n- [ ] 09:30-10:00 Second 📅 2026-12-09\n")
        // The edit takes the line it is given; the repository finds the line first, as every task edit does.
        assertThrows(TaskNotFound::class.java) { VaultEdits.setTime(0, "First", "09:00-09:30")("\n$note") }
    }
}

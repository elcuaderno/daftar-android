package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.WorkSettings
import org.junit.Test

/**
 * The work items' settings and statuses as a vault's `.daftar.toml` says
 * them: `onHoldIsOpenAndStarted` is the test every Daftar app must have
 * (`work-items.md` in daftar-linux's `docs/specs/`, section 12), by the
 * spec's name; the rest are the `[work]` table's keys and ranges.
 */
class WorkSettingsTest {
    @Test
    fun onHoldIsOpenAndStarted() {
        val toml =
            """
            [tasks.statuses.waiting]
            symbol = "w"
            name = "Waiting"
            next = "x"
            type = "ON_HOLD"
            category = "started"

            [tasks.statuses.shipped]
            symbol = "s"
            name = "Shipped"
            type = "DONE"
            category = "backlog"

            [tasks.statuses.someday]
            symbol = "z"
            name = "Someday"
            type = "TODO"
            category = "backlog"
            """.trimIndent()
        val statuses = DaftarPlaces.of(toml).statuses(null)
        val waiting = statuses.of('w')
        assertThat(waiting.type).isEqualTo(StatusType.ON_HOLD)
        assertThat(waiting.isOpen).isTrue()
        assertThat(waiting.category).isEqualTo(TaskCategory.STARTED)
        assertThat(statuses.onHold).isEqualTo(waiting)
        // A category that does not fit the type is the type's own.
        assertThat(statuses.of('s').category).isEqualTo(TaskCategory.COMPLETED)
        assertThat(statuses.of('z').category).isEqualTo(TaskCategory.BACKLOG)
        // Without one, each type's default; a non-task has none.
        assertThat(statuses.of(' ').category).isEqualTo(TaskCategory.UNSTARTED)
        assertThat(statuses.of('/').category).isEqualTo(TaskCategory.STARTED)
        assertThat(statuses.of('-').category).isEqualTo(TaskCategory.CANCELED)
        assertThat(StatusType.NON_TASK.categoryFor(TaskCategory.STARTED)).isNull()
        // The allow-list lets the category and the type through.
        val resolved = SettingsFromVault.resolved(toml)
        assertThat(resolved.text("tasks.statuses.waiting.category")).isEqualTo("started")
        assertThat(resolved.text("tasks.statuses.waiting.type")).isEqualTo("ON_HOLD")
        assertThat(
            SettingsFromVault.resolved("[tasks.statuses.a]\ncategory = \"soon\"\n").text("tasks.statuses.a.category"),
        ).isNull()
    }

    @Test
    fun theWorkTableIsReadWithItsDefaults() {
        assertThat(WorkConfig.of(SettingsFromVault.resolved(""))).isEqualTo(WorkSettings())
        val toml =
            """
            [work]
            archive_folder = "Archive/"
            archive_after_days = 30
            tasks_folder = "Work"
            epic_statuses = ["Idea", "active", "idea", "shipped"]
            epic_closed = ["shipped", "lost"]
            reason_max = 80
            """.trimIndent()
        val work = WorkConfig.of(SettingsFromVault.resolved(toml))
        assertThat(work.archiveFolder).isEqualTo("Archive")
        // A path out of the vault is not one.
        assertThat(WorkConfig.of(SettingsFromVault.resolved("[work]\narchive_folder = \"/tmp\"\n")).archiveFolder)
            .isEqualTo("Tasks/Archive")
        assertThat(work.archiveAfterDays).isEqualTo(30)
        assertThat(work.tasksFolder).isEqualTo("Work")
        assertThat(work.epicStatuses).containsExactly("idea", "active", "shipped").inOrder()
        // A closed status that is not one of the statuses is left out.
        assertThat(work.epicClosed).containsExactly("shipped")
        assertThat(work.reasonMax).isEqualTo(80)
        assertThat(work.epicStatus("Shipped")).isEqualTo("shipped")
        assertThat(work.epicStatus("nope")).isEqualTo("idea")
    }

    @Test
    fun aWorkValueOutOfItsRangeIsTheDefault() {
        val toml = "[work]\narchive_after_days = 36501\nreason_max = 0\n"
        val resolved = SettingsFromVault.resolved(toml)
        assertThat(resolved.whole("work.archive_after_days")).isNull()
        assertThat(resolved.refused).isEmpty()
        val work = WorkConfig.of(resolved)
        assertThat(work.archiveAfterDays).isEqualTo(90)
        assertThat(work.reasonMax).isEqualTo(120)
        val edges = WorkConfig.of(SettingsFromVault.resolved("[work]\narchive_after_days = 0\nreason_max = 10000\n"))
        assertThat(edges.archiveAfterDays).isEqualTo(0)
        assertThat(edges.reasonMax).isEqualTo(10_000)
    }
}

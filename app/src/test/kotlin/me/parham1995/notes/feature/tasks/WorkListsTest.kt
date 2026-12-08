package me.parham1995.notes.feature.tasks

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskCategory
import me.parham1995.notes.markdown.TaskStatus
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkTask
import org.junit.Test
import java.time.LocalDate

/**
 * The Ready and Waiting lists as the tasks screen shows them
 * (`work-items.md` in daftar-linux's `docs/specs/`, section 6).
 */
class WorkListsTest {
    private val statuses =
        TaskStatuses.of(emptyList(), listOf(TaskStatus('w', "Waiting", 'x', StatusType.ON_HOLD, TaskCategory.STARTED)))

    private fun row(task: WorkTask) =
        WorkTaskRow(
            id = task.key,
            noteId = 1,
            text = task.text,
            state = "UNCHECKED",
            section = task.section,
            blockIndex = 0,
            line = task.line,
            actionableOn = null,
            recurring = null,
            notePath = task.path,
            noteTitle = task.path.removeSuffix(".md"),
            vaultId = 1,
            status = task.status.toString(),
            reason = null,
            start = null,
            scheduled = null,
            due = null,
            priority = null,
            taskId = null,
            dependsOn = "",
            waiting = task.waiting,
            epic = null,
            parentLine = null,
            headingLinks = "",
        )

    private fun vault(vararg tasks: WorkTask): VaultWork =
        VaultWork(1, WorkItems(tasks.toList(), emptyList(), statuses), tasks.associate { it.key to row(it) })

    @Test
    fun `a name that reads as nothing is a group apart from Someone, with a key of its own`() {
        val lists =
            workLists(
                vault(
                    WorkTask("A.md", 0, "Ship", 'w', key = 1),
                    WorkTask("A.md", 1, "Order", ' ', waiting = "[[#Vendors]]", key = 2),
                ),
                LocalDate.of(2026, 12, 1),
                null,
            )
        assertThat(lists.waiting.map { it.title }).containsExactly("", null)
        assertThat(lists.waiting.map { it.key }.toSet()).hasSize(2)
    }

    @Test
    fun `the file filter holds for Ready and Waiting too`() {
        val work =
            vault(
                WorkTask("A.md", 0, "a ready", ' ', key = 1),
                WorkTask("B.md", 0, "b ready", ' ', key = 2),
                WorkTask("A.md", 1, "a waits", ' ', waiting = "Arian", key = 3),
                WorkTask("B.md", 1, "b waits", ' ', waiting = "Arian", key = 4),
                WorkTask("B.md", 2, "b on hold", 'w', key = 5),
            )
        val day = LocalDate.of(2026, 12, 1)
        val all = workLists(work, day, null)
        assertThat(all.ready.flatMap { it.rows }.map { it.text }).containsAtLeast("a ready", "b ready")
        val a = workLists(work, day, "A.md")
        assertThat(
            a.ready
                .flatMap { it.rows }
                .map { it.notePath }
                .toSet(),
        ).containsExactly("A.md")
        assertThat(a.waiting.flatMap { it.rows }.map { it.text }).containsExactly("a waits")
        // A group with nothing left in the file is not shown.
        assertThat(a.waiting.map { it.title }).containsExactly("Arian")
    }
}

package me.parham1995.notes.feature.work

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.parham1995.notes.data.TaskForm
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WorkRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.markdown.InlineFields
import me.parham1995.notes.ui.TaskWorkHandler

/**
 * What a task's form and menu write, for any view model that shows tasks:
 * whom it waits for and its epic, an ID, and what it waits on, each through
 * [VaultWriteRepository] (`work-items.md` in notes-linux's `docs/specs/`,
 * sections 3 and 4.2). [current] is the vault's work as it is now, and
 * [said] reports what came of each write.
 */
class TaskWorkController(
    private val scope: CoroutineScope,
    private val writes: VaultWriteRepository,
    private val work: WorkRepository,
    private val current: () -> VaultWork,
    private val said: (WriteResult) -> Unit,
) : TaskWorkHandler {
    override fun saveFields(
        form: TaskForm,
        waiting: String,
        epic: String,
    ) {
        scope.launch {
            said(writes.setTaskFields(form.task, mapOf(InlineFields.WAITING to waiting, InlineFields.EPIC to epic)))
        }
    }

    override fun addId(form: TaskForm) = addId(form.task)

    /** Gives [task] a new ID, drawn from its note's prefix (the menu's Add ID). */
    fun addId(task: TaskRow) {
        scope.launch { said(writes.addTaskId(task, work.newId(task.vaultId, task.notePath))) }
    }

    override fun removeBlocker(
        form: TaskForm,
        id: String,
    ) {
        scope.launch { said(writes.unblockTask(form.task, id)) }
    }

    override fun addBlocker(
        form: TaskForm,
        blocker: WorkTaskRow,
    ) {
        scope.launch {
            // The ID the index read stays the blocker's; one is drawn only when it has none.
            val has = blocker.taskId
            val id = has ?: work.newId(blocker.vaultId, blocker.notePath)
            said(writes.blockTask(form.task, blocker.toTaskRow(), has, id))
        }
    }

    override fun candidates(
        form: TaskForm,
        query: String,
    ): List<WorkTaskRow> = current().candidates(form.task.id, query)
}

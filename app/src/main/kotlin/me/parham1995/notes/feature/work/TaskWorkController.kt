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
import me.parham1995.notes.feature.tasks.describe
import me.parham1995.notes.markdown.InlineFields
import me.parham1995.notes.ui.Said
import me.parham1995.notes.ui.TaskWorkHandler
import me.parham1995.notes.ui.undoable

/**
 * What a task's form and menu write, for any view model that shows tasks:
 * whom it waits for and its epic, an ID, and what it waits on, each through
 * [VaultWriteRepository] (`work-items.md` in daftar-linux's `docs/specs/`,
 * sections 3 and 4.2). [current] is the vault's work as it is now, and
 * [said] reports what came of each write: the form's Save with Undo
 * (`redesign.md`, section 13).
 */
class TaskWorkController(
    private val scope: CoroutineScope,
    private val writes: VaultWriteRepository,
    private val work: WorkRepository,
    private val current: () -> VaultWork,
    private val said: suspend (Said) -> Unit,
) : TaskWorkHandler {
    override fun saveFields(
        form: TaskForm,
        waiting: String,
        epic: String,
    ) {
        val fields = changes(form, waiting, epic)
        if (fields.isEmpty()) return
        scope.launch { said(writes.undoable({ it.describe() }) { writes.setTaskFields(form.task, fields) }) }
    }

    override fun addId(form: TaskForm) = addId(form.task)

    /** Gives [task] a new ID, drawn from its note's prefix (the menu's Add ID). */
    fun addId(task: TaskRow) {
        scope.launch { said(plain(writes.addTaskId(task, work.newId(task.vaultId, task.notePath)))) }
    }

    override fun removeBlocker(
        form: TaskForm,
        id: String,
    ) {
        scope.launch { said(plain(writes.unblockTask(form.task, id))) }
    }

    override fun addBlocker(
        form: TaskForm,
        blocker: WorkTaskRow,
    ) {
        scope.launch {
            // Drawn for a blocker with no ID; one it has on disk stays its own.
            val id = blocker.taskId ?: work.newId(blocker.vaultId, blocker.notePath)
            said(plain(writes.blockTask(form.task, blocker.toTaskRow(), id)))
        }
    }

    override fun candidates(
        form: TaskForm,
        query: String,
    ): List<WorkTaskRow> = current().candidates(form.task.id, query)

    private fun plain(result: WriteResult) = Said(result.describe(), failure = result is WriteResult.Refused)

    companion object {
        /**
         * The fields the form's Save writes: only those [waiting] and [epic]
         * changed from what [form] showed. A field the person did not touch
         * is left as the line writes it, not written again from the index's
         * reading of it.
         */
        fun changes(
            form: TaskForm,
            waiting: String,
            epic: String,
        ): Map<String, String> =
            buildMap {
                if (waiting != form.waiting) put(InlineFields.WAITING, waiting)
                if (epic != form.epic) put(InlineFields.EPIC, epic)
            }
    }
}

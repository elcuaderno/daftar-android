package me.parham1995.notes.widget

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.parham1995.notes.R
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.WriteResult
import me.parham1995.notes.data.database.TaskRow
import java.time.LocalDate

/**
 * A tap on a task row's box: the task is ticked, as a tick in the app does
 * it ([VaultWriteRepository.completeTask]).
 */
class TickTask : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) = TaskActions.run(context, parameters) { writes, task -> writes.completeTask(task) }
}

/**
 * A tap on a task row's push glyph: the task moves to tomorrow, as the swipe
 * on the task list does it ([VaultWriteRepository.rescheduleTask]).
 */
class PushTask : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) = TaskActions.run(context, parameters) { writes, task ->
        writes.rescheduleTask(task, LocalDate.now().plusDays(1).toString())
    }
}

/**
 * What a task row's actions carry and how they find the task again.
 *
 * A row names its task by note, line and text rather than by the task's id:
 * a sync between the drawing and the tap reindexes the note and hands its
 * tasks new ids, while the line and the text are what the write path checks
 * anyway ([me.parham1995.notes.markdown.TaskLine.locate]).
 */
internal object TaskActions {
    private val NOTE = ActionParameters.Key<Long>("task_note")
    private val LINE = ActionParameters.Key<Int>("task_line")
    private val TEXT = ActionParameters.Key<String>("task_text")

    /** The parameters a row's actions are drawn with. */
    fun parametersOf(task: TaskRow): ActionParameters =
        actionParametersOf(NOTE to task.noteId, LINE to task.line, TEXT to task.text)

    /**
     * Finds the task [parameters] name in [tasksIn] and hands it to [write].
     * Null when it is not there any more, which is said the way a refusal is.
     */
    suspend fun act(
        parameters: ActionParameters,
        tasksIn: suspend (Long) -> List<TaskRow>,
        write: suspend (TaskRow) -> WriteResult,
    ): WriteResult? {
        val note = parameters[NOTE] ?: return null
        val line = parameters[LINE] ?: return null
        val text = parameters[TEXT] ?: return null
        return tasksIn(note).at(line, text)?.let { write(it) }
    }

    /**
     * Runs one action through the app's write path, then redraws the
     * widget: a queued write is not pushed yet, so nothing else would.
     */
    suspend fun run(
        context: Context,
        parameters: ActionParameters,
        write: suspend (VaultWriteRepository, TaskRow) -> WriteResult,
    ) {
        val entry = context.widgetEntryPoint()
        val writes = entry.vaultWriteRepository()
        val result = act(parameters, entry.vaultRepository()::tasksIn) { write(writes, it) }
        if (result == null || result is WriteResult.Refused) {
            context.sayFailed(R.string.widget_task_failed)
        }
        TasksAppWidget().updateAll(context)
    }
}

/** Says why a widget's tap did nothing: a toast, since there is no screen open to say it on. */
internal suspend fun Context.sayFailed(
    @StringRes text: Int,
) = withContext(Dispatchers.Main) { Toast.makeText(this@sayFailed, text, Toast.LENGTH_LONG).show() }

/**
 * The task on [line] when its text still reads [text], and otherwise the
 * first with that text -- a note grows lines above its tasks.
 */
internal fun List<TaskRow>.at(
    line: Int,
    text: String,
): TaskRow? = firstOrNull { it.line == line && it.text == text } ?: firstOrNull { it.text == text }

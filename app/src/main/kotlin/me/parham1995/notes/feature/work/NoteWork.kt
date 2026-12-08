package me.parham1995.notes.feature.work

import me.parham1995.notes.data.TaskMarks
import me.parham1995.notes.data.VaultWork
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.markdown.EpicCard

/**
 * A note's work items as the reader shows them (`work-items.md` in
 * daftar-linux's `docs/specs/`, sections 4.1 and 5.5): what each of its task
 * rows shows beyond its text, by the line it is written on, and the panel
 * above it when the note is an epic.
 */
data class NoteWork(
    val marks: Map<Int, TaskMarks> = emptyMap(),
    val panel: EpicPanel? = null,
) {
    companion object {
        /** The work of the note at [path] in [vault]. */
        fun of(
            vault: VaultWork,
            path: String,
        ): NoteWork {
            val items = vault.items
            val marks =
                items.tasks
                    .filter { it.path == path }
                    // The reader is one note: its headings say the epic, so its rows do not.
                    .mapNotNull { task -> vault.marks(task.key, withEpic = false)?.let { task.line to it } }
                    .filterNot { it.second.isEmpty }
                    .toMap()
            val panel =
                vault.items.card(path)?.let { card ->
                    val open = items.epicTasks(path).filter { items.isOpen(it) }
                    EpicPanel(
                        card = card,
                        groups =
                            open
                                .mapNotNull { vault.row(it) }
                                .groupBy { it.notePath }
                                .map { (_, rows) ->
                                    EpicPanelGroup(rows.first().noteTitle, rows.map { it.toTaskRow() })
                                },
                        marks =
                            open
                                .mapNotNull { i ->
                                    vault.marks(items.tasks[i].key, withEpic = false)?.let {
                                        items.tasks[i].key to
                                            it
                                    }
                                }.toMap(),
                    )
                }
            return NoteWork(marks, panel)
        }
    }
}

/** An epic's panel: its summary, and its open tasks by the note that holds them. */
data class EpicPanel(
    val card: EpicCard,
    val groups: List<EpicPanelGroup>,
    /** What each task's row shows beyond its text, by its id. */
    val marks: Map<Long, TaskMarks> = emptyMap(),
)

data class EpicPanelGroup(
    val title: String,
    val rows: List<TaskRow>,
)

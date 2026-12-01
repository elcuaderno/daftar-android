package me.parham1995.notes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import me.parham1995.notes.data.database.AliasDao
import me.parham1995.notes.data.database.EpicNoteRow
import me.parham1995.notes.data.database.NoteDao
import me.parham1995.notes.data.database.TaskDao
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.data.database.byPath
import me.parham1995.notes.markdown.FrontMatter
import me.parham1995.notes.markdown.LinkResolver
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkNote
import me.parham1995.notes.markdown.WorkSettings
import me.parham1995.notes.markdown.WorkTask
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * One vault's work items, read from its index: the tasks with what ties
 * them together, the epics, and the Ready and Waiting lists
 * (`work-items.md` in notes-linux's `docs/specs/`). [rows] are the index's
 * rows of [items]'s tasks, by their id, which is each task's
 * [WorkTask.key], so a view can tick or open the task it shows.
 */
data class VaultWork(
    val vaultId: Long = 0,
    val items: WorkItems = WorkItems(emptyList(), emptyList()),
    val rows: Map<Long, WorkTaskRow> = emptyMap(),
    /** Each epic note's id, by its path, to open it. */
    val noteIds: Map<String, Long> = emptyMap(),
) {
    /** The index's row of [items]'s task [i]. */
    fun row(i: Int): WorkTaskRow? = rows[items.tasks[i].key]

    /** The task the index's row [taskId] is, in [items]. */
    fun indexOf(taskId: Long): Int? = items.indexOf(taskId)
}

/**
 * The work items of a vault, worked out once from its index whenever the
 * index, its statuses or its `[work]` settings change, and off the main
 * thread. Every query names its vault.
 */
@Singleton
class WorkRepository
    @Inject
    constructor(
        private val tasks: TaskDao,
        private val notes: NoteDao,
        private val aliases: AliasDao,
        private val config: ObsidianConfigStore,
        private val files: VaultFileStore,
    ) {
        /** The work of whichever vault [vault] names, kept current. */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun work(vault: Flow<Long>): Flow<VaultWork> =
            vault
                .flatMapLatest { id ->
                    combine(
                        tasks.work(id),
                        notes.epics(id),
                        config.taskStatuses(flowOf(id)),
                        config.work(flowOf(id)),
                    ) { rows, epics, statuses, settings -> Inputs(id, rows, epics, statuses, settings) }
                }.mapLatest { build(it) }
                .flowOn(Dispatchers.Default)

        /** The work of [vaultId] as it is now. */
        suspend fun work(vaultId: Long): VaultWork = work(flowOf(vaultId)).first()

        /**
         * A new ID for a task of the note at [path] in [vaultId]
         * (`work-items.md`, section 3.2): the note's `prefix`, drawn again
         * until no task of the vault has it.
         */
        suspend fun newId(
            vaultId: Long,
            path: String,
            random: Random = Random.Default,
        ): String {
            val taken = tasks.ids(vaultId).toHashSet()
            val prefix =
                files.readText(vaultId, path)?.let { text ->
                    FrontMatter
                        .parse(text)
                        .firstOrNull { it.key.trim().equals("prefix", ignoreCase = true) }
                        ?.values
                        ?.firstOrNull()
                }
            return WorkItems.newId(prefix, { it in taken }) { random.nextInt(it) }
        }

        private data class Inputs(
            val vaultId: Long,
            val rows: List<WorkTaskRow>,
            val epics: List<EpicNoteRow>,
            val statuses: TaskStatuses,
            val settings: WorkSettings,
        )

        private suspend fun build(inputs: Inputs): VaultWork {
            val paths = notes.allIds(inputs.vaultId).map { it.path }
            val named = aliases.inVault(inputs.vaultId).byPath()
            val resolver = LinkResolver(paths, named)
            val epicNotes =
                inputs.epics.map { note ->
                    WorkNote(
                        path = note.path,
                        name = note.title,
                        type = "epic",
                        status = note.epicStatus,
                        target = note.epicTarget,
                        id = note.epicId,
                        aliases = named[note.path].orEmpty(),
                    )
                }
            val items =
                WorkItems(
                    tasks = inputs.rows.map { it.work() },
                    notes = epicNotes,
                    statuses = inputs.statuses,
                    settings = inputs.settings,
                    resolve = { target, from -> resolver.resolve(target, from) },
                )
            return VaultWork(
                vaultId = inputs.vaultId,
                items = items,
                rows = inputs.rows.associateBy { it.id },
                noteIds = inputs.epics.associate { it.path to it.id },
            )
        }

        private fun WorkTaskRow.work(): WorkTask =
            WorkTask(
                path = notePath,
                line = line,
                text = text,
                status = status.firstOrNull() ?: ' ',
                section = section,
                id = taskId,
                dependsOn = dependsOn.split(',').filter { it.isNotBlank() },
                waiting = waiting,
                epic = epic,
                parentLine = parentLine,
                headingLinks = headingLinks.lines().filter { it.isNotBlank() },
                start = start,
                scheduled = scheduled,
                due = due,
                priority = priority,
                key = id,
            )
    }

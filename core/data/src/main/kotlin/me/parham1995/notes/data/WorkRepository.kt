package me.parham1995.notes.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import me.parham1995.notes.data.database.AliasDao
import me.parham1995.notes.data.database.BlobDao
import me.parham1995.notes.data.database.EpicNoteRow
import me.parham1995.notes.data.database.NoteDao
import me.parham1995.notes.data.database.TaskDao
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.WorkTaskRow
import me.parham1995.notes.data.database.byPath
import me.parham1995.notes.markdown.BlockedMark
import me.parham1995.notes.markdown.FrontMatter
import me.parham1995.notes.markdown.LinkResolver
import me.parham1995.notes.markdown.QueryTask
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.WorkItems
import me.parham1995.notes.markdown.WorkNote
import me.parham1995.notes.markdown.WorkSettings
import me.parham1995.notes.markdown.WorkTask
import me.parham1995.notes.obsidian.FolderLogos
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * One vault's work items, read from its index: the tasks with what ties
 * them together, the epics, and the Ready and Waiting lists
 * (`work-items.md` in daftar-linux's `docs/specs/`). [rows] are the index's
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

    /**
     * What a row of the task [taskId] shows beyond its text (`work-items.md`,
     * section 4.1): whom it waits for, what blocks it, and its epic's name
     * when [withEpic] (a view that mixes epics); null when it is not one of
     * this vault's tasks.
     */
    fun marks(
        taskId: Long,
        withEpic: Boolean = true,
    ): TaskMarks? {
        val i = indexOf(taskId) ?: return null
        val blocked = items.blockedMark(i)
        return TaskMarks(
            waiting = items.tasks[i].waiting?.let(WorkItems::waitingName),
            waitingValue = items.tasks[i].waiting,
            blocked = blocked,
            blocker = blocked?.let { row(it.blocker) },
            epic = items.epic(i)?.name?.takeIf { withEpic },
            id = items.tasks[i].id,
        )
    }

    /**
     * The task form's fields for the task [at] names, found again by where
     * it is rather than by its row id: every write to a note indexes it
     * again, and that gives each of its tasks a new id, so a form held by
     * the id closed itself after its own first write. Null when the note no
     * longer has the task.
     */
    fun form(at: TaskAt): TaskForm? {
        if (at.vaultId != vaultId) return null
        val found =
            rows.values
                .filter { it.notePath == at.notePath && it.text == at.text }
                .minByOrNull { kotlin.math.abs(it.line - at.line) } ?: return null
        return form(found.id)
    }

    /** The task form's fields for [taskId] (`work-items.md`, section 4.2); null when it is not one of these tasks. */
    fun form(taskId: Long): TaskForm? {
        val i = indexOf(taskId) ?: return null
        val task = items.tasks[i]
        val row = row(i) ?: return null
        return TaskForm(
            task = row.toTaskRow(),
            waiting = task.waiting.orEmpty(),
            epic = task.epic.orEmpty(),
            id = task.id,
            blockers =
                task.dependsOn.map { id ->
                    val holder = items.withId(id).firstOrNull()
                    Blocker(id, holder?.let { items.tasks[it].text }, holder?.let { items.isOpen(it) } == true)
                },
        )
    }

    /**
     * The open tasks [taskId] could wait on, those whose text holds [query]
     * (in any case), in the vault's order: every open task but itself.
     */
    fun candidates(
        taskId: Long,
        query: String,
    ): List<WorkTaskRow> =
        items.tasks.indices
            .filter { items.isOpen(it) && items.tasks[it].key != taskId }
            .filter { query.isBlank() || items.tasks[it].text.contains(query.trim(), ignoreCase = true) }
            .mapNotNull { row(it) }

    /** [base] with what the work items know of the task [taskId]: its ID, epic, blocks and whom it waits for. */
    fun view(
        taskId: Long,
        base: QueryTask,
    ): QueryTask = indexOf(taskId)?.let { items.queryTask(it, base) } ?: base
}

/** The logo of the nearest folder holding [path] that has one, among [logos] by folder; null for none. */
fun logoOf(
    path: String,
    logos: Map<String, String>,
): String? {
    var folder = path.substringBeforeLast('/', "")
    while (true) {
        logos[folder]?.let { return it }
        if (folder.isEmpty()) return null
        folder = folder.substringBeforeLast('/', "")
    }
}

/** What a task row shows beyond its text and reason (`work-items.md`, section 4.1). */
data class TaskMarks(
    /** Whom it waits for, as shown: a wikilink by its text. */
    val waiting: String? = null,
    /** Whom it waits for, as written: what asking "Waiting for" again is prefilled with. */
    val waitingValue: String? = null,
    /** What blocks it: the first open blocker, cut, and how many more. */
    val blocked: BlockedMark? = null,
    /** The first open blocker's row, to open it at its line. */
    val blocker: WorkTaskRow? = null,
    /** The epic's name, where the view mixes epics. */
    val epic: String? = null,
    /** Its ID, which the row does not show but its menu copies. */
    val id: String? = null,
) {
    val isEmpty: Boolean get() = waiting == null && blocked == null && epic == null
}

/**
 * Where a task is, as a form keeps it open by: its vault, note, line and
 * text, which a write that changes its fields, ID or dependencies leaves as
 * they were, where its row id does not.
 */
data class TaskAt(
    val vaultId: Long,
    val notePath: String,
    val line: Int,
    val text: String,
)

/** One ID of a task's `⛔`, with the text of the task that has it, when one does. */
data class Blocker(
    val id: String,
    val text: String?,
    val open: Boolean,
)

/** The task form's fields: whom it waits for, its epic, its ID, and what it waits on. */
data class TaskForm(
    val task: TaskRow,
    val waiting: String,
    val epic: String,
    val id: String?,
    val blockers: List<Blocker>,
)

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
        private val blobs: BlobDao,
        /** The shopping list's note, whose tasks the lists leave out. */
        private val shopping: ShoppingNotes = ShoppingNotes.NONE,
    ) {
        /**
         * The logos of the folders of whichever vault [vault] names, by
         * folder ([FolderLogos]): an epic's card leads with its folder's, or
         * a parent folder's, as the Job Board draws a company's.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun logos(vault: Flow<Long>): Flow<Map<String, String>> =
            vault.flatMapLatest { id -> blobs.attachmentPaths(id) }.mapLatest { FolderLogos.byFolder(it) }

        /**
         * The work of whichever vault [vault] names, kept current. Built
         * again only when what it is built from changed: both queries read
         * `notes`, which the reader writes on every scroll and every open,
         * and Room hands back the same rows for each of those.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        fun work(vault: Flow<Long>): Flow<VaultWork> =
            vault
                .flatMapLatest { id ->
                    combine(
                        tasks.work(id),
                        notes.epics(id),
                        config.taskStatuses(flowOf(id)),
                        config.work(flowOf(id)),
                        shopping.of(flowOf(id)),
                    ) { rows, epics, statuses, settings, note -> Inputs(id, rows, epics, statuses, settings, note) }
                }.distinctUntilChanged()
                .mapLatest { build(it) }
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
            val shopping: String?,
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
                    shopping = inputs.shopping,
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
                reason = reason,
                key = id,
            )
    }

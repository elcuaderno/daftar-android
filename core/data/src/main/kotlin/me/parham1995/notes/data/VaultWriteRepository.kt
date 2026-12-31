package me.parham1995.notes.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.parham1995.notes.data.database.BlobDao
import me.parham1995.notes.data.database.BlobEntity
import me.parham1995.notes.data.database.PendingEditDao
import me.parham1995.notes.data.database.PendingEditEntity
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.VaultDao
import me.parham1995.notes.data.database.VaultEntity
import me.parham1995.notes.markdown.EditUndo
import me.parham1995.notes.markdown.IdTaken
import me.parham1995.notes.markdown.InlineFields
import me.parham1995.notes.markdown.NoteChanged
import me.parham1995.notes.markdown.NoteExists
import me.parham1995.notes.markdown.Okf
import me.parham1995.notes.markdown.OkfFailure
import me.parham1995.notes.markdown.OpenCodeBlock
import me.parham1995.notes.markdown.ParsedTask
import me.parham1995.notes.markdown.PropertyEdit
import me.parham1995.notes.markdown.PropertyFailure
import me.parham1995.notes.markdown.RepeatNeedsDay
import me.parham1995.notes.markdown.SelfBlock
import me.parham1995.notes.markdown.ShoppingList
import me.parham1995.notes.markdown.StatusType
import me.parham1995.notes.markdown.TaskFields
import me.parham1995.notes.markdown.TaskIds
import me.parham1995.notes.markdown.TaskLine
import me.parham1995.notes.markdown.TaskNotFound
import me.parham1995.notes.markdown.TaskStatuses
import me.parham1995.notes.markdown.TextMoved
import me.parham1995.notes.markdown.VaultEdits
import me.parham1995.notes.obsidian.DaftarToml
import me.parham1995.notes.obsidian.SettingsFromVault
import me.parham1995.notes.obsidian.TomlValue
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerFailure
import me.parham1995.notes.obsidian.TrackerKind
import me.parham1995.notes.sync.Author
import me.parham1995.notes.sync.BlobKind
import me.parham1995.notes.sync.LocalState
import me.parham1995.notes.sync.ReadOnlyVault
import me.parham1995.notes.sync.TextEdit
import me.parham1995.notes.sync.VaultFilter
import me.parham1995.notes.sync.WriteOutcome
import me.parham1995.notes.sync.gitBlobSha
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/** The shapes of edit the app can make. One each for the [VaultEdits]. */
enum class EditKind {
    /** Find a line and replace it -- how a task is ticked. */
    REPLACE_LINE,

    /** Add a line at the end of a section, creating the section if need be. */
    ADD_UNDER,

    /** Put a block at the end of the file, verbatim. */
    APPEND,

    /**
     * Move a task to another day. The anchor is the task as the index read
     * it, and the text is its recorded line and the date -- or the line alone,
     * which takes off a scheduled date an earlier move added, or the line and
     * [UNDATED], which takes off every date it is filed by (the board's No
     * Date).
     */
    RESCHEDULE,

    /**
     * Set a task's status, as the board moves it between columns. The anchor
     * is the task as the index read it, and the text is its recorded line,
     * the day it was asked on, and the status character last -- which can be
     * a space, so it is the one field not split on. A reason given with the
     * status follows the character after a `:`, and whom it waits for after
     * a [PART]; with neither, the old ones come off all the same.
     */
    SET_STATUS,

    /**
     * Set a task's `[reason:: …]` alone. The anchor is the task as the index
     * read it, and the text is its recorded line and the reason, empty to
     * take it off.
     */
    SET_REASON,

    /** Write a generated note whole. The text is the note; there is no anchor. */
    REPLACE_FILE,

    /** Make a new note, from a template. The text is the note; one already there is never written over. */
    CREATE_FILE,

    /** Sort a note's tasks done first, as the vault's `task-sorter` plugin does. No anchor, no text. */
    SORT_TASKS,

    /**
     * Sort the headings right under one by name, each with its section. The
     * anchor is the heading as the outline shows it, and the text is its level
     * and which of the headings of that level and text it is, from 0.
     */
    SORT_SECTIONS,

    /**
     * Change one property of the note's front matter, as the Properties form
     * does. The anchor is the front matter the form was read from, and the
     * text the [PropertyEdit], encoded: refused when the front matter is no
     * longer that one.
     */
    SET_PROPERTY,

    /**
     * Put a note back as it was at a commit of its history. The anchor is
     * the commit, for the record, and the text the note as it was then.
     */
    RESTORE,

    /**
     * Save a note from the editor. The anchor is the text the editor opened,
     * and the text the note as it was edited: written only while the file is
     * still the anchor.
     */
    EDIT,

    /**
     * Mark a concept of the Open Knowledge Format as verified. The anchor is
     * the actor, `human:<id>`, and the text the time, UTC to the second.
     */
    MARK_VERIFIED,

    /**
     * Set one of the app's settings in the vault's `.daftar.toml`. The anchor
     * is the key, and the text the value as the file writes it.
     */
    SET_SETTING,

    /**
     * Set a task's inline fields (`waiting`, `epic`, `reason`) by their keys.
     * The anchor is the task as the index read it, and the text its recorded
     * line, then each key and its value, a [PART] before each pair and a
     * [PAIR] between key and value; an empty value takes the field off.
     */
    SET_FIELDS,

    /**
     * Give a task an ID. The anchor is the task as the index read it, and the
     * text its recorded line and the ID.
     */
    ADD_ID,

    /**
     * Make a task wait on another's ID, or no longer. The anchor is the task
     * as the index read it, and the text its recorded line and the ID, and
     * [UNDATED] after them to take it away. An ID added has no space in it;
     * one taken away is as the `⛔` list wrote it and may have, so the text
     * after the line is read from its end.
     */
    SET_DEPENDENCY,

    /**
     * Both halves of a dependency between two tasks of one note, in one pass.
     * The anchor is the waiting task as the index read it, and the text its
     * recorded line, the blocker's recorded line, the blocker's ID to give
     * when it has none, and the blocker as the index read it, a [PART]
     * between each.
     */
    BLOCK,

    /**
     * Move an epic's card: its note's `status`. The anchor is the status the
     * card showed, and the text the new one, then the vault's epic statuses,
     * a [PART] before each.
     */
    SET_EPIC_STATUS,

    /**
     * Take back an edit made outside an editor (`redesign.md` in
     * daftar-linux's `docs/specs/`, section 13.5). The anchor is the
     * receipt's first line, then each line the edit wrote, a [PART] before
     * each; the text is the lines as they were, a [PART] before each. Written
     * only while those lines are still exactly there ([EditUndo.reverted]).
     */
    UNDO_LINES,

    /**
     * Put a time range at the start of a task's text, or take its time off
     * (`day-planning.md` §3.5, §3.7). The anchor is the task as the index
     * read it, and the text its recorded line, then the range after a space,
     * or nothing to take the time off.
     */
    SET_TIME,

    /**
     * Set the day that made a task late, and no other, or take its days off
     * (`guided-review.md` §2). The anchor is the task as the index read it,
     * and the text its recorded line and its late day as it was read, then
     * the new day, or nothing for none.
     */
    SET_LATE_DAY,

    /**
     * Give a task a priority. The anchor is the task as the index read it,
     * and the text its recorded line, then the priority after a space, or
     * nothing to take it off.
     */
    SET_PRIORITY,

    /**
     * Log a day of a tracker (`trackers.md` §2.2). The anchor is what the
     * settings said of the tracker when it was logged, a [PART] between each:
     * its kind, its name, its heading and its line; the text is the day and
     * the value.
     */
    LOG_TRACKER,

    /**
     * Put items on the shopping list (`shopping-list.md` §2). The anchor is
     * the section, empty for none, and a [PART] and [MOVE] after it when what
     * is under another heading is moved there; the text is the day and the
     * first item, then each further item after a [PART].
     */
    ADD_TO_BUY,

    /**
     * Move an item of the shopping list to another section. The anchor is the
     * item as the note reads it, and the text its line and the section, a
     * [PART] between them.
     */
    MOVE_TO_BUY,
    ;

    companion object {
        fun parse(raw: String?): EditKind? = entries.firstOrNull { it.name == raw }

        /** Between the parts of an edit's text that no value holds. */
        const val PART = '\u001e'

        /** Between a field's key and its value. */
        const val PAIR = '\u001f'

        /** A [RESCHEDULE] to no day at all. Not a date, so it cannot be read as one. */
        const val UNDATED = "-"

        /** An [ADD_TO_BUY] that moves what is to buy under another heading. */
        const val MOVE = "move"
    }
}

/** What came of a write, in the terms the UI has to report. */
sealed interface WriteResult {
    /** It is in the repository. */
    data object Pushed : WriteResult

    /**
     * It is on the device and in the queue. The next sync sends it, so this is
     * a success with a caveat rather than a failure.
     */
    data class Queued(
        val why: String,
    ) : WriteResult

    /** The file already said this. Nothing was written and nothing is wrong. */
    data object Unchanged : WriteResult

    /**
     * The app will not attempt it, and why. [readOnly] is the vault being a
     * read-only clone, the spec's `readOnly` failure: nothing was read and
     * nothing written, and no key or author would change the answer.
     * [changed] is the editor's save refused because the file is no longer
     * the text it opened.
     */
    data class Refused(
        val why: String,
        val readOnly: Boolean = false,
        /** The editor's save found the file changed since it was opened: its text is still in the editor. */
        val changed: Boolean = false,
    ) : WriteResult
}

/**
 * The one place the app writes to a vault.
 *
 * Three rules hold everything here together:
 *
 * An edit is never a patch. It is stored as an intent -- the line to find, the
 * line to write -- and re-applied to whatever the file says at the moment it
 * reaches the repository, so a change queued on a train lands in the current
 * file rather than reverting a morning of work at the desk.
 *
 * An edit is applied locally first and queued regardless, so writing works with
 * no signal. The queue is flushed at the start of the next sync, before
 * anything is pulled down, because a pull that overwrote a queued edit's file
 * would be indistinguishable from losing it.
 *
 * Nothing is offered unless the host says the credential can push. A read-only
 * deploy key and a `Contents: read-only` token both look exactly like a working
 * credential right up until the push, and finding out then means the person has
 * already typed the thing they wanted to keep.
 */
@Singleton
class VaultWriteRepository
    @Inject
    constructor(
        private val settings: SettingsStore,
        private val vaults: VaultDao,
        private val pending: PendingEditDao,
        private val blobs: BlobDao,
        private val files: VaultFileStore,
        private val indexer: VaultIndexer,
        private val transports: VaultTransports,
        private val log: SyncLog,
        private val gate: VaultGate,
        /** What each status means in a vault, so a status set is the vault's own. */
        private val statusRules: TaskStatusRules = TaskStatusRules.DEFAULT,
        /** Which vaults are read-only clones: nothing is written to one. */
        private val readOnly: ReadOnlyRules = ReadOnlyRules.NEVER,
        /** Each vault's `.daftar.toml`, for the author it names when the app has none. */
        private val vaultConfig: VaultConfigSource = VaultConfigSource.NONE,
        /** The receipts of the edits that can be taken back. */
        val undos: EditUndos = EditUndos(),
        /** The queued edits that are not in their files yet. */
        private val unwritten: UnwrittenEdits = UnwrittenEdits(),
    ) {
        /**
         * Keeps the queue's rows and [unwritten] in step, for moments at a
         * time: an edit seen in one and not yet in the other would be written
         * twice. Taken with the gate held or without it, and never the other
         * way round.
         */
        private val queueing = Mutex()

        /** How many edits have not reached the repository yet. */
        val queued: Flow<Int> = pending.count()

        /**
         * Whether the app may offer to write at all, per vault.
         *
         * Both halves have to hold: the credential can push, and an author has
         * been named. A commit attributed to nobody in particular is worse than
         * no commit, so the second is not a formality. And a vault that is a
         * read-only clone is never written, whatever its key may do.
         */
        val writable: Flow<Set<Long>> =
            combine(vaults.observe(), settings.own, readOnly.readOnly) { all, own, pullOnly ->
                all
                    .filter { it.canWrite && it.id !in pullOnly && authorFor(it.id, own).isUsable }
                    .mapTo(mutableSetOf()) { it.id }
            }

        /**
         * Who a commit in [vaultId] is by: the app's own author setting
         * first, then the `git.name` and `git.email` of that vault's
         * `.daftar.toml`, each of the two on its own (`vault-config.md` in
         * daftar-linux's `docs/specs/`, section 3). Unusable when neither
         * names one, and then nothing is written.
         */
        suspend fun authorFor(vaultId: Long): Author = authorFor(vaultId, settings.own.first())

        private suspend fun authorFor(
            vaultId: Long,
            own: VaultSettings,
        ): Author {
            if (own.write.hasAuthor) return own.write.author
            val file = vaultConfig.of(vaultId)
            val said = SettingsFromVault.resolved(file.text, decline = own.fromVault.decline, root = file.root)
            return own.write.authorWith(
                said.text(VaultOverlay.AUTHOR_NAME).orEmpty(),
                said.text(VaultOverlay.AUTHOR_EMAIL).orEmpty(),
            )
        }

        fun canWrite(vaultId: Long): Flow<Boolean> = writable.map { vaultId in it }

        /**
         * Ticks [task] and dates it today.
         *
         * The line is found by the line number the index recorded and then
         * checked against what the index made of it, because a note can grow a
         * paragraph above a task between one sync and the next. When the number
         * no longer points at the right line the whole file is searched for one
         * that reads the same, and only if that fails does the edit refuse.
         *
         * Queued as a status set to done ([VaultEdits.setStatus]) on that line,
         * never as a search for its text: two tasks can read the same -- "- [ ]
         * follow up" under two headings -- and a tick matched by text alone
         * landed on the first of them. A repeat becomes two lines, the next
         * occurrence and the one just finished; a rule the app does not work
         * out is finished with no next one, as `jalali-recurrence.md` in
         * daftar-linux's `docs/specs/` has it.
         */
        suspend fun completeTask(task: TaskRow): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val text =
                current(vault.id, task.notePath)
                    ?: return WriteResult.Refused("${task.notePath} is not on the device")
            val statuses = statusRules.forVault(vault.id)
            val lines = text.lines()
            val day = today()
            val at =
                TaskLine.locateForStatus(lines, task.line, task.text, DONE, day, statuses)
                    ?: return WriteResult.Refused(
                        "that task is not in ${task.notePath} any more - refresh and try again",
                    )
            if (!TaskLine.isOpen(lines[at], statuses)) return WriteResult.Unchanged
            val ticked = TaskLine.withStatus(lines[at], DONE, day, statuses)
            val scheduled = if ((ticked?.size ?: 0) > 1) " and schedule the next" else ""
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_STATUS,
                anchor = task.text,
                replacement = "$at $day $DONE",
                summary = "docs(tasks): complete \"${task.text.take(SUBJECT)}\"$scheduled",
                what = EditUndo.What.Tick,
            )
        }

        /**
         * Moves [task] to [date]: the date it is filed under (due, else
         * scheduled) lands on [date] and its other dates keep their distance
         * from it, or a scheduled date is added when it has neither -- see
         * [TaskLine.reschedule]. [date] null takes off a scheduled date, which
         * is only ever asked for as an undo.
         *
         * Found the way a tick finds it, and queued the same way. What is
         * stored is the task and the date rather than the line to write, so a
         * move queued offline still lands on the task if the line around it
         * changed at the desk in the meantime. [what] is what the snackbar
         * says it was: a postpone, or a card dropped on a day of the board.
         */
        suspend fun rescheduleTask(
            task: TaskRow,
            date: String?,
            undated: Boolean = false,
            what: EditUndo.What = EditUndo.What.Postpone,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val text =
                files.readText(vault.id, task.notePath)
                    ?: return WriteResult.Refused("${task.notePath} is not on the device")
            val at =
                TaskLine.locate(text.lines(), task.line, task.text)
                    ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.RESCHEDULE,
                anchor = task.text,
                replacement = listOfNotNull("$at", date ?: EditKind.UNDATED.takeIf { undated }).joinToString(" "),
                summary =
                    if (date == null) {
                        "docs(tasks): ${if (undated) "undate" else "unschedule"} \"${task.text.take(SUBJECT)}\""
                    } else {
                        "docs(tasks): move \"${task.text.take(SUBJECT)}\" to $date"
                    },
                what = what,
            )
        }

        /**
         * Sets [task]'s status to [status] -- any the vault's Tasks plugin
         * knows, or ` `, `/`, `x`, `-` -- as the board does to a card moved to
         * another column and the status menu does. To done from open is the
         * tick [completeTask] makes, a repeat's next occurrence and all; the
         * rule is [VaultEdits.setStatus]. The old reason and whom it waited
         * for come off, and [reason] and [waiting] go on when they are given
         * -- what a cancel and a status on hold ask for.
         *
         * Found the way a tick finds it and queued the same way, as the task
         * and the status rather than the line to write, so a move made
         * offline still lands on the task after the note changed around it.
         * A closed task that is opened again is known by the day it was
         * closed, too, since a shopping list keeps older copies of an item:
         * [closed] is that day as the person saw it, else its line says it.
         */
        suspend fun setTaskStatus(
            task: TaskRow,
            status: Char,
            reason: String? = null,
            waiting: String? = null,
            closed: String? = null,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val text =
                current(vault.id, task.notePath)
                    ?: return WriteResult.Refused("${task.notePath} is not on the device")
            val statuses = statusRules.forVault(vault.id)
            val lines = text.lines()
            val opens = !statuses.of(status).type.isClosed
            val seen =
                closed ?: lines
                    .getOrNull(task.line)
                    ?.takeIf { TaskLine.indexedText(it) == task.text }
                    ?.let(TaskLine::closedOn)
            val asked = seen.takeIf { opens } ?: today()
            val at =
                TaskLine.locateForStatus(lines, task.line, task.text, status, asked, statuses)
                    ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            // What the queue looks for later is the task found here.
            val day = TaskLine.closedOn(lines[at])?.takeIf { opens && DAY.matches(it) } ?: today()
            val verb =
                when (statuses.of(status).type) {
                    StatusType.DONE -> "complete"
                    StatusType.CANCELLED -> "cancel"
                    StatusType.IN_PROGRESS -> "start"
                    StatusType.ON_HOLD -> "hold"
                    StatusType.NON_TASK -> "set aside"
                    StatusType.TODO -> "reopen"
                }
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_STATUS,
                anchor = task.text,
                replacement =
                    "$at $day $status" +
                        reason?.let { ":" + said(it) }.orEmpty() +
                        waiting?.let { EditKind.PART + said(it) }.orEmpty(),
                summary = "docs(tasks): $verb \"${task.text.take(SUBJECT)}\"",
                what = EditUndo.What.Status,
            )
        }

        /**
         * Sets [task]'s `[reason:: …]` to [reason], or takes it off when that
         * is blank; its status and dates stay ([VaultEdits.setReason]).
         */
        suspend fun setTaskReason(
            task: TaskRow,
            reason: String,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val text =
                files.readText(vault.id, task.notePath)
                    ?: return WriteResult.Refused("${task.notePath} is not on the device")
            val at =
                TaskLine.locate(text.lines(), task.line, task.text)
                    ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            val clean = InlineFields.clean(reason).orEmpty()
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_REASON,
                anchor = task.text,
                replacement = "$at $clean",
                summary =
                    if (clean.isEmpty()) {
                        "docs(tasks): drop the reason of \"${task.text.take(SUBJECT)}\""
                    } else {
                        "docs(tasks): give a reason for \"${task.text.take(SUBJECT)}\""
                    },
            )
        }

        /**
         * Sets [task]'s inline fields by their keys ([InlineFields]:
         * `waiting`, `epic`, `reason`), each taken off when blank; its status
         * and dates stay ([VaultEdits.setFields]).
         */
        suspend fun setTaskFields(
            task: TaskRow,
            fields: Map<String, String?>,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val at = located(vault, task) ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            val pairs =
                fields.entries.joinToString(
                    "",
                ) { (key, value) -> "${EditKind.PART}$key${EditKind.PAIR}${said(value)}" }
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_FIELDS,
                anchor = task.text,
                replacement = "$at$pairs",
                summary = "docs(tasks): set ${fields.keys.joinToString(" and ")} of \"${task.text.take(SUBJECT)}\"",
                what = EditUndo.What.Form,
            )
        }

        /**
         * Writes [range] (`14:00-15:00`) at the start of the text of the task
         * at [task], over a time it had, or takes its time off when [range] is
         * null; its status, dates and fields stay ([VaultEdits.setTime]). A
         * line whose text changed since it was read is refused, so a plan made
         * from a list that is no longer the note's is not written.
         */
        suspend fun setTaskTime(
            task: TaskAt,
            range: String?,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val text = files.readText(vault.id, task.notePath)
            val at =
                text?.let { TaskLine.locate(it.lines(), task.line, task.text, statusRules.forVault(vault.id)) }
                    ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_TIME,
                anchor = task.text,
                replacement = "$at" + range?.let { " $it" }.orEmpty(),
                summary =
                    if (range == null) {
                        "docs(tasks): clear the time of \"${task.text.take(SUBJECT)}\""
                    } else {
                        "docs(tasks): plan \"${task.text.take(SUBJECT)}\" at $range"
                    },
                what = if (range == null) EditUndo.What.ClearTime else EditUndo.What.Plan,
            )
        }

        /** Clear Time on [task] (`day-planning.md` §3.7): [setTaskTime] with no range. */
        suspend fun clearTaskTime(task: TaskRow): WriteResult =
            setTaskTime(TaskAt(task.vaultId, task.notePath, task.line, task.text), null)

        /**
         * Sets the day that made [task] late, [from] as it was read, to
         * [date] and changes no other, or with [date] null takes its days
         * off: the guided review's answers ([VaultEdits.setLateDay]).
         */
        suspend fun setLateDay(
            task: TaskAt,
            from: String,
            date: String?,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_LATE_DAY,
                anchor = task.text,
                replacement = listOfNotNull("${task.line}", from, date).joinToString(" "),
                summary =
                    if (date == null) {
                        "docs(tasks): undate \"${task.text.take(SUBJECT)}\""
                    } else {
                        "docs(tasks): move \"${task.text.take(SUBJECT)}\" to $date"
                    },
                what = EditUndo.What.Move(date),
            )
        }

        /** Gives the task at [task] the [priority], or none ([VaultEdits.setPriority]): the star of the week ahead. */
        suspend fun setPriority(
            task: TaskAt,
            priority: String?,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_PRIORITY,
                anchor = task.text,
                replacement = "${task.line}" + priority?.let { " $it" }.orEmpty(),
                summary = "docs(tasks): set the priority of \"${task.text.take(SUBJECT)}\"",
                what = EditUndo.What.Form,
            )
        }

        /**
         * Logs [value] on [day] in the note of [tracker] in [vaultId]
         * ([Tracker.logged]). The queue keeps the tracker as the settings
         * have it now, so a log made with no signal is written as it was
         * meant.
         */
        suspend fun logTracker(
            vaultId: Long,
            tracker: Tracker,
            day: LocalDate,
            value: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            return apply(
                vault = vault,
                path = tracker.note,
                kind = EditKind.LOG_TRACKER,
                anchor =
                    listOf(tracker.kind.name, tracker.name, tracker.heading.orEmpty(), tracker.line)
                        .joinToString(EditKind.PART.toString()),
                replacement = "$day $value",
                summary = "docs: log ${tracker.name.take(SUBJECT)} for $day",
                what = EditUndo.What.Logged(tracker.name),
            )
        }

        /** [addToBuy] for one item, where the note has it by itself: no section chosen. */
        suspend fun addToBuy(
            vaultId: Long,
            path: String,
            item: String,
        ): WriteResult = addToBuy(vaultId, path, listOf(item))

        /**
         * Puts [items] on the shopping list at [path] in [vaultId] in one
         * write ([VaultEdits.addToBuy]), in [section] when one is chosen,
         * making the note when it is not there; with [move] those to buy under
         * another heading are brought to it. [WriteResult.Unchanged] when that
         * leaves nothing to write.
         */
        suspend fun addToBuy(
            vaultId: Long,
            path: String,
            items: List<String>,
            section: String? = null,
            move: Boolean = false,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val wanted = items.map(::oneLine).filter { it.isNotEmpty() }
            if (wanted.isEmpty()) return WriteResult.Unchanged
            val shop = section?.let(::oneLine)?.ifEmpty { null }
            // What is written, which the commit and the snackbar count: the rest is there already.
            val look =
                ShoppingList.look(current(vault.id, path).orEmpty(), wanted, shop, statusRules.forVault(vault.id))
            val moved = if (move) look.elsewhere.map { it.first } else emptyList()
            val written = (look.new + moved).ifEmpty { wanted }
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.ADD_TO_BUY,
                anchor = shop.orEmpty() + if (move) "${EditKind.PART}${EditKind.MOVE}" else "",
                replacement = "${today()} " + wanted.joinToString(EditKind.PART.toString()),
                summary =
                    if (written.size == 1) {
                        "docs(shopping): add \"${written.first().take(SUBJECT)}\""
                    } else {
                        "docs(shopping): add ${written.size} items"
                    },
                what =
                    EditUndo.What.ToBuy(
                        note = path.substringAfterLast('/').removeSuffix(".md"),
                        items = written.size,
                        first = written.first(),
                        section = shop,
                    ),
            )
        }

        /**
         * Moves [item] of the shopping list at [path] in [vaultId] to
         * [section] ([VaultEdits.moveToBuy]). Refused when it is not to buy
         * there any more, also while a push has the vault, rather than queued
         * to fail later; [WriteResult.Unchanged] when it is in that section.
         */
        suspend fun moveToBuy(
            vaultId: Long,
            path: String,
            item: ParsedTask,
            section: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val shop = oneLine(section)
            val move = VaultEdits.moveToBuy(item.line, item.text, shop, path, statusRules.forVault(vault.id))
            val moved =
                try {
                    move(current(vault.id, path))
                } catch (gone: TaskNotFound) {
                    return WriteResult.Refused(gone.message.orEmpty())
                } catch (refused: OpenCodeBlock) {
                    return WriteResult.Refused(refused.message.orEmpty())
                }
            if (moved == null) return WriteResult.Unchanged
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.MOVE_TO_BUY,
                anchor = item.text,
                replacement = "${item.line}${EditKind.PART}$shop",
                summary = "docs(shopping): move \"${item.text.take(SUBJECT)}\" to ${shop.take(SUBJECT)}",
                what = EditUndo.What.MovedToBuy(item.text, shop),
            )
        }

        /** [text] on one line, single spaces, and with none of the queue's separators. */
        private fun oneLine(text: String): String =
            text
                .filterNot { it == EditKind.PART || it == EditKind.PAIR }
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .joinToString(" ")

        /** Gives [task] the ID [id] (`work-items.md`, section 3.2); one it has already stays. */
        suspend fun addTaskId(
            task: TaskRow,
            id: String,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val at = located(vault, task) ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.ADD_ID,
                anchor = task.text,
                replacement = "$at $id",
                summary = "docs(tasks): give \"${task.text.take(SUBJECT)}\" the ID $id",
            )
        }

        /**
         * Makes [task] wait on [blocker] (`work-items.md`, section 3.3). The
         * blocker gets [newId] when it has no ID, in the same write when both
         * are in one note, else in a write before [task]'s; a task cannot
         * wait on itself. The ID [task] waits on is the one the blocker's
         * line says on disk, not the one the index read: an ID written at
         * the desk since is the blocker's, and nothing waits on an ID no task
         * has.
         */
        suspend fun blockTask(
            task: TaskRow,
            blocker: TaskRow,
            newId: String,
        ): WriteResult {
            if (task.vaultId !=
                blocker.vaultId
            ) {
                return WriteResult.Refused("a task can wait only on a task of its own vault")
            }
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            if (task.id == blocker.id) return WriteResult.Refused(SelfBlock().message.orEmpty())
            val at = located(vault, task) ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            val holder =
                located(vault, blocker) ?: return WriteResult.Refused(TaskNotFound(blocker.text).message.orEmpty())
            val summary = "docs(tasks): \"${task.text.take(SUBJECT)}\" waits on \"${blocker.text.take(SUBJECT)}\""
            if (task.notePath == blocker.notePath) {
                return apply(
                    vault = vault,
                    path = task.notePath,
                    kind = EditKind.BLOCK,
                    anchor = task.text,
                    replacement = listOf("$at", "$holder", newId, blocker.text).joinToString(EditKind.PART.toString()),
                    summary = summary,
                )
            }
            val written = writtenId(vault, blocker, holder)
            val id =
                when {
                    written == null -> {
                        val given = addTaskId(blocker, newId)
                        if (given is WriteResult.Refused) return given
                        // The write is the file's now, kept here even when queued.
                        writtenId(vault, blocker)?.takeIf(TaskIds::isId) ?: newId
                    }
                    TaskIds.isId(written) -> written
                    else -> return WriteResult.Refused(IdTaken(written).message.orEmpty())
                }
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_DEPENDENCY,
                anchor = task.text,
                replacement = "$at $id",
                summary = summary,
            )
        }

        /** [task] no longer waits on the task with the ID [id]; the blocker keeps its ID. */
        suspend fun unblockTask(
            task: TaskRow,
            id: String,
        ): WriteResult {
            val vault = writableVault(task.vaultId) ?: return refusal(task.vaultId)
            val at = located(vault, task) ?: return WriteResult.Refused(TaskNotFound(task.text).message.orEmpty())
            return apply(
                vault = vault,
                path = task.notePath,
                kind = EditKind.SET_DEPENDENCY,
                anchor = task.text,
                replacement = "$at $id ${EditKind.UNDATED}",
                summary = "docs(tasks): \"${task.text.take(SUBJECT)}\" no longer waits on $id",
            )
        }

        /**
         * Moves the epic at [path] in [vaultId] from [from] to [to]: its
         * `status` line, as the properties form writes it, refused when the
         * status on disk is no longer [from] ([VaultEdits.setEpicStatus]).
         * [statuses] are the vault's epic statuses, which read it.
         */
        suspend fun setEpicStatus(
            vaultId: Long,
            path: String,
            from: String,
            to: String,
            statuses: List<String>,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.SET_EPIC_STATUS,
                anchor = from,
                replacement = (listOf(to) + statuses).joinToString(EditKind.PART.toString()),
                summary = "docs: move ${name.take(SUBJECT)} to $to",
                what = EditUndo.What.EpicMove(name, to),
            )
        }

        /** The file at [path] as the person sees it: with the edits that are queued and not written yet. */
        private suspend fun current(
            vaultId: Long,
            path: String,
        ): String? = queueing.withLock { unwritten.over(vaultId, path, files.readText(vaultId, path)) }

        /** The line [task] is on in its note now, found as a tick finds it; null when it is not there. */
        private suspend fun located(
            vault: VaultEntity,
            task: TaskRow,
        ): Int? {
            val text = files.readText(vault.id, task.notePath) ?: return null
            return TaskLine.locate(text.lines(), task.line, task.text, statusRules.forVault(vault.id))
        }

        /**
         * What follows the `🆔` of [task]'s line on disk, an ID or not; null
         * when it has none or is not there. [at] is its line when known.
         */
        private suspend fun writtenId(
            vault: VaultEntity,
            task: TaskRow,
            at: Int? = null,
        ): String? {
            val lines = files.readText(vault.id, task.notePath)?.lines() ?: return null
            val line = at ?: TaskLine.locate(lines, task.line, task.text, statusRules.forVault(vault.id)) ?: return null
            return lines.getOrNull(line)?.let(TaskLine::idField)
        }

        /** A value as an edit's text holds it: cleaned as a field is, and with none of the queue's separators. */
        private fun said(value: String?): String =
            InlineFields.clean(value).orEmpty().filterNot { it == EditKind.PART || it == EditKind.PAIR }

        /**
         * Adds a task under [section] in [path], with this vault's own default
         * dates -- created on [created] (today unless the person picked
         * another day; null for none), scheduled three days out -- and the
         * due day, priority and repeat rule the one-line form read.
         */
        suspend fun addTask(
            vaultId: Long,
            path: String,
            section: String,
            text: String,
            created: String? = today(),
            scheduled: String? = today(WriteSettings.DEFAULT_SCHEDULED_DAYS.toLong()),
            due: String? = null,
            priority: String? = null,
            recurring: String? = null,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val line =
                TaskLine.written(
                    TaskFields(
                        text = text,
                        priority = priority,
                        recurring = recurring,
                        created = created,
                        scheduled = scheduled,
                        due = due,
                    ),
                ) ?: return WriteResult.Unchanged
            // The commit names the task by its words, not its dates.
            val body =
                text
                    .lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")

            return apply(
                vault = vault,
                path = path,
                kind = EditKind.ADD_UNDER,
                anchor = section,
                replacement = line,
                summary = "docs(tasks): add \"${body.take(SUBJECT)}\"",
                what = EditUndo.What.Added(path.substringAfterLast('/').removeSuffix(".md")),
            )
        }

        /**
         * Puts [text] in the scratchpad, under today's date.
         *
         * Dated because a scratchpad that is one unbroken list stops being
         * readable within a week, and timestamped because two captures of the
         * same words on the same day are two captures, not one written twice.
         */
        suspend fun capture(text: String): WriteResult {
            val current = settings.current()
            val vaultId = current.write.scratchpadVaultId.takeIf { it != 0L } ?: activeVaultId(current)
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val body = text.trim()
            if (body.isEmpty()) return WriteResult.Unchanged

            val at = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }
            val multiline = body.contains('\n')
            val block = if (multiline) "$at\n\n$body" else "- $at $body"

            return apply(
                vault = vault,
                path = current.write.scratchpadPath,
                kind = if (multiline) EditKind.APPEND else EditKind.ADD_UNDER,
                anchor = if (multiline) "" else today(),
                replacement = block,
                summary = "docs(scratchpad): capture a note",
            )
        }

        /**
         * Writes a note the app generates, such as a calendar week, whole.
         *
         * Queued and sent the way every edit is. A newer copy of the same note
         * makes any older one still in the queue pointless, so that one is
         * dropped first; sending both would be two commits for one change.
         * [WriteResult.Unchanged] when the note already reads [text].
         */
        suspend fun writeGenerated(
            vaultId: Long,
            path: String,
            text: String,
            summary: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            pending.deleteFor(vault.id, path, EditKind.REPLACE_FILE.name)
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.REPLACE_FILE,
                anchor = "",
                replacement = text,
                summary = summary,
            )
        }

        /**
         * Makes a new note at [path] in [vaultId] that reads [text] -- a note
         * from a template. Refused, not written over, when a note is there.
         */
        suspend fun createNote(
            vaultId: Long,
            path: String,
            text: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.CREATE_FILE,
                anchor = "",
                replacement = text,
                summary = "docs: add ${name.take(SUBJECT)}",
            )
        }

        /**
         * Sorts the tasks of [path] in [vaultId] done first and open last, as
         * the vault's `task-sorter` plugin does ([VaultEdits.sortTasks]).
         * [WriteResult.Unchanged] when they are in that order already.
         */
        suspend fun sortTasks(
            vaultId: Long,
            path: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.SORT_TASKS,
                anchor = "",
                replacement = "",
                summary = "docs(tasks): sort ${name.take(SUBJECT)}",
                what = EditUndo.What.Sorted(name),
            )
        }

        /**
         * Sorts the headings right under one of [path] in [vaultId] by name,
         * each with its section ([VaultEdits.sortSections]): the [occurrence]-th
         * heading of [level] that reads [text] in the outline.
         * [WriteResult.Unchanged] when they are in that order already.
         */
        suspend fun sortSections(
            vaultId: Long,
            path: String,
            level: Int,
            text: String,
            occurrence: Int,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.SORT_SECTIONS,
                anchor = text,
                replacement = "$level $occurrence",
                summary = "docs: sort the sections of ${name.take(SUBJECT)}",
            )
        }

        /**
         * Makes [edit] to the front matter of [path] in [vaultId], as the
         * Properties form asks: only while the front matter is still
         * [frontMatter], the one the form was read from, and refused with
         * the reason otherwise ([VaultEdits.setProperty]).
         */
        suspend fun setProperty(
            vaultId: Long,
            path: String,
            frontMatter: String,
            edit: PropertyEdit,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            val what =
                when (edit) {
                    is PropertyEdit.Set -> "set ${edit.key} in"
                    is PropertyEdit.Add -> "add ${edit.key} to"
                    is PropertyEdit.Remove -> "remove ${edit.key} from"
                    is PropertyEdit.Rename -> "rename ${edit.key} in"
                }
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.SET_PROPERTY,
                anchor = frontMatter,
                replacement = edit.encode(),
                summary = "docs: $what ${name.take(SUBJECT)}".take(SUBJECT * 2),
            )
        }

        /**
         * Puts [path] in [vaultId] back to [text], as it was at [commit] --
         * an ordinary write, so the commit it makes keeps what it replaced.
         */
        suspend fun restore(
            vaultId: Long,
            path: String,
            commit: String,
            text: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.RESTORE,
                anchor = commit,
                replacement = text,
                summary = "docs: restore ${name.take(SUBJECT)} as of ${commit.take(SHORT_SHA)}",
            )
        }

        /**
         * Saves [path] in [vaultId] from the editor: it reads [text], when
         * the file is still [opened], the text the editor opened
         * ([VaultEdits.edit]). One edit, so one commit, as a tick is. When
         * the file is something else by now, nothing is written and the
         * refusal says [WriteResult.Refused.changed].
         */
        suspend fun edit(
            vaultId: Long,
            path: String,
            opened: String,
            text: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.EDIT,
                anchor = opened,
                replacement = text,
                summary = "docs: edit ${name.take(SUBJECT)}",
            )
        }

        /**
         * Marks the concept at [path] in [vaultId] as verified, now, by this
         * phone's actor ([verifier]): one `{ by, at }` in `verified`, in place
         * of that actor's earlier one, and every other line as it was
         * ([Okf.markVerified]). Refused on a note that is not a concept, with
         * no actor to name, and in a read-only vault as every write is.
         */
        suspend fun markVerified(
            vaultId: Long,
            path: String,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            val actor =
                verifier(vaultId)
                    ?: return WriteResult.Refused("Set who verifies, or an author's email, in Settings > Writing.")
            val name = path.substringAfterLast('/').removeSuffix(".md")
            return apply(
                vault = vault,
                path = path,
                kind = EditKind.MARK_VERIFIED,
                anchor = actor,
                replacement = Okf.stamp(Instant.now()),
                summary = "docs: mark ${name.take(SUBJECT)} as verified",
            )
        }

        /**
         * Writes one of the app's settings to the `.daftar.toml` of [vaultId]:
         * [key]'s line and no other ([DaftarToml.set]), through the same
         * queue and the same re-reading as every edit, so a change made with
         * no signal is kept and lands on the file as it is then
         * (`vault-config.md` in daftar-linux's `docs/specs/`, section 5).
         */
        suspend fun setSetting(
            vaultId: Long,
            key: String,
            value: TomlValue,
        ): WriteResult {
            val vault = writableVault(vaultId) ?: return refusal(vaultId)
            // A newer value of the same key makes one still in the queue pointless.
            pending.deleteForAnchor(vault.id, VaultFilter.DAFTAR, EditKind.SET_SETTING.name, key)
            return apply(
                vault = vault,
                path = VaultFilter.DAFTAR,
                kind = EditKind.SET_SETTING,
                anchor = key,
                replacement = DaftarToml.written(value),
                summary = "chore(settings): set $key",
            )
        }

        /**
         * Who Mark as Verified names in [vaultId], `human:<id>`: the actor in
         * the app's settings, else the local part of the author's email in
         * the app's settings, else null, and then the command is off and
         * says to set one. Nothing in the vault's `.daftar.toml` names it.
         */
        @Suppress("UNUSED_PARAMETER")
        suspend fun verifier(vaultId: Long): String? {
            val own = settings.own.first()
            val id =
                own.write.okfActor.trim().ifEmpty {
                    // The app's own author, not the vault's: who verifies is this phone's to say.
                    own.write.authorEmail
                        .substringBefore('@', "")
                        .trim()
                }
            return id.takeIf { it.isNotEmpty() }?.let { "human:$it" }
        }

        /**
         * Sends everything queued, oldest first.
         *
         * Called at the start of a sync rather than at the end: the pull that
         * follows resets an SSH vault's working tree, and an edit still sitting
         * in the queue when that happens loses its local copy. It keeps its
         * place in the queue -- the intent is what is stored -- but the note
         * would visibly revert in front of whoever wrote it.
         *
         * Returns how many were sent.
         */
        suspend fun flush(): Int = gate.withVault { drain(automatic = false) }

        /**
         * Takes back the newest edit made outside an editor in [vaultId]
         * (`redesign.md`, section 13): its lines go back to the bytes they
         * were, only while the lines it wrote are still exactly there. An
         * edit still in the queue is taken out of it and the file written
         * back on the device, so nothing is sent; one that was sent is
         * undone by an edit of its own ([EditKind.UNDO_LINES]), which makes
         * its own commit. Null when there is nothing to take back.
         */
        suspend fun undo(vaultId: Long): UndoOutcome? {
            val entry = undos.pop(vaultId) ?: return null
            val receipt = entry.receipt
            val note = receipt.path.substringAfterLast('/').removeSuffix(".md")
            val vault = writableVault(vaultId) ?: return UndoOutcome(describe(refusal(vaultId)), failed = true)
            val text =
                files.readText(vault.id, receipt.path) ?: run {
                    undos.dropNote(vaultId, receipt.path)
                    return UndoOutcome("$note is not there any more; nothing was undone.", failed = true)
                }
            try {
                EditUndo.reverted(text, receipt)
            } catch (moved: TextMoved) {
                undos.dropNote(vaultId, receipt.path)
                return UndoOutcome("$note changed since; nothing was undone.", failed = true)
            }
            // Still in the queue and the last queued edit of its note: taken
            // out, and nothing is sent. An edit queued after it on the same
            // note (an editor's save, another tick) was made on top of it, so
            // the Undo then goes into the queue behind them instead.
            val taken =
                gate.tryWithVault {
                    val queued = pending.byId(entry.pendingId) ?: return@tryWithVault false
                    val later =
                        pending.all().any {
                            it.id > queued.id &&
                                it.vaultId == vault.id &&
                                it.path == receipt.path
                        }
                    if (later) return@tryWithVault false
                    // Read again under the gate: a write may have landed since the check above.
                    val now = files.readText(vault.id, receipt.path) ?: return@tryWithVault false
                    val back = runCatching { EditUndo.reverted(now, receipt) }.getOrNull() ?: return@tryWithVault false
                    pending.delete(queued.id)
                    store(vault.id, receipt.path, back)
                    true
                }
            if (taken == true) return UndoOutcome("Undid ${receipt.action}", failed = false)
            val words = receipt.said.substringAfter(": ", "")
            val result =
                apply(
                    vault = vault,
                    path = receipt.path,
                    kind = EditKind.UNDO_LINES,
                    anchor = receipt.line.toString() + receipt.after.joinToString("") { EditKind.PART + it },
                    replacement = receipt.before.joinToString("") { EditKind.PART + it },
                    summary =
                        if (receipt.action == "Move Epic") {
                            "docs: undo move of ${note.take(SUBJECT)}"
                        } else {
                            "docs(tasks): undo \"${words.ifEmpty { note }.take(SUBJECT)}\""
                        },
                )
            return when (result) {
                WriteResult.Pushed, is WriteResult.Queued, WriteResult.Unchanged ->
                    UndoOutcome("Undid ${receipt.action}", failed = false)
                is WriteResult.Refused -> UndoOutcome(result.why, failed = true)
            }
        }

        private fun describe(result: WriteResult): String = (result as? WriteResult.Refused)?.why.orEmpty()

        /**
         * The unlocked form, for a caller that already holds the gate.
         *
         * A sync flushes the queue before it pulls, and it does that inside its
         * own lock -- taking the gate again here would deadlock on a mutex that
         * is not reentrant.
         *
         * [automatic] is what tells a scheduled attempt from a person pressing
         * the button: a scheduled one gives up on an edit that has failed
         * [MAX_ATTEMPTS] times, so a change that can never land stops being
         * retried every six hours for ever. A person asking for it always gets
         * one more try. So does an edit with a later one of its file behind
         * it, which cannot go up before it does ([sendInOrder]).
         */
        internal suspend fun drain(automatic: Boolean = true): Int {
            val queue = pending.all()
            // Every edit read above is in its file before it is sent, as any other is.
            settle()
            if (queue.isEmpty()) return 0
            log.info("${queue.size} edit(s) waiting to go up")
            // Those given up on are left out without a word: the journal is
            // read to find out what went wrong, and a line repeated hourly
            // buries whatever else is in it.
            val alive = queue.filter { !automatic || it.attempts < MAX_ATTEMPTS }.mapTo(HashSet()) { it.file }
            return try {
                sendInOrder(queue.filter { it.file in alive }).size
            } finally {
                // And what was queued while those were on their way, also when the sync was stopped.
                settle()
            }
        }

        /**
         * Sends [edits], oldest first, and says which left the queue.
         *
         * The edits of one file go up in the order they were made, since each
         * was made on top of those before it: a tick taken back finds nothing
         * to take back in a repository that has not had the tick. So one that
         * cannot go up now holds the later ones of its file, and one that no
         * longer fits its file holds none.
         */
        private suspend fun sendInOrder(edits: List<PendingEditEntity>): Set<Long> {
            val sent = mutableSetOf<Long>()
            val held = mutableSetOf<Pair<Long, String>>()
            edits.forEach { edit ->
                val vault = vaults.byId(edit.vaultId)
                if (vault == null) {
                    // Its repository was removed; there is nowhere to send it.
                    pending.delete(edit.id)
                    return@forEach
                }
                // A read-only vault sends nothing. What was queued before it
                // was made read-only stays as it is, uncounted, for the day
                // it is not.
                if (readOnly.isReadOnly(vault.id)) return@forEach
                if (edit.file in held) {
                    note(edit, "waits for an earlier edit of ${edit.path}")
                    return@forEach
                }
                when (send(edit, vault)) {
                    Sent.GONE -> sent += edit.id
                    Sent.HELD -> held += edit.file
                    Sent.UNFIT -> Unit
                }
            }
            return sent
        }

        private val PendingEditEntity.file get() = vaultId to path

        /** Throws the queue away, for when an edit can never land. */
        suspend fun discard(id: Long) {
            pending.delete(id)
            unwritten.remove(id)
        }

        fun queue(): Flow<List<PendingEditEntity>> = pending.observe()

        /**
         * Writes locally, queues, and tries to send -- in that order.
         *
         * Locally first so the app tells the truth about what it was asked to
         * do even with no signal, and queued before the attempt so a crash
         * between the two leaves an edit to retry rather than one that
         * silently never happened. What is still queued of the same file goes
         * up before it ([sendInOrder]).
         */
        private suspend fun apply(
            vault: VaultEntity,
            path: String,
            kind: EditKind,
            anchor: String,
            replacement: String,
            summary: String,
            /** What the edit is, when it can be taken back: its receipt goes on [undos]. */
            what: EditUndo.What? = null,
        ): WriteResult {
            val edit =
                PendingEditEntity(
                    vaultId = vault.id,
                    path = path,
                    kind = kind.name,
                    anchor = anchor,
                    text = replacement,
                    summary = summary,
                    createdAt = System.currentTimeMillis(),
                )
            // Every write funnels through here, so this is the one place that
            // has to wait for a refresh to finish with the files -- except it
            // does not wait. A sync of this vault is minutes; the edit goes in
            // the queue rather than freezing whoever typed it.
            // The one place the app writes: a read-only vault is refused here,
            // before the file is read, whatever asked.
            if (readOnly.isReadOnly(vault.id)) return readOnlyRefusal()
            // Said now rather than by the push, which refuses it too.
            if (files.isLinked(vault.id, path)) {
                return WriteResult.Refused("$path is a link in the repository; open the note it points to")
            }
            val statuses = statusRules.forVault(vault.id)
            return try {
                gate.tryWithVault {
                    settle()
                    try {
                        write(edit, vault, statuses, what)
                    } finally {
                        // What was queued while this had the vault, also when whoever asked for it is gone.
                        settle()
                    }
                } ?: queueWhileBusy(edit, statuses)
            } finally {
                // One queued after the last look at them, just before the gate was let go.
                settleIfFree()
            }
        }

        /** [apply] with the gate held. */
        private suspend fun write(
            edit: PendingEditEntity,
            vault: VaultEntity,
            statuses: TaskStatuses,
            what: EditUndo.What?,
        ): WriteResult {
            val transform = transformFor(edit, statuses)
            val before = files.readText(vault.id, edit.path)
            val after =
                try {
                    transform(before)
                } catch (gone: TaskNotFound) {
                    // Said now, while the person is looking, rather than
                    // queued to fail five times out of sight.
                    return WriteResult.Refused(gone.message.orEmpty())
                } catch (taken: NoteExists) {
                    return WriteResult.Refused(taken.message.orEmpty())
                } catch (changed: NoteChanged) {
                    return WriteResult.Refused(changed.message.orEmpty(), changed = true)
                } catch (refused: PropertyFailure) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (refused: OkfFailure) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (refused: IdTaken) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (refused: SelfBlock) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (refused: RepeatNeedsDay) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (refused: TrackerFailure) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (refused: OpenCodeBlock) {
                    return WriteResult.Refused(refused.message.orEmpty())
                } catch (moved: TextMoved) {
                    undos.dropNote(vault.id, edit.path)
                    return WriteResult.Refused(moved.message.orEmpty())
                } ?: return WriteResult.Unchanged

            // Not to be stopped between the queue and the file.
            val id =
                withContext(NonCancellable) {
                    val row = pending.insert(edit)
                    store(vault.id, edit.path, after)
                    row
                }
            what
                ?.let { EditUndo.receipt(edit.path, before.orEmpty(), after, it, statuses) }
                ?.let { undos.push(UndoEntry(vault.id, it, id)) }

            val upToIt = pending.all().filter { it.file == edit.file && it.id <= id }
            if (id !in sendInOrder(upToIt)) return WriteResult.Queued("it will go up with the next sync")
            // Anything that queued while this held the gate goes now, which
            // is what makes two quick taps behave like two writes rather
            // than one write and one thing waiting for a refresh.
            runCatchingUnlessCancelled { drain() }
            return WriteResult.Pushed
        }

        /**
         * A refresh or another push has the files. The edit is recorded and
         * nothing is written to disk: a sync is checking a tree out
         * underneath, and writing into that is the very race the gate exists
         * to prevent. It is kept in [unwritten] meanwhile, which the pages
         * read with the file, and whoever has the gate writes it ([settle])
         * before letting go.
         */
        private suspend fun queueWhileBusy(
            edit: PendingEditEntity,
            statuses: TaskStatuses,
        ): WriteResult {
            withContext(NonCancellable) {
                queueing.withLock {
                    val id = pending.insert(edit)
                    unwritten.add(UnwrittenEdit(id, edit.vaultId, edit.path, transformFor(edit, statuses)))
                }
            }
            log.info("a refresh has the vault - \"${edit.summary}\" is queued")
            afterWrite?.invoke()
            return WriteResult.Queued("a refresh is running; it goes up when that finishes")
        }

        private suspend fun settleIfFree() {
            if (unwritten.all().isNotEmpty()) gate.tryWithVault { settle() }
        }

        /**
         * Writes the edits that were queued while something had the vault
         * into their files, oldest first. Only with the gate held, which it
         * does not take: that is not reentrant. One that no longer fits its
         * file is left to the queue, which says why when it is sent.
         */
        internal suspend fun settle() {
            // Not to be stopped between a file and the list that says it lacks the edit.
            withContext(NonCancellable) {
                queueing.withLock {
                    unwritten.all().forEach { edit ->
                        try {
                            if (pending.byId(edit.pendingId) != null && !readOnly.isReadOnly(edit.vaultId)) {
                                edit
                                    .transform(files.readText(edit.vaultId, edit.path))
                                    ?.let { store(edit.vaultId, edit.path, it) }
                            }
                        } catch (failure: Exception) {
                            log.warn("${edit.path} waits for its queued edit: " + failure.describeChain())
                        }
                        unwritten.remove(edit.pendingId)
                    }
                }
            }
        }

        /**
         * Puts what the repository now says on the phone, [text] from
         * [edit]'s push, with the edits of the same file that are still
         * queued: they are not in [text], and without them each would look
         * undone until its own push.
         */
        private suspend fun landed(
            edit: PendingEditEntity,
            text: String,
            statuses: TaskStatuses,
        ) = withContext(NonCancellable) {
            queueing.withLock {
                val waiting =
                    pending.all().filter {
                        it.id != edit.id && it.vaultId == edit.vaultId && it.path == edit.path
                    }
                val whole =
                    waiting.fold(text) { now, other ->
                        runCatching { transformFor(other, statuses)(now) }.getOrNull() ?: now
                    }
                store(edit.vaultId, edit.path, whole)
                waiting.forEach { unwritten.remove(it.id) }
            }
        }

        /** What came of sending a queued edit. */
        private enum class Sent {
            /** It reached the repository, or was there already, and left the queue. */
            GONE,

            /** It could not be sent, whatever the file says: no signal, or no right to push. */
            HELD,

            /** The repository's file is not one it can be made to any more. */
            UNFIT,
        }

        private suspend fun send(
            edit: PendingEditEntity,
            vault: VaultEntity,
        ): Sent {
            val author = authorFor(vault.id)
            if (!vault.canWrite || !author.isUsable) {
                note(edit, "waiting: ${vault.label} is read-only or no author is set")
                return Sent.HELD
            }
            var fits = false
            return try {
                val statuses = statusRules.forVault(vault.id)
                val transform = transformFor(edit, statuses)
                fits = true
                val outcome =
                    transports.writer(vault).write(
                        path = edit.path,
                        message = edit.summary,
                        author = author,
                        edit =
                            TextEdit {
                                fits = false
                                transform(it).also { fits = true }
                            },
                    )
                when (outcome) {
                    is WriteOutcome.Written -> {
                        landed(edit, outcome.text, statuses)
                        log.info("${edit.summary} -> ${outcome.commit.take(SHORT_SHA)}")
                    }

                    WriteOutcome.NotApplicable ->
                        log.info("${edit.path} already said what \"${edit.summary}\" wanted - nothing sent")
                }
                pending.delete(edit.id)
                Sent.GONE
            } catch (cancelled: CancellationException) {
                // Stopped, not failed: no attempt is counted against it, and
                // it is still in the queue for the next sync.
                throw cancelled
            } catch (failure: Exception) {
                note(edit, failure.describeChain())
                log.warn("could not send \"${edit.summary}\": " + failure.describeChain())
                if (fits) Sent.HELD else Sent.UNFIT
            }
        }

        private suspend fun note(
            edit: PendingEditEntity,
            why: String,
        ) = pending.update(edit.copy(attempts = edit.attempts + 1, lastError = why))

        /** The pure transform this edit stands for. */
        private fun transformFor(
            edit: PendingEditEntity,
            statuses: TaskStatuses,
        ): (String?) -> String? =
            when (EditKind.parse(edit.kind)) {
                // Split back out, because a repeat's replacement is two lines
                // and the queue stores an edit as one string.
                EditKind.REPLACE_LINE -> VaultEdits.replaceLineWith(edit.anchor, edit.text.split(LINES))
                EditKind.ADD_UNDER -> VaultEdits.addUnder(edit.anchor, edit.text)
                EditKind.RESCHEDULE -> {
                    val (line, date) = edit.text.split(' ', limit = 2).let { it[0] to it.getOrNull(1) }
                    val undated = date == EditKind.UNDATED
                    VaultEdits.reschedule(
                        line.toInt(),
                        edit.anchor,
                        date?.takeIf { it.isNotBlank() && !undated },
                        undated,
                    )
                }
                EditKind.SET_STATUS -> {
                    // The status is one character, so whatever follows it is
                    // what was given with it: `:` and the reason, then whom
                    // it waits for after a separator, or nothing.
                    val (line, day, rest) = edit.text.split(' ', limit = 3)
                    val given = rest.drop(1)
                    val reason = given.substringBefore(EditKind.PART).takeIf { it.startsWith(":") }?.drop(1)
                    val waiting = given.substringAfter(EditKind.PART, "").takeIf { EditKind.PART in given }
                    VaultEdits.setStatus(line.toInt(), edit.anchor, rest.first(), day, statuses, reason, waiting)
                }
                EditKind.SET_FIELDS -> {
                    val parts = edit.text.split(EditKind.PART)
                    val fields =
                        parts.drop(1).associate { pair ->
                            pair.substringBefore(EditKind.PAIR) to pair.substringAfter(EditKind.PAIR, "")
                        }
                    VaultEdits.setFields(parts.first().toInt(), edit.anchor, fields, statuses)
                }
                EditKind.ADD_ID -> {
                    val (line, id) = edit.text.split(' ', limit = 2)
                    VaultEdits.addId(line.toInt(), edit.anchor, id, statuses)
                }
                EditKind.SET_DEPENDENCY -> {
                    val (line, rest) = edit.text.split(' ', limit = 2)
                    val removed = rest.endsWith(" ${EditKind.UNDATED}")
                    VaultEdits.setDependency(
                        line.toInt(),
                        edit.anchor,
                        if (removed) rest.removeSuffix(" ${EditKind.UNDATED}") else rest,
                        remove = removed,
                        statuses = statuses,
                    )
                }
                EditKind.BLOCK -> {
                    val (line, holder, id, blocker) = edit.text.split(EditKind.PART, limit = 4)
                    VaultEdits.block(line.toInt(), edit.anchor, holder.toInt(), blocker, id, statuses)
                }
                EditKind.SET_EPIC_STATUS -> {
                    val parts = edit.text.split(EditKind.PART)
                    VaultEdits.setEpicStatus(edit.anchor, parts.first(), parts.drop(1))
                }
                EditKind.SET_REASON -> {
                    val (line, reason) = edit.text.split(' ', limit = 2).let { it[0] to it.getOrNull(1) }
                    VaultEdits.setReason(line.toInt(), edit.anchor, reason, statuses)
                }
                EditKind.SET_TIME -> {
                    val line = edit.text.substringBefore(' ')
                    VaultEdits.setTime(line.toInt(), edit.anchor, edit.text.substringAfter(' ', "").ifEmpty { null })
                }
                EditKind.SET_LATE_DAY -> {
                    val parts = edit.text.split(' ')
                    VaultEdits.setLateDay(parts[0].toInt(), edit.anchor, parts[1], parts.getOrNull(2), statuses)
                }
                EditKind.SET_PRIORITY -> {
                    val parts = edit.text.split(' ')
                    VaultEdits.setPriority(parts[0].toInt(), edit.anchor, parts.getOrNull(1), statuses)
                }
                EditKind.LOG_TRACKER -> {
                    val (kind, name, heading, line) = edit.anchor.split(EditKind.PART)
                    val (day, value) = edit.text.split(' ', limit = 2)
                    Tracker(
                        id = name,
                        note = edit.path,
                        kind = TrackerKind.valueOf(kind),
                        line = line,
                        heading = heading.ifEmpty { null },
                    ).logged(LocalDate.parse(day), value)
                }
                EditKind.ADD_TO_BUY -> {
                    val (day, items) = edit.text.split(' ', limit = 2)
                    VaultEdits.addToBuy(
                        items = items.split(EditKind.PART),
                        today = day,
                        note = edit.path,
                        section = edit.anchor.substringBefore(EditKind.PART).ifEmpty { null },
                        move = edit.anchor.substringAfter(EditKind.PART, "") == EditKind.MOVE,
                        statuses = statuses,
                    )
                }
                EditKind.MOVE_TO_BUY -> {
                    val (line, section) = edit.text.split(EditKind.PART, limit = 2)
                    VaultEdits.moveToBuy(line.toInt(), edit.anchor, section, edit.path, statuses)
                }
                EditKind.REPLACE_FILE -> VaultEdits.replaceFile(edit.text)
                EditKind.CREATE_FILE -> VaultEdits.createFile(edit.text)
                EditKind.SORT_TASKS -> VaultEdits.sortTasks()
                EditKind.SORT_SECTIONS -> {
                    val (level, occurrence) = edit.text.split(' ').map(String::toInt)
                    VaultEdits.sortSections(level, edit.anchor, occurrence)
                }
                EditKind.SET_PROPERTY -> VaultEdits.setProperty(edit.anchor, edit.text)
                EditKind.RESTORE -> VaultEdits.restore(edit.text)
                EditKind.EDIT -> VaultEdits.edit(edit.anchor, edit.text)
                // Only that key's line; nothing when the file says it already.
                EditKind.SET_SETTING -> { current ->
                    DaftarToml.setWritten(current, edit.anchor, edit.text).takeIf { it != current }
                }
                EditKind.MARK_VERIFIED -> { current ->
                    Okf.markVerified(
                        current ?: throw OkfFailure("${edit.path} is gone."),
                        edit.path,
                        edit.anchor,
                        edit.text,
                    )
                }
                EditKind.UNDO_LINES -> undoLines(edit)
                EditKind.APPEND, null -> VaultEdits.append(edit.text)
            }

        /** The transform of an [EditKind.UNDO_LINES] edit: its receipt's lines back, behind the moved-line guard. */
        private fun undoLines(edit: PendingEditEntity): (String?) -> String? {
            val line = edit.anchor.substringBefore(EditKind.PART).toInt()
            val after = edit.anchor.split(EditKind.PART).drop(1)
            val before = edit.text.split(EditKind.PART).drop(1)
            val note = edit.path.substringAfterLast('/').removeSuffix(".md")
            return { current ->
                val text = current ?: throw TextMoved("$note is not there any more; nothing was undone.")
                try {
                    EditUndo.reverted(text, line, before, after)
                } catch (moved: TextMoved) {
                    throw TextMoved("$note changed since; nothing was undone.")
                }
            }
        }

        /**
         * Puts the new text on the device and back through the indexer, and
         * has what is on the home screen drawn again ([afterWrite]).
         *
         * The manifest row is written with the sha git would give the content,
         * not a placeholder: the next refresh compares shas, and a wrong one
         * there pulls the file straight back down over the edit.
         */
        private suspend fun store(
            vaultId: Long,
            path: String,
            text: String,
        ) {
            val bytes = text.toByteArray()
            val sha = gitBlobSha(bytes)
            files.write(vaultId, path, bytes)
            // A file that is not a note, the vault's `.daftar.toml`, is kept as
            // what it is and is not put through the indexer.
            val note = path.endsWith(".md")
            blobs.upsert(
                BlobEntity(
                    path = path,
                    vaultId = vaultId,
                    sha = sha,
                    size = bytes.size.toLong(),
                    kind = if (note) BlobKind.MARKDOWN else BlobKind.CONFIG,
                    localState = LocalState.DOWNLOADED,
                ),
            )
            if (note) {
                indexer.indexChanged(
                    vaultId = vaultId,
                    changed = listOf(PathAndSha(path, sha)),
                    removed = emptyList(),
                    // The person wrote this here; it is not news to them.
                    ownWrite = true,
                )
            }
            afterWrite?.invoke()
        }

        private suspend fun writableVault(vaultId: Long): VaultEntity? =
            vaults.byId(vaultId)?.takeIf {
                !readOnly.isReadOnly(it.id) && it.canWrite && authorFor(it.id).isUsable
            }

        private fun readOnlyRefusal(): WriteResult = WriteResult.Refused(ReadOnlyVault.NOTICE, readOnly = true)

        private suspend fun refusal(vaultId: Long): WriteResult {
            val vault = vaults.byId(vaultId) ?: return WriteResult.Refused("that vault is gone")
            if (readOnly.isReadOnly(vault.id)) return readOnlyRefusal()
            if (!authorFor(vault.id).isUsable) {
                return WriteResult.Refused("set a name and email to commit as, in Settings")
            }
            return WriteResult.Refused(
                "${vault.label} is read-only here - its key or token cannot push",
            )
        }

        private suspend fun activeVaultId(current: VaultSettings): Long =
            current.activeVaultId.takeIf { it != 0L }
                ?: vaults.all().firstOrNull { it.enabled }?.id
                ?: 0L

        private fun today(plusDays: Long = 0): String = LocalDate.now().plusDays(plusDays).toString()

        companion object {
            private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

            /**
             * Run after every edit, for anything outside the app that shows
             * the vault: when it is written on the phone, sent or not, and
             * when it is queued because something else has the vault. Set by
             * the application rather than injected, the same as the sync
             * worker's, because this module deliberately knows nothing about
             * widgets.
             */
            @Volatile
            var afterWrite: (() -> Unit)? = null

            /**
             * How many scheduled attempts an edit gets before it is left alone.
             *
             * An edit that can never land -- its file deleted upstream, the
             * branch protected -- was otherwise retried at the start of every
             * sync for ever, and the only sign of it was a line in Settings.
             */
            const val MAX_ATTEMPTS = 5

            /** How a multi-line replacement is held in one stored field. */
            const val LINES = "\n"

            /** The status a tick sets. */
            const val DONE = 'x'

            const val SUBJECT = 60
            const val SHORT_SHA = 7
        }
    }

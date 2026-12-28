package me.parham1995.notes.data

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.VaultEntity
import me.parham1995.notes.markdown.FrontMatterForm
import me.parham1995.notes.markdown.Okf
import me.parham1995.notes.markdown.OkfTier
import me.parham1995.notes.markdown.PropertyEdit
import me.parham1995.notes.markdown.PropertySheet
import me.parham1995.notes.markdown.PropertyValue
import me.parham1995.notes.obsidian.Tracker
import me.parham1995.notes.obsidian.TrackerKind
import me.parham1995.notes.sync.Author
import me.parham1995.notes.sync.TextEdit
import me.parham1995.notes.sync.VaultWriter
import me.parham1995.notes.sync.WriteOutcome
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate

/**
 * Writing, without a network.
 *
 * What is worth testing here is not that a commit happens -- that is the
 * transport's job -- but everything around it: that nothing is offered on a
 * credential that cannot push, that an edit made with no signal is kept and
 * re-applied rather than replayed, and that re-applying it lands in the file as
 * it is *then*, not as it was when the edit was made.
 */
@RunWith(RobolectricTestRunner::class)
class VaultWriteRepositoryTest {
    private lateinit var database: NotesDatabase
    private lateinit var files: VaultFileStore
    private lateinit var settings: SettingsStore
    private lateinit var writes: VaultWriteRepository
    private lateinit var transport: FakeWriter
    private lateinit var indexer: VaultIndexer
    private lateinit var build: (VaultGate) -> VaultWriteRepository

    private val vaultId = 1L

    /** A writer that keeps the file in memory and can be told to fail. */
    private class FakeWriter : VaultWriter {
        var content: String? = null
        var offline = false
        var writable = true
        val messages = mutableListOf<String>()

        override suspend fun canPush(): Boolean = writable

        override suspend fun write(
            path: String,
            message: String,
            author: Author,
            edit: TextEdit,
        ): WriteOutcome {
            if (offline) throw IOException("no route to host")
            val updated = edit.applyTo(content) ?: return WriteOutcome.NotApplicable
            content = updated
            messages += message
            return WriteOutcome.Written("commit${messages.size}", updated)
        }
    }

    @Before
    fun setUp() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            database = testDatabase()
            files = VaultFileStore(context)
            settings = SettingsStore(context)
            transport = FakeWriter()

            indexer =
                VaultIndexer(
                    files = files,
                    notes = database.noteDao(),
                    links = database.linkDao(),
                    headings = database.headingDao(),
                    tasks = database.taskDao(),
                    index = database.indexDao(),
                    search = SearchIndex(database),
                    aliases = database.aliasDao(),
                )
            val transports =
                object : VaultTransports(
                    settings = settings,
                    tokens = TokenStore(context),
                    files = files,
                    sshKeys =
                        me.parham1995.notes.data.git
                            .SshKeyStore(context),
                    log = SyncLog(database.syncLogDao()),
                    context = context,
                    http = OkHttpClient(),
                    vaults = database.vaultDao(),
                ) {
                    override suspend fun writer(vault: VaultEntity) = transport
                }

            database.vaultDao().insert(
                VaultEntity(id = vaultId, owner = "someone", repo = "vault", name = "vault", canWrite = true),
            )
            settings.setAuthor("A Person", "person@example.com")

            build = { gate ->
                VaultWriteRepository(
                    settings = settings,
                    vaults = database.vaultDao(),
                    pending = database.pendingEditDao(),
                    blobs = database.blobDao(),
                    files = files,
                    indexer = indexer,
                    transports = transports,
                    log = SyncLog(database.syncLogDao()),
                    gate = gate,
                )
            }
            writes = build(VaultGate())
        }

    /** The same repository, on a gate the test can hold itself. */
    private fun repositoryOn(gate: VaultGate) = build(gate)

    @After
    fun tearDown() =
        runTest {
            database.close()
            files.clear()
        }

    @Test
    fun `a task added shows up in the task list without a reindex`() =
        runTest {
            val path = "Tasks/Work.md"
            files.write(vaultId, path, "## Alpha\n\n- [ ] first\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-seed")))
            transport.content = files.readText(vaultId, path)
            assertThat(database.taskDao().open(vaultId).first()).hasSize(1)

            val result = writes.addTask(vaultId, path, "Alpha", "second")

            assertThat(result).isEqualTo(WriteResult.Pushed)
            assertThat(files.readText(vaultId, path)).contains("- [ ] second")
            // The point of the test: a write indexes what it wrote, so the
            // task list answers immediately rather than after a reindex.
            assertThat(
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .map { it.text },
            ).containsExactly("first", "second")
            // The line each task sits on, because that is what a completion
            // looks it up by and it moves whenever the note above it does.
            val noteId = database.noteDao().byPath(vaultId, path)!!.id
            assertThat(database.taskDao().byNote(noteId).map { it.line }).containsExactly(2, 3)
        }

    @Test
    fun `a note that is a link is refused at once and never queued`() =
        runTest {
            files.write(vaultId, "Inbox.md", "kept\n".toByteArray())
            Files.createSymbolicLink(File(files.rootOf(vaultId), "Scratchpad.md").toPath(), File("Inbox.md").toPath())
            Files.createSymbolicLink(File(files.rootOf(vaultId), "Out").toPath(), File("/tmp").toPath())

            assertThat(writes.createNote(vaultId, "Scratchpad.md", "x")).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(writes.createNote(vaultId, "Out/New.md", "x")).isInstanceOf(WriteResult.Refused::class.java)

            assertThat(database.pendingEditDao().all()).isEmpty()
            assertThat(files.readText(vaultId, "Inbox.md")).isEqualTo("kept\n")
            assertThat(transport.messages).isEmpty()
        }

    @Test
    fun `a task added carries the created day it was given`() =
        runTest {
            val path = "Tasks/Work.md"
            files.write(vaultId, path, "## Alpha\n\n- [ ] first\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-seed")))
            transport.content = files.readText(vaultId, path)

            writes.addTask(vaultId, path, "Alpha", "second\nline", created = "2026-10-28")
            writes.addTask(vaultId, path, "Alpha", "third", created = null)

            val lines = files.readText(vaultId, path)!!.lines()
            assertThat(lines.single { "second" in it }).startsWith("- [ ] second line ➕ 2026-10-28 ⏳ ")
            assertThat(lines.single { "third" in it }).doesNotContain("➕")
            assertThat(lines.single { "third" in it }).contains("⏳ ")
        }

    /** The guided review's answers, one after another on one note, each through the queue's own form of the edit. */
    @Test
    fun `a late day is moved, taken off and starred, and undo puts it back`() =
        runTest {
            val path = "Tasks/Work.md"
            val note = "- [ ] Call ⏳ 2026-12-06 📅 2026-12-10\n- [ ] Water 🔁 every week ⏳ 2026-12-06\n"
            files.write(vaultId, path, note.toByteArray())
            transport.content = note
            val call = TaskAt(vaultId, path, 0, "Call")

            assertThat(writes.setLateDay(call, "2026-12-10", "2026-12-30")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).contains("- [ ] Call ⏳ 2026-12-06 📅 2026-12-30\n")
            // The day it was asked about is gone: refused, and nothing queued.
            assertThat(writes.setLateDay(call, "2026-12-10", "2026-12-31"))
                .isInstanceOf(WriteResult.Refused::class.java)
            assertThat(writes.setLateDay(TaskAt(vaultId, path, 1, "Water"), "2026-12-06", null))
                .isInstanceOf(WriteResult.Refused::class.java)
            assertThat(database.pendingEditDao().all()).isEmpty()

            assertThat(writes.setPriority(call, "⏫")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).contains("- [ ] Call ⏫ ⏳ 2026-12-06 📅 2026-12-30\n")
            assertThat(writes.setPriority(call, null)).isEqualTo(WriteResult.Pushed)
            assertThat(writes.setLateDay(call, "2026-12-30", null)).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).contains("- [ ] Call\n")
            assertThat(writes.undo(vaultId)?.failed).isFalse()
            assertThat(transport.content).contains("- [ ] Call ⏳ 2026-12-06 📅 2026-12-30\n")
        }

    @Test
    fun `a day is logged in the tracker's own note, and refused by name when that is not there`() =
        runTest {
            val tracker =
                Tracker(
                    id = "weight",
                    note = "Body/Weight.md",
                    kind = TrackerKind.NUMBER,
                    line = "- {date:YYYY-MM-DD}: {value} Kg",
                    name = "Weight",
                    heading = "Log",
                )
            val day = LocalDate.of(2026, 12, 27)

            assertThat((writes.logTracker(vaultId, tracker, day, "80") as WriteResult.Refused).why)
                .isEqualTo("No note Body/Weight.md")

            files.write(vaultId, tracker.note, "## Log\n".toByteArray())
            transport.content = "## Log\n"
            assertThat(writes.logTracker(vaultId, tracker, day, "۸۰٫۵")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).isEqualTo("## Log\n\n- 2026-12-27: 80.5 Kg\n")
            assertThat(writes.logTracker(vaultId, tracker, day, "80.5")).isEqualTo(WriteResult.Unchanged)
            assertThat(writes.undo(vaultId)?.failed).isFalse()
            assertThat(transport.content).isEqualTo("## Log\n")
        }

    @Test
    fun `an item goes on the shopping list once, and makes the note`() =
        runTest {
            transport.content = null
            assertThat(writes.addToBuy(vaultId, "Shopping.md", " olive  oil ")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).isEqualTo("- [ ] olive oil ➕ ${LocalDate.now()}\n")
            assertThat(writes.addToBuy(vaultId, "Shopping.md", "Olive oil")).isEqualTo(WriteResult.Unchanged)
            files.write(vaultId, "Shopping.md", "```text\n".toByteArray())
            transport.content = "```text\n"
            assertThat((writes.addToBuy(vaultId, "Shopping.md", "Eggs") as WriteResult.Refused).why)
                .isEqualTo("A code block in Shopping.md is not closed")
        }

    /**
     * Mark as Verified through the app's one write path
     * (`open-knowledge-format.md` in daftar-linux's `docs/specs/`, section 2);
     * what it writes, line by line, is `markAsVerifiedWritesOneEvent` in core/markdown.
     */
    @Test
    fun `a concept is marked as verified by the settings' actor, else the author's own name in the email`() =
        runTest {
            val path = "Docs/revenue.md"
            val note = "---\ntype: Metric\ntitle: Revenue\n---\n\nText.\n"
            files.write(vaultId, path, note.toByteArray())
            transport.content = note

            // No actor in the settings: the local part of the author's email.
            assertThat(writes.verifier(vaultId)).isEqualTo("human:person")
            assertThat(writes.markVerified(vaultId, path)).isEqualTo(WriteResult.Pushed)
            val first = Okf.conceptOf(transport.content!!, path)!!
            assertThat(first.verified.map { it.by }).containsExactly("human:person")
            assertThat(first.tier).isEqualTo(OkfTier.HUMAN_REVIEWED)
            assertThat(transport.content).startsWith("---\ntype: Metric\ntitle: Revenue\nverified:\n")
            assertThat(transport.content).endsWith("---\n\nText.\n")
            assertThat(transport.messages.last()).isEqualTo("docs: mark revenue as verified")

            // The actor from the app's settings, written with or without its scheme.
            settings.setOkfActor("human:parham")
            assertThat(settings.current().write.okfActor).isEqualTo("parham")
            assertThat(writes.markVerified(vaultId, path)).isEqualTo(WriteResult.Pushed)
            assertThat(Okf.conceptOf(transport.content!!, path)!!.verified.map { it.by })
                .containsExactly("human:person", "human:parham")
                .inOrder()

            // A note with no type is refused, and nothing is queued for it.
            val plain = "Notes/plain.md"
            files.write(vaultId, plain, "---\ntitle: Plain\n---\nText.\n".toByteArray())
            val refused = writes.markVerified(vaultId, plain)
            assertThat(refused).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(files.readText(vaultId, plain)).isEqualTo("---\ntitle: Plain\n---\nText.\n")
            assertThat(database.pendingEditDao().all()).isEmpty()
            settings.setOkfActor("")
        }

    @Test
    fun `a write during a refresh is queued rather than blocked`() =
        runTest {
            val gate = VaultGate()
            val writes = repositoryOn(gate)

            // A sync holds the vault. The write must not wait for it.
            val result = gate.withVault { writes.capture("caught mid-refresh") }

            assertThat(result).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(database.pendingEditDao().all()).hasSize(1)
            // Nothing was written to disk: a checkout is in progress under it.
            assertThat(files.readText(vaultId, SCRATCHPAD)).isNull()

            // And it goes as soon as the vault is free again.
            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content).contains("caught mid-refresh")
        }

    @Test
    fun `completing a repeat leaves the next occurrence behind it`() =
        runTest {
            val path = "Tasks/Work.md"
            val today = java.time.LocalDate.now()
            val due = today.plusDays(1)
            val line = "- [ ] bins 🔁 every day ⏳ $due"
            files.write(vaultId, path, "## Alpha\n\n$line\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-seed")))
            transport.content = files.readText(vaultId, path)
            val task =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .single()

            assertThat(writes.completeTask(task)).isEqualTo(WriteResult.Pushed)

            val after = files.readText(vaultId, path).orEmpty()
            assertThat(after).contains("- [ ] bins 🔁 every day ⏳ ${due.plusDays(1)}")
            assertThat(after).contains("- [x] bins 🔁 every day ⏳ $due ✅ $today")
            // And the list still has exactly one thing to do.
            assertThat(
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .map { it.text },
            ).containsExactly("bins")
        }

    @Test
    fun `ticking the second of two tasks that read the same ticks that one`() =
        runTest {
            val path = "Tasks/Work.md"
            val today = java.time.LocalDate.now()
            files.write(vaultId, path, "## Alpha\n\n- [ ] follow up\n\n## Beta\n\n- [ ] follow up\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-seed")))
            transport.content = files.readText(vaultId, path)
            val second =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .single { it.line == 6 }

            assertThat(writes.completeTask(second)).isEqualTo(WriteResult.Pushed)

            assertThat(files.readText(vaultId, path))
                .isEqualTo("## Alpha\n\n- [ ] follow up\n\n## Beta\n\n- [x] follow up ✅ $today\n")
            assertThat(transport.content).isEqualTo(files.readText(vaultId, path))
        }

    @Test
    fun `a read-only vault is refused, and nothing is queued`() =
        runTest {
            database.vaultDao().update(database.vaultDao().byId(vaultId)!!.copy(canWrite = false))

            val result = writes.capture("a thought")

            assertThat(result).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `no author is refused even where the credential can push`() =
        runTest {
            settings.setAuthor("", "")

            assertThat(writes.capture("a thought")).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a capture reaches the repository and the device together`() =
        runTest {
            val result = writes.capture("a thought")

            assertThat(result).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).contains("a thought")
            assertThat(files.readText(vaultId, SCRATCHPAD)).isEqualTo(transport.content)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a capture of several lines lands as the paragraphs it was, and one line as a list item`() =
        runTest {
            writes.capture("Recipe\nflour\nwater\n\nsalt")
            writes.capture("[The quick brown fox](https://example.com/fox)")

            val text = transport.content.orEmpty()
            // The lines kept together and in order, under the time they were
            // caught -- not flattened into one list item.
            assertThat(text).containsMatch("""\d\d:\d\d\n\nRecipe\nflour\nwater\n\nsalt\n""")
            assertThat(text).containsMatch("""- \d\d:\d\d \[The quick brown fox]\(https://example.com/fox\)""")
        }

    @Test
    fun `an edit made offline is kept, and applies to the file as it is when it goes up`() =
        runTest {
            transport.offline = true

            val queued = writes.capture("caught on a train")

            assertThat(queued).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(database.pendingEditDao().all()).hasSize(1)
            // Written locally regardless, so the app tells the truth about what
            // it was asked to do.
            assertThat(files.readText(vaultId, SCRATCHPAD)).contains("caught on a train")

            // Meanwhile the same file grew a line at the desk.
            transport.offline = false
            transport.content = "## 2026-01-01\n\n- written at the desk\n"

            assertThat(writes.flush()).isEqualTo(1)
            // Both survive: the edit was re-applied to the new content rather
            // than replayed over it.
            assertThat(transport.content).contains("written at the desk")
            assertThat(transport.content).contains("caught on a train")
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a scheduled flush gives up on an edit that keeps failing`() =
        runTest {
            transport.offline = true
            writes.capture("never lands")

            // Five scheduled attempts, as a sync would make them.
            repeat(6) { writes.drain() }
            val edit = database.pendingEditDao().all().single()
            assertThat(edit.attempts).isEqualTo(5)

            // Still there, and still sendable by hand -- a person asking for it
            // always gets one more try.
            transport.offline = false
            assertThat(writes.flush()).isEqualTo(1)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `an edit whose file already says it leaves the queue quietly`() =
        runTest {
            transport.offline = true
            writes.capture("say it once")
            transport.offline = false
            // Someone wrote the very same line at the desk first.
            transport.content = files.readText(vaultId, SCRATCHPAD)

            assertThat(writes.flush()).isEqualTo(1)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a generated note is written whole, and the same text again is no commit`() =
        runTest {
            transport.content = "# 2026-W43\n\nan old week\n"

            val first =
                writes.writeGenerated(
                    vaultId,
                    WEEK,
                    "# 2026-W43\n\n- 09:00 Standup\n",
                    "docs(calendar): update 2026-W43",
                )
            assertThat(first).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).isEqualTo("# 2026-W43\n\n- 09:00 Standup\n")
            assertThat(files.readText(vaultId, WEEK)).isEqualTo(transport.content)

            val again =
                writes.writeGenerated(
                    vaultId,
                    WEEK,
                    "# 2026-W43\n\n- 09:00 Standup\n",
                    "docs(calendar): update 2026-W43",
                )
            assertThat(again).isEqualTo(WriteResult.Unchanged)
            assertThat(transport.messages).hasSize(1)
        }

    @Test
    fun `a newer copy of a generated note replaces the one still queued`() =
        runTest {
            transport.offline = true
            writes.writeGenerated(vaultId, WEEK, "first copy\n", "docs(calendar): update 2026-W43")
            writes.writeGenerated(vaultId, WEEK, "second copy\n", "docs(calendar): update 2026-W43")
            assertThat(database.pendingEditDao().all()).hasSize(1)

            transport.offline = false
            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content).isEqualTo("second copy\n")
            assertThat(transport.messages).hasSize(1)
        }

    /** Seeds [path] with [text], indexes it, and hands back its one open task. */
    private suspend fun seedTask(
        path: String,
        text: String,
    ): me.parham1995.notes.data.database.TaskRow {
        files.write(vaultId, path, text.toByteArray())
        indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-seed")))
        transport.content = files.readText(vaultId, path)
        return database
            .taskDao()
            .open(vaultId)
            .first()
            .single()
    }

    @Test
    fun `a moved task is on its new day at once, and undo puts the line back`() =
        runTest {
            val path = "Tasks/Home.md"
            val original = "## Home\n\n- [ ] call the bank ➕ 2026-09-01 ^bank\n"
            val task = seedTask(path, original)

            val moved = writes.rescheduleTask(task, "2026-10-05")

            assertThat(moved).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).isEqualTo("## Home\n\n- [ ] call the bank ➕ 2026-09-01 ⏳ 2026-10-05 ^bank\n")
            // Indexed as it was written, which is what moves it between groups
            // on the task screen without waiting for a sync.
            val after =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .single()
            assertThat(after.actionableOn).isEqualTo("2026-10-05")

            assertThat(writes.undo(vaultId)?.failed).isFalse()
            assertThat(transport.content).isEqualTo(original)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a move made offline lands on the task even after the note grew above it`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "## Home\n\n- [ ] call the bank ⏳ 2026-09-10\n")
            transport.offline = true

            val moved = writes.rescheduleTask(task, "2026-10-05")

            assertThat(moved).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, path)).contains("⏳ 2026-10-05")

            transport.offline = false
            transport.content = "## Home\n\nA paragraph written at the desk.\n\n- [ ] call the bank ⏳ 2026-09-10\n"

            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content)
                .isEqualTo("## Home\n\nA paragraph written at the desk.\n\n- [ ] call the bank ⏳ 2026-10-05\n")
        }

    @Test
    fun `moving a task that is gone is refused, and nothing is queued`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "- [ ] call the bank\n")
            files.write(vaultId, path, "- [ ] something else entirely\n".toByteArray())

            val moved = writes.rescheduleTask(task, "2026-10-05")

            assertThat(moved).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    /** Every task in the vault, closed ones too, as the board reads them. */
    private suspend fun everyTask() =
        database
            .taskDao()
            .inVault(vaultId)
            .first()

    @Test
    fun `a card moved on the board changes its status, is indexed at once, and leaves the queue`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "## Home\n\n- [ ] call the bank ⏫ ^bank\n")
            assertThat(everyTask().single().priority).isEqualTo("⏫")

            assertThat(writes.setTaskStatus(task, '/')).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).isEqualTo("## Home\n\n- [/] call the bank ⏫ ^bank\n")
            assertThat(everyTask().single().state).isEqualTo("IN_PROGRESS")

            val doing = everyTask().single().toTaskRow()
            assertThat(writes.setTaskStatus(doing, '-')).isEqualTo(WriteResult.Pushed)
            val today =
                java.time.LocalDate
                    .now()
                    .toString()
            assertThat(transport.content).isEqualTo("## Home\n\n- [-] call the bank ⏫ ❌ $today ^bank\n")
            assertThat(everyTask().single().cancelled).isEqualTo(today)
            assertThat(transport.messages.last()).isEqualTo("docs(tasks): cancel \"call the bank\"")
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a status move made offline is queued as itself, and lands after the note grew above it`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "## Home\n\n- [ ] call the bank\n")
            transport.offline = true

            assertThat(writes.setTaskStatus(task, '/')).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, path)).isEqualTo("## Home\n\n- [/] call the bank\n")
            val queued = database.pendingEditDao().all().single()
            assertThat(queued.kind).isEqualTo(EditKind.SET_STATUS.name)
            assertThat(queued.anchor).isEqualTo("call the bank")

            transport.offline = false
            transport.content = "## Home\n\nA paragraph written at the desk.\n\n- [ ] call the bank\n"

            assertThat(writes.flush()).isEqualTo(1)
            assertThat(
                transport.content,
            ).isEqualTo("## Home\n\nA paragraph written at the desk.\n\n- [/] call the bank\n")
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a repeat moved to done is ticked as a tap ticks it, and a rule the app cannot follow has no next`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "- [ ] water the plants 🔁 every week 📅 2026-10-25\n")
            val today =
                java.time.LocalDate
                    .now()
                    .toString()

            assertThat(writes.setTaskStatus(task, 'x')).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content!!.lines().first()).startsWith("- [ ] water the plants 🔁 every week 📅 ")
            assertThat(transport.content!!.lines()[1])
                .isEqualTo("- [x] water the plants 🔁 every week 📅 2026-10-25 ✅ $today")

            files.clear()
            val odd = seedTask("Tasks/Odd.md", "- [ ] water the fern 🔁 when the soil is dry 📅 2026-10-25\n")
            assertThat(writes.completeTask(odd)).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content)
                .isEqualTo("- [x] water the fern 🔁 when the soil is dry 📅 2026-10-25 ✅ $today\n")
        }

    @Test
    fun `no date takes every day off the task, through the queue too`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "- [ ] call the bank ⏳ 2026-10-20 📅 2026-10-27\n")
            transport.offline = true

            val moved = writes.rescheduleTask(task, null, undated = true)

            assertThat(moved).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, path)).isEqualTo("- [ ] call the bank\n")
            assertThat(
                database
                    .pendingEditDao()
                    .all()
                    .single()
                    .text,
            ).isEqualTo("0 ${EditKind.UNDATED}")

            transport.offline = false
            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content).isEqualTo("- [ ] call the bank\n")
        }

    private companion object {
        const val SCRATCHPAD = "Scratchpad.md"
        const val WEEK = "Calendar/2026-W43.md"
    }

    @Test
    fun `a note from a template is made, filled and indexed, and never written over`() =
        runTest {
            val template = "Templates/Meeting.md"
            files.write(vaultId, template, "# {{title}}\n\nOn {{date:YYYY-MM-DD}}.\n".toByteArray())
            files.write(vaultId, ".obsidian/templates.json", """{"folder": "Templates"}""".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(template, "sha-template")))
            val templates =
                NoteTemplates(
                    configs =
                        ObsidianConfigStore(
                            files,
                            database.noteDao(),
                            database.syncStateDao(),
                            SyncLog(database.syncLogDao()),
                        ),
                    notes = database.noteDao(),
                    files = files,
                    writes = writes,
                )

            assertThat(templates.list(vaultId)).containsExactly(TemplateFile(template, "Meeting"))

            val at = java.time.LocalDateTime.of(2026, 10, 26, 9, 0)
            val (result, path) = templates.create(vaultId, "Work", template, "Plan: Q4", at)

            assertThat(result).isEqualTo(WriteResult.Pushed)
            assertThat(path).isEqualTo("Work/Plan Q4.md")
            assertThat(transport.content).isEqualTo("# Plan Q4\n\nOn 2026-10-26.\n")
            assertThat(database.noteDao().byPath(vaultId, "Work/Plan Q4.md")).isNotNull()

            // The same title again finds the note there, and leaves it alone.
            files.write(vaultId, "Work/Plan Q4.md", "edited at the desk\n".toByteArray())
            val (again, _) = templates.create(vaultId, "Work", template, "Plan: Q4", at)
            assertThat(again).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(files.readText(vaultId, "Work/Plan Q4.md")).isEqualTo("edited at the desk\n")
        }

    @Test
    fun `a sort made offline sorts the file as it is when it goes up`() =
        runTest {
            val path = "Projects/Plan.md"
            files.write(vaultId, path, "- [ ] open\n- [x] done\n".toByteArray())
            transport.offline = true

            assertThat(writes.sortTasks(vaultId, path)).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, path)).isEqualTo("- [x] done\n- [ ] open\n")

            // The desk ticked another one off meanwhile.
            transport.offline = false
            transport.content = "- [ ] open\n- [x] done\n- [x] also done\n"

            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content).isEqualTo("- [x] done\n- [x] also done\n- [ ] open\n")
            assertThat(transport.messages.single()).isEqualTo("docs(tasks): sort Plan")
            // Sorted already: nothing to send, and nothing queued.
            assertThat(writes.sortTasks(vaultId, path)).isEqualTo(WriteResult.Unchanged)
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `an empty note, as a link to nothing makes, is made and indexed`() =
        runTest {
            assertThat(writes.createNote(vaultId, "Work/Plan.md", "")).isEqualTo(WriteResult.Pushed)

            assertThat(transport.content).isEmpty()
            assertThat(files.readText(vaultId, "Work/Plan.md")).isEmpty()
            assertThat(database.noteDao().byPath(vaultId, "Work/Plan.md")).isNotNull()
            // Asked again, it is the same note having landed, not a refusal.
            assertThat(writes.createNote(vaultId, "Work/Plan.md", "")).isEqualTo(WriteResult.Unchanged)
        }

    @Test
    fun `no note is made where the vault cannot be written`() =
        runTest {
            database.vaultDao().update(database.vaultDao().byId(vaultId)!!.copy(canWrite = false))
            val result = writes.createNote(vaultId, "New.md", "text")
            assertThat(result).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(files.readText(vaultId, "New.md")).isNull()
        }

    @Test
    fun `a property set keeps every other line, and lands on the file as it is when it goes up`() =
        runTest {
            val path = "Work/Plan.md"
            val note = "---\ntitle: 'Plan'\ntags: [a, b]\n---\nbody\n"
            files.write(vaultId, path, note.toByteArray())
            transport.content = note
            transport.offline = true
            val frontMatter = (PropertySheet.read(note) as FrontMatterForm.Form).sheet.original

            val queued =
                writes.setProperty(
                    vaultId,
                    path,
                    frontMatter,
                    PropertyEdit.Set("title", PropertyValue.Text("New")),
                )

            assertThat(queued).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, path)).isEqualTo("---\ntitle: 'New'\ntags: [a, b]\n---\nbody\n")
            // The body changed at the desk meanwhile; the front matter did not.
            transport.offline = false
            transport.content = "---\ntitle: 'Plan'\ntags: [a, b]\n---\nbody, and more\n"
            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content).isEqualTo("---\ntitle: 'New'\ntags: [a, b]\n---\nbody, and more\n")
            assertThat(transport.messages.single()).isEqualTo("docs: set title in Plan")
        }

    @Test
    fun `a property edit is refused when the front matter changed since the form read it`() =
        runTest {
            val path = "Work/Plan.md"
            files.write(vaultId, path, "---\ntitle: changed\n---\nbody\n".toByteArray())
            transport.content = files.readText(vaultId, path)

            val result =
                writes.setProperty(vaultId, path, "---\ntitle: old\n---\n", PropertyEdit.Remove("title"))

            assertThat(result).isEqualTo(WriteResult.Refused(PropertySheet.CHANGED))
            assertThat(files.readText(vaultId, path)).isEqualTo("---\ntitle: changed\n---\nbody\n")
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a restore is an ordinary write, and the same text again is no commit`() =
        runTest {
            val path = "Work/Plan.md"
            files.write(vaultId, path, "now\n".toByteArray())
            transport.content = "now\n"

            assertThat(writes.restore(vaultId, path, "0123456789abcdef", "then\n")).isEqualTo(WriteResult.Pushed)

            assertThat(transport.content).isEqualTo("then\n")
            assertThat(files.readText(vaultId, path)).isEqualTo("then\n")
            assertThat(transport.messages.single()).isEqualTo("docs: restore Plan as of 0123456")
            assertThat(writes.restore(vaultId, path, "0123456789abcdef", "then\n")).isEqualTo(WriteResult.Unchanged)
        }

    /** `aSaveOnThePhoneRefusesAChangedFile` of `look.md` in daftar-linux's `docs/specs/`. */
    @Test
    fun aSaveOnThePhoneRefusesAChangedFile() =
        runTest {
            val path = "Work/Plan.md"
            // The editor opened `a`, and the file is now `b`.
            files.write(vaultId, path, "b".toByteArray())
            transport.content = "b"

            val refused = writes.edit(vaultId, path, opened = "a", text = "c")

            assertThat(refused).isInstanceOf(WriteResult.Refused::class.java)
            assertThat((refused as WriteResult.Refused).changed).isTrue()
            assertThat(files.readText(vaultId, path)).isEqualTo("b")
            assertThat(transport.content).isEqualTo("b")
            assertThat(transport.messages).isEmpty()
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun `a save from the editor is one commit, and the same text again is none`() =
        runTest {
            val path = "Work/Plan.md"
            files.write(vaultId, path, "a".toByteArray())
            transport.content = "a"

            assertThat(writes.edit(vaultId, path, opened = "a", text = "c")).isEqualTo(WriteResult.Pushed)

            assertThat(transport.content).isEqualTo("c")
            assertThat(files.readText(vaultId, path)).isEqualTo("c")
            assertThat(transport.messages.single()).isEqualTo("docs: edit Plan")
            assertThat(writes.edit(vaultId, path, opened = "a", text = "c")).isEqualTo(WriteResult.Unchanged)
        }

    @Test
    fun `a task's work fields are indexed, and a status on hold writes whom it waits for`() =
        runTest {
            val path = "Tasks/Home.md"
            val task =
                seedTask(path, "## Home\n\n- [ ] call the bank [epic:: [[Move]]] 🆔 hu-k3f9 ⛔ a1, b2 🛫 2026-11-30\n")
            val stored =
                database
                    .taskDao()
                    .work(vaultId)
                    .first()
                    .single()
            assertThat(stored.text).isEqualTo("call the bank")
            assertThat(stored.epic).isEqualTo("[[Move]]")
            assertThat(stored.taskId).isEqualTo("hu-k3f9")
            assertThat(stored.dependsOn).isEqualTo("a1,b2")
            assertThat(stored.start).isEqualTo("2026-11-30")

            assertThat(writes.setTaskStatus(task, 'w', waiting = "Amir")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content)
                .isEqualTo(
                    "## Home\n\n- [w] call the bank [waiting:: Amir] [epic:: [[Move]]] 🆔 hu-k3f9 ⛔ a1, b2 🛫 2026-11-30\n",
                )
            assertThat(
                database
                    .taskDao()
                    .work(vaultId)
                    .first()
                    .single()
                    .waiting,
            ).isEqualTo("Amir")
        }

    @Test
    fun `fields set offline are queued as themselves, and land after the note grew above it`() =
        runTest {
            val path = "Tasks/Home.md"
            val task = seedTask(path, "## Home\n\n- [ ] call the bank 📅 2026-12-05\n")
            transport.offline = true
            val fields = mapOf("waiting" to "Arian", "epic" to "[[E]]")
            assertThat(writes.setTaskFields(task, fields)).isInstanceOf(WriteResult.Queued::class.java)
            assertThat(
                database
                    .pendingEditDao()
                    .all()
                    .single()
                    .kind,
            ).isEqualTo(EditKind.SET_FIELDS.name)

            transport.offline = false
            transport.content = "## Home\n\nWritten at the desk.\n\n- [ ] call the bank 📅 2026-12-05\n"
            assertThat(writes.flush()).isEqualTo(1)
            assertThat(transport.content).isEqualTo(
                "## Home\n\nWritten at the desk.\n\n- [ ] call the bank [waiting:: Arian] [epic:: [[E]]] 📅 2026-12-05\n",
            )
        }

    @Test
    fun `a dependency in one note gives the blocker its ID in the same write, and is taken away again`() =
        runTest {
            val path = "Tasks/Home.md"
            seedTask(path, "## Home\n\n- [ ] A ⏳ 2026-12-02\n- [x] done\n")
            files.write(vaultId, path, "## Home\n\n- [ ] A ⏳ 2026-12-02\n- [ ] B 📅 2026-12-05\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-two")))
            transport.content = files.readText(vaultId, path)
            val (a, b) =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .sortedBy { it.line }

            assertThat(writes.blockTask(b, a, newId = "hu-k3f9")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content)
                .isEqualTo("## Home\n\n- [ ] A 🆔 hu-k3f9 ⏳ 2026-12-02\n- [ ] B ⛔ hu-k3f9 📅 2026-12-05\n")
            assertThat(transport.messages).hasSize(1)
            assertThat(writes.blockTask(a, a, "x")).isInstanceOf(WriteResult.Refused::class.java)

            val blocked =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .single { it.text == "B" }
            assertThat(writes.unblockTask(blocked, "hu-k3f9")).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content)
                .isEqualTo("## Home\n\n- [ ] A 🆔 hu-k3f9 ⏳ 2026-12-02\n- [ ] B 📅 2026-12-05\n")
            val holder =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .single { it.text == "A" }
            assertThat(writes.addTaskId(holder, "zz")).isEqualTo(WriteResult.Unchanged)
        }

    @Test
    fun `words after a blocked mark are the task's text, and taking them away as a blocker changes nothing`() =
        runTest {
            val path = "Tasks/Spaced.md"
            files.write(vaultId, path, "- [ ] B ⛔ a1 b2 ⏳ 2026-12-05\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-spaced")))
            transport.content = files.readText(vaultId, path)
            val blocked =
                database
                    .taskDao()
                    .open(vaultId)
                    .first()
                    .single { it.text == "B ⛔ a1 b2" }

            // An ID holds no space (`work-items.md`, section 3.2), so this is a sentence and not a list.
            writes.unblockTask(blocked, "a1 b2")
            assertThat(transport.content).isEqualTo("- [ ] B ⛔ a1 b2 ⏳ 2026-12-05\n")
        }

    @Test
    fun `a dependency across notes waits on the ID the blocker has on disk, and gives one only when it has none`() =
        runTest {
            val a = "Tasks/A.md"
            val b = "Tasks/B.md"
            files.write(vaultId, a, "- [ ] A ⏳ 2026-12-02\n".toByteArray())
            files.write(vaultId, b, "- [ ] B 📅 2026-12-05\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(a, "sha-a"), PathAndSha(b, "sha-b")))
            val rows = database.taskDao().open(vaultId).first()
            val blocker = rows.single { it.text == "A" }
            val blocked = rows.single { it.text == "B" }
            transport.offline = true

            // An ID written at the desk since the index read the note is the blocker's.
            files.write(vaultId, a, "- [ ] A 🆔 desk1 ⏳ 2026-12-02\n".toByteArray())
            assertThat(writes.blockTask(blocked, blocker, newId = "hu-k3f9"))
                .isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, a)).isEqualTo("- [ ] A 🆔 desk1 ⏳ 2026-12-02\n")
            assertThat(files.readText(vaultId, b)).isEqualTo("- [ ] B ⛔ desk1 📅 2026-12-05\n")

            // With none, it gets the new one first, and the task waits on that.
            files.write(vaultId, a, "- [ ] A ⏳ 2026-12-02\n".toByteArray())
            files.write(vaultId, b, "- [ ] B 📅 2026-12-05\n".toByteArray())
            assertThat(writes.blockTask(blocked, blocker, newId = "hu-k3f9"))
                .isInstanceOf(WriteResult.Queued::class.java)
            assertThat(files.readText(vaultId, a)).isEqualTo("- [ ] A 🆔 hu-k3f9 ⏳ 2026-12-02\n")
            assertThat(files.readText(vaultId, b)).isEqualTo("- [ ] B ⛔ hu-k3f9 📅 2026-12-05\n")

            // A 🆔 that is no ID is refused, and nothing is made to wait on it.
            files.write(vaultId, a, "- [ ] A 🆔 a.b ⏳ 2026-12-02\n".toByteArray())
            files.write(vaultId, b, "- [ ] B 📅 2026-12-05\n".toByteArray())
            assertThat(writes.blockTask(blocked, blocker, newId = "hu-k3f9"))
                .isInstanceOf(WriteResult.Refused::class.java)
            assertThat(files.readText(vaultId, b)).isEqualTo("- [ ] B 📅 2026-12-05\n")
        }

    @Test
    fun `an epic moved on its board changes its status line, and a stale move is refused`() =
        runTest {
            val path = "Epics/Move.md"
            files.write(vaultId, path, "---\ntype: epic\nstatus: \"active\"\n---\n# Move\n".toByteArray())
            indexer.indexAll(vaultId, listOf(PathAndSha(path, "sha-epic")))
            transport.content = files.readText(vaultId, path)
            val epic = database.noteDao().byPath(vaultId, path)!!
            assertThat(epic.epic).isTrue()
            assertThat(epic.epicStatus).isEqualTo("active")
            val statuses = listOf("backlog", "planned", "active", "done", "dropped")

            assertThat(writes.setEpicStatus(vaultId, path, "active", "done", statuses)).isEqualTo(WriteResult.Pushed)
            assertThat(transport.content).isEqualTo("---\ntype: epic\nstatus: \"done\"\n---\n# Move\n")
            assertThat(database.noteDao().byPath(vaultId, path)!!.epicStatus).isEqualTo("done")
            assertThat(writes.setEpicStatus(vaultId, path, "active", "planned", statuses))
                .isInstanceOf(WriteResult.Refused::class.java)
        }
}

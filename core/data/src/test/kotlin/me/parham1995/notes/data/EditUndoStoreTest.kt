package me.parham1995.notes.data

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.VaultEntity
import me.parham1995.notes.markdown.EditUndo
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
import java.io.IOException

/**
 * Undo on the phone (`redesign.md` in daftar-linux's `docs/specs/`, section
 * 17.9, tests 52 and 53): the Mac's `EditUndoStoreTests` ported by name to
 * [VaultWriteRepository], on a temporary vault and a writer that keeps the
 * repository's file in memory. The phone's editor replaces the note's
 * page, so no Undo is offered while it holds unsaved text;
 * `theEditorsSaveBeforeAnUndo` is the case of an editor's save that was
 * queued after the edit to take back.
 */
@RunWith(RobolectricTestRunner::class)
class EditUndoStoreTest {
    private lateinit var database: NotesDatabase
    private lateinit var files: VaultFileStore
    private lateinit var writes: VaultWriteRepository
    private lateinit var transport: Writer
    private lateinit var indexer: VaultIndexer
    private val pullOnly = mutableSetOf<Long>()

    private val vaultId = 1L
    private val path = "Tasks/Plan.md"

    private class Writer : VaultWriter {
        var content: String? = null
        var offline = false
        val messages = mutableListOf<String>()

        override suspend fun canPush(): Boolean = true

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
            val settings = SettingsStore(context)
            transport = Writer()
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
            database.vaultDao().insert(VaultEntity(id = vaultId, owner = "o", repo = "v", name = "v", canWrite = true))
            settings.setAuthor("A Person", "person@example.com")
            writes =
                VaultWriteRepository(
                    settings = settings,
                    vaults = database.vaultDao(),
                    pending = database.pendingEditDao(),
                    blobs = database.blobDao(),
                    files = files,
                    indexer = indexer,
                    transports = transports,
                    log = SyncLog(database.syncLogDao()),
                    gate = VaultGate(),
                    readOnly =
                        object : ReadOnlyRules {
                            override val readOnly: Flow<Set<Long>> = flowOf(emptySet())

                            override suspend fun isReadOnly(vaultId: Long) = vaultId in pullOnly
                        },
                )
        }

    @After
    fun tearDown() =
        runTest {
            database.close()
            files.clear()
        }

    private suspend fun seed(
        text: String,
        at: String = path,
    ) {
        files.write(vaultId, at, text.toByteArray())
        indexer.indexAll(vaultId, listOf(PathAndSha(at, "sha-$at")))
        transport.content = text
    }

    private suspend fun task(text: String): TaskRow =
        database
            .taskDao()
            .open(vaultId)
            .first()
            .first { it.text == text }

    private val note = "## Plan\n\n- [ ] Book the train 📅 2026-10-26\n- [ ] Pay the rent\n"

    @Test
    fun eachEditOutsideAnEditorIsTakenBack() =
        runTest {
            val edits: List<suspend () -> Unit> =
                listOf(
                    { writes.completeTask(task("Book the train")) },
                    { writes.setTaskStatus(task("Book the train"), '/') },
                    { writes.rescheduleTask(task("Book the train"), "2026-12-04") },
                    {
                        writes.rescheduleTask(
                            task("Book the train"),
                            "2026-12-05",
                            what = EditUndo.What.Move("2026-12-05"),
                        )
                    },
                    { writes.setTaskFields(task("Book the train"), mapOf("waiting" to "Sara")) },
                    { writes.addTask(vaultId, path, "Plan", "Call the bank", null, null) },
                    { writes.sortTasks(vaultId, path) },
                )
            edits.forEach { edit ->
                seed(if (edit === edits[6]) "- [ ] one\n- [x] two ✅ 2026-10-20\n" else note)
                val before = transport.content
                edit()
                assertThat(transport.content).isNotEqualTo(before)
                assertThat(writes.undo(vaultId)?.failed).isFalse()
                assertThat(transport.content).isEqualTo(before)
                assertThat(files.readText(vaultId, path)).isEqualTo(before)
            }
            val epic = "---\ntype: epic\nstatus: active\n---\n# Pathinnova\n"
            seed(epic, "Pathinnova.md")
            writes.setEpicStatus(vaultId, "Pathinnova.md", "active", "done", listOf("active", "done"))
            assertThat(
                writes.undos.newest.value
                    ?.receipt
                    ?.said,
            ).isEqualTo("Moved Pathinnova to Done.")
            assertThat(writes.undo(vaultId)?.said).isEqualTo("Undid Move Epic")
            assertThat(transport.content).isEqualTo(epic)
            assertThat(transport.messages.last()).isEqualTo("docs: undo move of Pathinnova")
        }

    @Test
    fun severalEditsAreTakenBackLastFirst() =
        runTest {
            seed(note)
            writes.completeTask(task("Book the train"))
            writes.completeTask(task("Pay the rent"))
            assertThat(
                writes.undos.newest.value
                    ?.receipt
                    ?.said,
            ).isEqualTo("Completed: Pay the rent")
            writes.undo(vaultId)
            assertThat(transport.content).contains("- [ ] Pay the rent")
            assertThat(transport.content).contains("- [x] Book the train")
            writes.undo(vaultId)
            assertThat(transport.content).isEqualTo(note)
            assertThat(writes.undo(vaultId)).isNull()
        }

    @Test
    fun noMoreEditsAreKeptThanTheDepth() =
        runTest {
            seed((1..31).joinToString("") { "- [ ] task $it\n" })
            (1..31).forEach { writes.completeTask(task("task $it")) }
            assertThat(writes.undos.size).isEqualTo(EditUndos.DEPTH)
        }

    @Test
    fun anEditThatFailedLeavesNothingToTakeBack() =
        runTest {
            seed(note)
            val gone = task("Book the train")
            files.write(vaultId, path, "- [ ] something else\n".toByteArray())
            assertThat(writes.completeTask(gone)).isInstanceOf(WriteResult.Refused::class.java)
            assertThat(writes.undos.newest.value).isNull()
        }

    @Test
    fun theEditorsSaveBeforeAnUndo() =
        runTest {
            seed(note)
            transport.offline = true
            writes.completeTask(task("Book the train"))
            val ticked = files.readText(vaultId, path)!!
            val typed = ticked + "\nWritten in the editor.\n"
            writes.edit(vaultId, path, ticked, typed)
            // The tick is still queued, but the editor's save was made on top of it: both stay.
            assertThat(writes.undo(vaultId)?.failed).isFalse()
            val queued = database.pendingEditDao().all().map { it.kind }
            assertThat(
                queued,
            ).containsExactly(EditKind.SET_STATUS.name, EditKind.EDIT.name, EditKind.UNDO_LINES.name).inOrder()
            assertThat(files.readText(vaultId, path)).isEqualTo(note + "\nWritten in the editor.\n")
            transport.offline = false
            writes.flush()
            assertThat(transport.content).isEqualTo(note + "\nWritten in the editor.\n")
            assertThat(database.pendingEditDao().all()).isEmpty()
        }

    @Test
    fun aReadOnlyVaultIsNotWritten() =
        runTest {
            seed(note)
            writes.completeTask(task("Book the train"))
            val after = transport.content
            pullOnly += vaultId
            assertThat(writes.undo(vaultId)?.failed).isTrue()
            assertThat(transport.content).isEqualTo(after)
        }

    @Test
    fun aNoteThatWentIsNotMadeAgain() =
        runTest {
            seed(note)
            writes.completeTask(task("Book the train"))
            files.delete(vaultId, path)
            val outcome = writes.undo(vaultId)!!
            assertThat(outcome.failed).isTrue()
            assertThat(outcome.said).isEqualTo("Plan is not there any more; nothing was undone.")
            assertThat(files.readText(vaultId, path)).isNull()
        }

    @Test
    fun aVaultLeftLeavesNothingToTakeBack() =
        runTest {
            seed(note)
            writes.completeTask(task("Book the train"))
            assertThat(writes.undo(2L)).isNull()
            assertThat(writes.undo(vaultId)).isNull()

            // Switching to another vault and back: what was done before the switch stays done.
            database.vaultDao().insert(VaultEntity(id = 2L, owner = "o", repo = "w", name = "w", canWrite = true))
            val vaults =
                VaultRepository(
                    notes = database.noteDao(),
                    links = database.linkDao(),
                    headings = database.headingDao(),
                    files = files,
                    search = SearchIndex(database),
                    tasks = database.taskDao(),
                    blobs = database.blobDao(),
                    vaults = database.vaultDao(),
                    settings = SettingsStore(ApplicationProvider.getApplicationContext()),
                    tags = database.tagDao(),
                    aliases = database.aliasDao(),
                    hidden = testHiddenFiles(database, files),
                    undos = writes.undos,
                )
            vaults.setActiveVault(vaultId)
            writes.completeTask(task("Pay the rent"))
            vaults.setActiveVault(2L)
            vaults.setActiveVault(vaultId)
            assertThat(writes.undo(vaultId)).isNull()
        }

    @Test
    fun aNoteChangedSinceIsLeftAsItIs() =
        runTest {
            seed(note)
            writes.completeTask(task("Book the train"))
            val other = "A line written elsewhere\n" + files.readText(vaultId, path)
            files.write(vaultId, path, other.toByteArray())
            val outcome = writes.undo(vaultId)!!
            assertThat(outcome.said).isEqualTo("Plan changed since; nothing was undone.")
            assertThat(files.readText(vaultId, path)).isEqualTo(other)
            assertThat(writes.undos.newest.value).isNull()
        }

    @Test
    fun anUndoOfAQueuedEditSendsNothing() =
        runTest {
            seed(note)
            transport.offline = true
            writes.completeTask(task("Book the train"))
            assertThat(database.pendingEditDao().all()).hasSize(1)
            assertThat(writes.undo(vaultId)?.failed).isFalse()
            assertThat(database.pendingEditDao().all()).isEmpty()
            assertThat(files.readText(vaultId, path)).isEqualTo(note)

            transport.offline = false
            writes.completeTask(task("Book the train"))
            transport.offline = true
            writes.undo(vaultId)
            val queued = database.pendingEditDao().all().single()
            assertThat(queued.kind).isEqualTo(EditKind.UNDO_LINES.name)
            assertThat(queued.anchor)
                .isEqualTo("2" + EditKind.PART + "- [x] Book the train 📅 2026-10-26 ✅ " + java.time.LocalDate.now())
            transport.offline = false
            writes.flush()
            assertThat(transport.content).isEqualTo(note)
            assertThat(transport.messages.last()).isEqualTo("docs(tasks): undo \"Book the train\"")
        }
}

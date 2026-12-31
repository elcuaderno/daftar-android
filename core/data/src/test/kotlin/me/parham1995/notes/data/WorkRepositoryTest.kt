package me.parham1995.notes.data

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.VaultEntity
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import kotlin.random.Random

/**
 * A vault's work items as the index gives them: the tasks with their epics
 * and dependencies, the vault's own statuses and `[work]` settings, and a new
 * ID that no task of the vault has.
 */
@RunWith(RobolectricTestRunner::class)
class WorkRepositoryTest {
    private lateinit var database: NotesDatabase
    private lateinit var files: VaultFileStore
    private lateinit var indexer: VaultIndexer
    private lateinit var work: WorkRepository

    private val vaultId = 1L
    private var shoppingNote: String? = null

    @Before
    fun setUp() =
        runTest {
            val context = ApplicationProvider.getApplicationContext<android.content.Context>()
            database = testDatabase()
            files = VaultFileStore(context)
            val config =
                ObsidianConfigStore(files, database.noteDao(), database.syncStateDao(), SyncLog(database.syncLogDao()))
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
                    statusRules = config,
                )
            work =
                WorkRepository(
                    database.taskDao(),
                    database.noteDao(),
                    database.aliasDao(),
                    config,
                    files,
                    database.blobDao(),
                    shopping = { flowOf(shoppingNote) },
                )
            database.vaultDao().insert(VaultEntity(id = vaultId, owner = "someone", repo = "vault", name = "vault"))
        }

    @After
    fun tearDown() =
        runTest {
            database.close()
            files.clear()
        }

    private suspend fun seed(vararg notes: Pair<String, String>) {
        notes.forEach { (path, text) -> files.write(vaultId, path, text.toByteArray()) }
        val markdown = notes.map { it.first }.filter { it.endsWith(".md") }
        indexer.indexAll(vaultId, markdown.map { PathAndSha(it, "sha-$it") })
    }

    @Test
    fun `the shopping list's items are not ready, and still hold what waits on them`() =
        runTest {
            shoppingNote = "Shopping.md"
            seed(
                "Shopping.md" to "- [ ] Paint 🆔 p1\n",
                "Home.md" to "- [ ] Paint the fence ⛔ p1\n- [ ] Call Sara\n",
            )
            val items = work.work(vaultId).items
            assertThat(
                items
                    .ready(LocalDate.of(2026, 12, 27))
                    .flatMap {
                        it.tasks
                    }.map { items.tasks[it].text },
            ).containsExactly("Call Sara")
            assertThat(items.isBlocked(items.tasks.indexOfFirst { it.text == "Paint the fence" })).isTrue()
        }

    @Test
    fun theWorkOfAVaultComesFromItsIndexStatusesAndSettings() =
        runTest {
            seed(
                ".daftar.toml" to
                    "[tasks.statuses.waiting]\nsymbol = \"w\"\nname = \"Waiting\"\ntype = \"ON_HOLD\"\n\n" +
                    "[work]\nepic_statuses = [\"idea\", \"doing\", \"shipped\"]\nepic_closed = [\"shipped\"]\n",
                "Epics/Launch.md" to "---\ntype: epic\nstatus: doing\ntarget: 2026-12-20\naliases: [Go Live]\n---\n",
                "Tasks/Work.md" to
                    "---\nprefix: WK\n---\n## [[Launch]]\n\n- [ ] write the post 🆔 wk-a1\n    - [ ] pick a title\n" +
                    "- [w] get the logo [waiting:: [[People/Amir|Amir]]]\n\n## Other\n\n- [ ] publish [epic:: Go Live] ⛔ wk-a1\n",
            )
            val vault = work.work(vaultId)
            val items = vault.items

            fun named(text: String) = items.tasks.indexOfFirst { it.text == text }

            assertThat(items.epics.keys).containsExactly("Epics/Launch.md")
            val launch = items.epics.getValue("Epics/Launch.md")
            assertThat(launch.status).isEqualTo("doing")
            assertThat(launch.target).isEqualTo(LocalDate.of(2026, 12, 20))
            assertThat(
                listOf("write the post", "pick a title", "get the logo", "publish").map { items.epic(named(it))?.name },
            ).containsExactly("Launch", "Launch", "Launch", "Launch")
            assertThat(items.isBlocked(named("publish"))).isTrue()
            assertThat(items.progress("Epics/Launch.md").waiting).isEqualTo(1)
            assertThat(items.board().closed.map { it.status }).containsExactly("shipped")
            assertThat(items.waiting().single().who).isEqualTo("Amir")
            // A row shows whom by the link's text; asking again starts from the link as written.
            val logo = vault.marks(items.tasks[named("get the logo")].key)!!
            assertThat(logo.waiting).isEqualTo("Amir")
            assertThat(logo.waitingValue).isEqualTo("[[People/Amir|Amir]]")
            assertThat(vault.row(named("publish"))?.notePath).isEqualTo("Tasks/Work.md")
            assertThat(vault.noteIds.keys).containsExactly("Epics/Launch.md")

            // A new ID takes the note's prefix and is none a task has.
            val draws = ArrayDeque(listOf(0, 1, 2, 3))
            val random =
                object : Random() {
                    override fun nextBits(bitCount: Int) = 0

                    override fun nextInt(until: Int) = draws.removeFirstOrNull() ?: 4
                }
            assertThat(work.newId(vaultId, "Tasks/Work.md", random)).isEqualTo("wk-2345")
        }

    @Test
    fun anEpicsLogoIsItsFolderOrAParentFolders() {
        val logos = mapOf("Companies/Acme" to "Companies/Acme/logo.svg", "" to "logo.png")
        assertThat(logoOf("Companies/Acme/Epics/Launch.md", logos)).isEqualTo("Companies/Acme/logo.svg")
        assertThat(logoOf("Other/Launch.md", logos)).isEqualTo("logo.png")
        assertThat(logoOf("Other/Launch.md", emptyMap())).isNull()
    }

    @Test
    fun aFormIsFoundAgainAfterItsNoteIsIndexedAgain() =
        runTest {
            seed("Tasks/Work.md" to "- [ ] intro\n- [ ] release ⏳ 2026-12-02\n")
            val before = work.work(vaultId)
            val row = before.rows.values.single { it.text == "release" }
            val at = TaskAt(vaultId, row.notePath, row.line, row.text)
            assertThat(before.form(at)?.task?.id).isEqualTo(row.id)

            // Add ID wrote the note: it is indexed again, and its tasks get new ids.
            seed("Tasks/Work.md" to "- [ ] intro\n- [ ] release 🆔 hu-k3f9 ⏳ 2026-12-02\n")
            val after = work.work(vaultId)
            assertThat(after.form(row.id)).isNull()
            assertThat(after.form(at)?.id).isEqualTo("hu-k3f9")
            assertThat(after.form(at.copy(vaultId = 2))).isNull()
        }

    @Test
    fun theWorkIsBuiltAgainOnlyWhenItsTasksChange() =
        runTest {
            seed("Tasks/Work.md" to "- [ ] one\n")
            val note = database.noteDao().byPath(vaultId, "Tasks/Work.md")!!
            val built = mutableListOf<VaultWork>()
            val collecting = backgroundScope.launch(Dispatchers.Default) { work.work(flowOf(vaultId)).toList(built) }

            suspend fun settle() = withContext(Dispatchers.Default) { delay(SETTLE_MS) }
            settle()
            assertThat(built).hasSize(1)

            // The reader keeps its place in the note: the tasks are the same.
            database.noteDao().rememberScroll(note.id, 3)
            settle()
            assertThat(built).hasSize(1)

            seed("Tasks/Work.md" to "- [ ] one\n- [ ] two\n")
            settle()
            assertThat(
                built
                    .last()
                    .items.tasks
                    .map { it.text },
            ).containsExactly("one", "two")
            assertThat(built).hasSize(2)
            collecting.cancel()
        }

    private companion object {
        /** Long enough for Room to see a write and the flow to answer it. */
        const val SETTLE_MS = 500L
    }
}

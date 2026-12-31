package me.parham1995.notes.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.VaultEntity
import me.parham1995.notes.markdown.ParsedTask
import me.parham1995.notes.markdown.VaultEdits
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/** The trackers, the marked days and the shopping list of a vault, from real files; every fixture is made up. */
@RunWith(RobolectricTestRunner::class)
class LifeRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2026, 12, 27)
    private lateinit var database: NotesDatabase
    private lateinit var files: VaultFileStore
    private lateinit var indexer: VaultIndexer
    private lateinit var life: LifeRepository
    private val unwritten = UnwrittenEdits()

    @Before
    fun setUp() =
        runTest {
            context.settingsDataStore.edit { it.clear() }
            database = testDatabase()
            files = VaultFileStore(context)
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
            life =
                LifeRepository(
                    files,
                    database.blobDao(),
                    database.dateDao(),
                    VaultConfigStore(files, database.vaultDao()),
                    SettingsStore(context),
                    TaskStatusRules.DEFAULT,
                    unwritten,
                )
        }

    @After
    fun tearDown() =
        runTest {
            database.close()
            files.clear()
        }

    private suspend fun vault(
        id: Long,
        toml: String,
        vararg notes: Pair<String, String>,
    ) {
        database.vaultDao().insert(VaultEntity(id = id, owner = "someone", repo = "garden$id", name = "Garden $id"))
        files.write(id, ".daftar.toml", toml.toByteArray())
        notes.forEach { (path, text) -> files.write(id, path, text.toByteArray()) }
        indexer.indexAll(id, notes.map { (path, _) -> PathAndSha(path, "sha-$path") })
    }

    @Test
    fun `the trackers are read with their notes`() =
        runTest {
            vault(
                1,
                "[trackers.walk]\nnote = \"Walks.md\"\nkind = \"check\"\nline = \"- {date:YYYY-MM-DD}\"\n" +
                    "days = [\"sun\", \"sat\"]\n",
                "Walks.md" to "- 2026-12-26\n- 2026-12-20\n- 2026-12-23\n",
            )
            val log = life.trackers(flowOf(1L), flowOf(today)).first().single()
            assertThat(log.on(today)).isNull()
            assertThat(log.before(today)?.day).isEqualTo(LocalDate.of(2026, 12, 26))
            // Of the last seven Saturdays and Sundays; Wednesday is an entry it was not asked for.
            assertThat(log.kept(today)).isEqualTo(2)
            assertThat(life.trackers(2L, today)).isEmpty()
        }

    @Test
    fun `the marked days are one vault's, by its shown notes`() =
        runTest {
            vault(
                1,
                "[ahead]\nmonths = 1\n",
                "Papers.md" to "# Papers\n\n## Card\n\nNumber X123 [expires:: 2027-01-10]\n",
                "Later.md" to "[expires:: 2027-06-01 Lease]\n",
                "CLAUDE.md" to "[expires:: 2027-01-01 An example]\n",
            )
            vault(2, "", "Other.md" to "[expires:: 2027-01-02 Another's]\n")

            val ahead = life.ahead(flowOf(1L), flowOf(today)).first()
            assertThat(ahead.ahead.map { it.label }).containsExactly("Card · Papers")
            assertThat(ahead.ahead.single().line).isEqualTo(4)
            assertThat(ahead.ahead.single().section).isEqualTo("Card")
            assertThat(life.marked(1L)).hasSize(2)

            // The note goes, and its days with it.
            indexer.indexChanged(1L, changed = emptyList(), removed = listOf("Papers.md"))
            assertThat(life.marked(1L).map { it.field.label }).containsExactly("Lease")
        }

    @Test
    fun `the shopping list is the note the vault names`() =
        runTest {
            vault(
                1,
                "[shopping]\nnote = \"Shopping.md\"\n",
                "Shopping.md" to "- [ ] Bread\n- [x] Milk ✅ 2026-12-01\n",
            )
            vault(2, "")
            val list = checkNotNull(life.shopping(flowOf(1L)).first())
            assertThat(list.toBuy.map { it.text }).containsExactly("Bread")
            assertThat(list.before).containsExactly("Milk")
            assertThat(life.shopping(flowOf(2L)).first()).isNull()
        }

    private val shop = "## Food\n\n- [ ] Bread ➕ 2026-12-20\n- [x] Milk ✅ 2026-12-01\n\n## House\n\n- [ ] Lamp\n"

    @Test
    fun `the shopping list names its sections, and what adding would find`() =
        runTest {
            vault(1, "[shopping]\nnote = \"Shopping.md\"\n", "Shopping.md" to shop)
            vault(2, "")

            val list = checkNotNull(life.shopping(1L))
            assertThat(list).isEqualTo(life.shopping(flowOf(1L)).first())
            assertThat(list.sections).containsExactly("Food", "House").inOrder()
            assertThat(list.offered).isEqualTo("Food")

            val look = checkNotNull(life.look(1L, listOf("Eggs", "lamp", "Bread"), "House"))
            assertThat(look.new).containsExactly("Eggs")
            assertThat(look.here).containsExactly("lamp" to "House")
            assertThat(look.elsewhere).containsExactly("Bread" to "Food")

            assertThat(life.shopping(2L)).isNull()
            assertThat(life.look(2L, listOf("Eggs"), null)).isNull()
            assertThat(life.of(flowOf(1L)).first()).isEqualTo("Shopping.md")
            assertThat(life.of(flowOf(2L)).first()).isNull()
        }

    @Test
    fun `the shopping list shows an edit that is queued and not written yet`() =
        runTest {
            vault(1, "[shopping]\nnote = \"Shopping.md\"\n", "Shopping.md" to shop)
            val seen = Channel<List<String>>(Channel.UNLIMITED)
            val reading = launch { life.shopping(flowOf(1L)).collect { seen.send(it!!.toBuy.map(ParsedTask::text)) } }
            assertThat(seen.receive()).containsExactly("Bread", "Lamp").inOrder()

            val tick = VaultEdits.setStatus(2, "Bread", 'x', "2026-12-27")
            unwritten.add(UnwrittenEdit(7, vaultId = 1, path = "Shopping.md", transform = tick))
            assertThat(seen.receive()).containsExactly("Lamp")
            assertThat(checkNotNull(life.look(1L, listOf("Bread"), null)).new).containsExactly("Bread")

            unwritten.remove(7)
            assertThat(seen.receive()).containsExactly("Bread", "Lamp").inOrder()
            reading.cancel()
        }
}

package me.parham1995.notes.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.database.NoteEntity
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.VaultEntity
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime

/** Tonight's note of a vault, picked from real files; every fixture is made up. */
@RunWith(RobolectricTestRunner::class)
class TonightsReadsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var database: NotesDatabase
    private lateinit var files: VaultFileStore
    private lateinit var reads: TonightsReads

    private val evening = LocalDateTime.of(2026, 12, 26, 22, 30)

    @Before
    fun setUp() =
        runTest {
            context.settingsDataStore.edit { it.clear() }
            context
                .getSharedPreferences("tonights_read", Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
            database = testDatabase()
            files = VaultFileStore(context)
            reads =
                TonightsReads(
                    context,
                    database.noteDao(),
                    files,
                    VaultConfigStore(files, database.vaultDao()),
                    SettingsStore(context),
                    testHiddenFiles(database, files),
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
        toml: String = "[tonight]\nfolders = [\"Learning\"]\nmin_words = 3\nmax_words = 10\n",
    ) {
        database.vaultDao().insert(VaultEntity(id = id, owner = "someone", repo = "garden$id", name = "Garden $id"))
        files.write(id, ".daftar.toml", toml.toByteArray())
    }

    private suspend fun note(
        vault: Long,
        path: String,
        words: Int = 5,
        hidden: Boolean = false,
    ) {
        val name = path.substringAfterLast('/').removeSuffix(".md")
        files.write(vault, path, "word ".repeat(words).toByteArray())
        database.noteDao().upsert(
            NoteEntity(
                vaultId = vault,
                path = path,
                parent = path.substringBeforeLast('/', ""),
                name = name,
                slug = name.lowercase(),
                title = name,
                blobSha = "s",
                size = 1,
                isFolderNote = false,
                isRtl = false,
                hasMermaid = false,
                hasMath = false,
                indexedAt = 0,
                hidden = hidden,
            ),
        )
    }

    private suspend fun picked(
        vault: Long = 1,
        now: LocalDateTime = evening,
    ) = reads.of(vault, now)?.title

    @Test
    fun `aNoteThatDoesNotFitIsPassedOver, and another goes round`() =
        runTest {
            vault(1)
            // The night's order is C F D E B H A G; C is too short.
            ('A'..'H').forEach { note(1, "Learning/$it.md", words = if (it == 'C') 2 else 5) }

            assertThat(picked()).isEqualTo("F")
            val order =
                List(7) {
                    reads.another(1, evening)
                    picked()
                }
            assertThat(order).containsExactly("D", "E", "B", "H", "A", "G", "F").inOrder()
        }

    @Test
    fun `another holds past midnight, and is over the next night`() =
        runTest {
            vault(1)
            ('A'..'H').forEach { note(1, "Learning/$it.md") }
            reads.another(1, evening)

            assertThat(picked(now = evening.plusHours(3))).isEqualTo("F")
            assertThat(picked(now = evening.plusDays(1))).isEqualTo("H")
        }

    @Test
    fun `a hidden note and one of another vault are never picked`() =
        runTest {
            vault(1)
            vault(2)
            note(1, "Learning/A.md")
            note(1, "Learning/C.md", hidden = true)
            note(1, "Tasks/F.md")
            note(2, "Learning/F.md")

            repeat(3) {
                assertThat(picked()).isEqualTo("A")
                reads.another(1, evening)
            }
            // Asked for in the first vault only.
            assertThat(picked(vault = 2)).isEqualTo("F")
        }

    @Test
    fun `an agents' file is not picked when hidden files are shown`() =
        runTest {
            vault(1)
            SettingsStore(context).setShowHiddenFiles(true)
            note(1, "Learning/CLAUDE.md")

            assertThat(picked()).isNull()
        }

    @Test
    fun `offWithNoFolders, and nothing when no note fits`() =
        runTest {
            vault(1, toml = "")
            vault(2)
            note(1, "Learning/A.md")
            note(2, "Learning/A.md", words = 50)

            assertThat(picked()).isNull()
            assertThat(picked(vault = 2)).isNull()
        }

    @Test
    fun `a note that cannot be read, or is not UTF-8, is passed over`() =
        runTest {
            vault(1)
            // The night's order is C F D E B H A G.
            ('A'..'H').forEach { note(1, "Learning/$it.md") }
            files.write(1, "Learning/C.md", "word ".repeat(5).toByteArray() + 0xE9.toByte())
            check(files.fileFor(1, "Learning/F.md").setReadable(false))

            assertThat(picked()).isEqualTo("D")
        }

    @Test
    fun `the page is told when the night turns over`() =
        runTest {
            vault(1)
            ('A'..'H').forEach { note(1, "Learning/$it.md") }
            var now = LocalDateTime.of(2026, 12, 27, 3, 59)

            val shown =
                reads
                    .observe(flowOf(1L)) { now }
                    .onEach { now = LocalDateTime.of(2026, 12, 27, 4, 0) }
                    .take(2)
                    .toList()

            assertThat(shown.map { it?.title }).containsExactly("C", "H").inOrder()
        }

    @Test
    fun `the page is told of another`() =
        runTest {
            vault(1)
            ('A'..'H').forEach { note(1, "Learning/$it.md") }
            val shown = reads.observe(flowOf(1L))
            val before = shown.first()

            reads.another(1)

            assertThat(before).isNotNull()
            assertThat(shown.first()).isNotEqualTo(before)
        }
}

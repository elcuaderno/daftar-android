package me.parham1995.notes.data

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.TaskRow
import me.parham1995.notes.data.database.VaultEntity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

/**
 * What the digest's notifications say, read back off the notifications
 * built. The extras are what the shade renders, so a line missing here is a
 * line missing on the lock screen.
 */
@RunWith(RobolectricTestRunner::class)
class TaskDigestTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun task(
        text: String,
        note: String = "Apollo",
    ) = TaskRow(
        id = 0,
        noteId = 0,
        text = text,
        state = "UNCHECKED",
        section = "",
        blockIndex = 0,
        line = 0,
        actionableOn = "2026-09-23",
        recurring = null,
        notePath = "Work/$note.md",
        noteTitle = note,
        vaultId = 1,
    )

    @Test
    fun `names each task due today with the note it is in`() {
        val notification =
            dueTodayNotification(context, due = listOf(task("call the bank"), task("water", "Plants")), open = null)

        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("Tasks")
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo("2 due today")
        assertThat(lines(notification)).containsExactly("call the bank · Apollo", "water · Plants").inOrder()
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)).isNull()
    }

    @Test
    fun `a long day is cut short and says by how much`() {
        val due = (1..7).map { task("task $it") }

        val notification = dueTodayNotification(context, due = due, open = null)

        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo("7 due today")
        assertThat(lines(notification)).hasSize(TaskDigestWorker.MAX_LINES)
        assertThat(lines(notification).last()).isEqualTo("task 5 · Apollo")
        assertThat(
            notification.extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT).toString(),
        ).isEqualTo("and 2 more")
    }

    @Test
    fun `overdue is a count and no list`() {
        val notification = overdueNotification(context, overdue = 1, open = null)

        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("Tasks")
        assertThat(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo("1 overdue")
        assertThat(notification.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)).isNull()
    }

    @Test
    fun `each question has its own channel, so either can be silenced alone`() {
        val due = dueTodayNotification(context, due = listOf(task("one")), open = null)
        val overdue = overdueNotification(context, overdue = 4, open = null)

        assertThat(due.channelId).isEqualTo(TaskDigestWorker.DUE_CHANNEL_ID)
        assertThat(overdue.channelId).isEqualTo(TaskDigestWorker.OVERDUE_CHANNEL_ID)
        assertThat(due.channelId).isNotEqualTo(overdue.channelId)
        assertThat(TaskDigestWorker.DUE_NOTIFICATION_ID).isNotEqualTo(TaskDigestWorker.OVERDUE_NOTIFICATION_ID)
    }

    /** The worker's run on two vaults whose notes have the same paths, where the first alone names its shopping list. */
    @Test
    fun `the digest leaves out the shopping list of the vault that names it, with a filter and without`() =
        runTest {
            context.settingsDataStore.edit { it.clear() }
            val database = testDatabase()
            val files = VaultFileStore(context)
            val today = LocalDate.now()
            val list = "- [ ] Eggs 📅 $today\n- [ ] Bread 📅 ${today.minusDays(1)}\n"
            val home = "- [ ] Call Sara 📅 $today\n- [ ] Water the fern 📅 ${today.minusDays(1)}\n"
            listOf(1L, 2L).forEach { id ->
                database.vaultDao().insert(VaultEntity(id = id, owner = "someone", repo = "garden$id", name = "G$id"))
                val notes = listOf("Shopping.md" to list, "Home.md" to home)
                notes.forEach { (path, text) -> files.write(id, path, text.toByteArray()) }
                VaultIndexer(
                    files = files,
                    notes = database.noteDao(),
                    links = database.linkDao(),
                    headings = database.headingDao(),
                    tasks = database.taskDao(),
                    index = database.indexDao(),
                    search = SearchIndex(database),
                    aliases = database.aliasDao(),
                ).indexAll(id, notes.map { (path, _) -> PathAndSha(path, "sha-$path") })
            }
            val alerts = context.getSystemService(NotificationManager::class.java)

            fun said(id: Int) =
                alerts.activeNotifications
                    .single { it.id == id }
                    .notification.extras
                    .getCharSequence(Notification.EXTRA_TEXT)
                    .toString()

            for (filter in listOf("", "\n[notifications]\ndigest_filter = [\"not done\"]\n")) {
                files.write(1, ".daftar.toml", "[shopping]\nnote = \"Shopping.md\"\n$filter".toByteArray())
                val settings = SettingsStore(context, VaultConfigStore(files, database.vaultDao()))
                settings.setTaskDigest(true)
                assertThat(settings.current().taskDigestFilter.isEmpty()).isEqualTo(filter.isEmpty())

                worker(database, files, settings).doWork()

                assertThat(said(TaskDigestWorker.DUE_NOTIFICATION_ID)).isEqualTo("3 due today")
                assertThat(said(TaskDigestWorker.OVERDUE_NOTIFICATION_ID)).isEqualTo("3 overdue")
                alerts.cancelAll()
            }
            context.settingsDataStore.edit { it.clear() }
            database.close()
            files.clear()
        }

    private fun worker(
        database: NotesDatabase,
        files: VaultFileStore,
        settings: SettingsStore,
    ): TaskDigestWorker {
        val config = VaultConfigStore(files, database.vaultDao())
        val statuses =
            ObsidianConfigStore(files, database.noteDao(), database.syncStateDao(), SyncLog(database.syncLogDao()))
        val shopping =
            LifeRepository(files, database.blobDao(), database.dateDao(), config, settings, TaskStatusRules.DEFAULT)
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
                settings = settings,
                tags = database.tagDao(),
                aliases = database.aliasDao(),
                hidden = testHiddenFiles(database, files, settings),
                shopping = shopping,
            )
        val work =
            WorkRepository(
                database.taskDao(),
                database.noteDao(),
                database.aliasDao(),
                statuses,
                files,
                database.blobDao(),
                shopping,
            )
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ) = TaskDigestWorker(appContext, workerParameters, vaults, settings, statuses, work)
            }
        return TestListenableWorkerBuilder<TaskDigestWorker>(context).setWorkerFactory(factory).build()
    }

    private fun lines(notification: Notification): List<String> =
        notification.extras
            .getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            .orEmpty()
            .map { it.toString() }
}

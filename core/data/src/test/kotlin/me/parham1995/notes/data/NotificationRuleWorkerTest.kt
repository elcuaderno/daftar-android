package me.parham1995.notes.data

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.calendar.CalendarExport
import me.parham1995.notes.data.calendar.PhoneCalendars
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.VaultEntity
import me.parham1995.notes.data.git.SshKeyStore
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate

/** A tonight rule's run, from the vault's file to the alert it leaves; every fixture is made up. */
@RunWith(RobolectricTestRunner::class)
class NotificationRuleWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val alerts = context.getSystemService(NotificationManager::class.java)
    private lateinit var database: NotesDatabase
    private lateinit var files: VaultFileStore
    private lateinit var indexer: VaultIndexer
    private lateinit var reads: TonightsReads
    private lateinit var worker: NotificationRuleWorker

    @Before
    fun setUp() =
        runTest {
            context.settingsDataStore.edit { it.clear() }
            listOf("tonights_read", "notification_rules").forEach { name ->
                context
                    .getSharedPreferences(name, Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
            }
            WorkManagerTestInitHelper.initializeTestWorkManager(context)
            // The alert's tap starts from the app's launcher, which a library's test has none of.
            val launcher = ComponentName(context.packageName, "Launcher")
            shadowOf(context.packageManager).run {
                addActivityIfNotPresent(launcher)
                addIntentFilterForActivity(
                    launcher,
                    IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
                )
            }
            database = testDatabase()
            files = VaultFileStore(context)
            worker = worker()
            database.vaultDao().insert(VaultEntity(id = VAULT, owner = "someone", repo = "garden", name = "Garden"))
        }

    @After
    fun tearDown() =
        runTest {
            database.close()
            files.clear()
        }

    /** The worker as Hilt builds it; no vault is set up to sync, so the network is never asked. */
    private fun worker(): NotificationRuleWorker {
        val settings = SettingsStore(context)
        val log = SyncLog(database.syncLogDao())
        val keys = SshKeyStore(context)
        val gate = VaultGate()
        val search = SearchIndex(database)
        val hidden = testHiddenFiles(database, files, settings)
        val config = VaultConfigStore(files, database.vaultDao())
        val statuses = ObsidianConfigStore(files, database.noteDao(), database.syncStateDao(), log)
        indexer =
            VaultIndexer(
                files = files,
                notes = database.noteDao(),
                links = database.linkDao(),
                headings = database.headingDao(),
                tasks = database.taskDao(),
                index = database.indexDao(),
                search = search,
                aliases = database.aliasDao(),
            )
        val transports =
            VaultTransports(
                settings = settings,
                tokens = TokenStore(context),
                files = files,
                sshKeys = keys,
                log = log,
                context = context,
                http = OkHttpClient(),
                vaults = database.vaultDao(),
            )
        val writes =
            VaultWriteRepository(
                settings = settings,
                vaults = database.vaultDao(),
                pending = database.pendingEditDao(),
                blobs = database.blobDao(),
                files = files,
                indexer = indexer,
                transports = transports,
                log = log,
                gate = gate,
            )
        val sync =
            SyncRepository(
                settings = settings,
                tokens = TokenStore(context),
                blobs = database.blobDao(),
                notes = database.noteDao(),
                syncState = database.syncStateDao(),
                vaults = database.vaultDao(),
                sinkProvider = { RoomVaultSink(files, database.blobDao()) },
                indexer = indexer,
                log = log,
                files = files,
                sshKeys = keys,
                pending = database.pendingEditDao(),
                transports = transports,
                writes = writes,
                gate = gate,
                calendarExport = { CalendarExport(settings, PhoneCalendars(context), writes, log) },
                documents =
                    VaultDocuments(context, files, database.vaultDao(), database.noteDao(), AppLock(), settings),
                hidden = hidden,
            )
        val vaults =
            VaultRepository(
                notes = database.noteDao(),
                links = database.linkDao(),
                headings = database.headingDao(),
                files = files,
                search = search,
                tasks = database.taskDao(),
                blobs = database.blobDao(),
                vaults = database.vaultDao(),
                settings = settings,
                tags = database.tagDao(),
                aliases = database.aliasDao(),
                hidden = hidden,
            )
        reads = TonightsReads(context, database.noteDao(), files, config, settings, hidden)
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker =
                    NotificationRuleWorker(
                        context = appContext,
                        params = workerParameters,
                        rules = NotificationRules(appContext, database.vaultDao(), config),
                        settings = settings,
                        files = files,
                        vaults = vaults,
                        sync = sync,
                        scheduler = SyncScheduler(appContext),
                        history = NoteHistoryRepository(database.vaultDao(), transports),
                        tasks = database.taskDao(),
                        statuses = statuses,
                        work =
                            WorkRepository(
                                database.taskDao(),
                                database.noteDao(),
                                database.aliasDao(),
                                statuses,
                                files,
                                database.blobDao(),
                            ),
                        reads = reads,
                        life =
                            LifeRepository(
                                files,
                                database.blobDao(),
                                database.dateDao(),
                                config,
                                settings,
                                statuses,
                            ),
                    )
            }
        return TestListenableWorkerBuilder<NotificationRuleWorker>(context)
            .setInputData(
                workDataOf(NotificationRuleWorker.KEY_VAULT to VAULT, NotificationRuleWorker.KEY_RULE to "read"),
            ).setWorkerFactory(factory)
            .build()
    }

    /** A vault of [paths], five words each, with a tonight rule that may ring at any hour of the day. */
    private suspend fun vault(vararg paths: String) {
        val toml =
            """
            [tonight]
            folders = ["Learning"]
            min_words = 3
            max_words = 10

            [notifications.rules.read]
            tonight = true
            at = "00:00"
            """.trimIndent()
        files.write(VAULT, ".daftar.toml", toml.toByteArray())
        paths.forEach { files.write(VAULT, it, "word ".repeat(5).toByteArray()) }
        indexer.indexAll(VAULT, paths.map { PathAndSha(it, "sha-$it") })
    }

    @Test
    fun `a tonight rule rings with the note the card shows, and a tap opens it`() =
        runTest {
            vault("Learning/Clouds.md", "Learning/Rivers.md", "Learning/Stones.md")
            val first = reads.of(VAULT)
            reads.another(VAULT)
            val shown = checkNotNull(reads.of(VAULT))
            assertThat(shown).isNotEqualTo(first)

            worker.doWork()

            val alert = alerts.activeNotifications.single()
            assertThat(alert.tag).isEqualTo("rule.read")
            val extras = alert.notification.extras
            assertThat(extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("Tonight's read")
            assertThat(extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo("${shown.title} · 1 min")
            val opened = checkNotNull(shadowOf(alert.notification.contentIntent).savedIntent.data)
            assertThat(opened.getQueryParameter("vault")).isEqualTo("Garden")
            assertThat(opened.getQueryParameter("file")).isEqualTo(shown.path)
        }

    @Test
    fun `a tonight rule does not ring when there is no note to name`() =
        runTest {
            vault("Tasks/Garden.md")

            worker.doWork()

            assertThat(alerts.activeNotifications).isEmpty()
        }

    /** A vault with the rule `read` of [kind], any hour of the day, and [notes] by their paths. */
    private suspend fun ruled(
        kind: String,
        vararg notes: Pair<String, String>,
    ) {
        val toml =
            """
            [trackers.weight]
            name = "Weight"
            note = "Body/Weight.md"
            kind = "number"
            line = "- {date:YYYY-MM-DD}: {value} Kg"

            [notifications.rules.read]
            $kind
            at = "00:00"
            """.trimIndent()
        files.write(VAULT, ".daftar.toml", toml.toByteArray())
        notes.forEach { (path, text) -> files.write(VAULT, path, text.toByteArray()) }
        indexer.indexAll(VAULT, notes.map { (path, _) -> PathAndSha(path, "sha-$path") })
    }

    @Test
    fun `a tracker rule rings under the tracker's name while nothing is logged, and a tap opens Trackers`() =
        runTest {
            ruled("tracker = \"weight\"", "Body/Weight.md" to "- 2020-01-01: 80 Kg\n")

            worker.doWork()

            val alert = alerts.activeNotifications.single()
            val extras = alert.notification.extras
            assertThat(extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("Weight")
            assertThat(extras.getCharSequence(Notification.EXTRA_TEXT).toString()).isEqualTo("Nothing logged today.")
            assertThat(shadowOf(alert.notification.contentIntent).savedIntent.dataString)
                .isEqualTo("daftar://open?path=trackers")
        }

    @Test
    fun `a tracker rule does not ring once the day is logged`() =
        runTest {
            ruled("tracker = \"weight\"", "Body/Weight.md" to "- ${LocalDate.now()}: 80 Kg\n")

            worker.doWork()

            assertThat(alerts.activeNotifications).isEmpty()
        }

    @Test
    fun `an ahead rule rings with the marked days, and a tap opens Dates Ahead`() =
        runTest {
            val day = LocalDate.now().plusDays(400)
            ruled("ahead = [\"400\"]", "Papers.md" to "Number X123 [expires:: $day Residence card]\n")

            worker.doWork()

            val alert = alerts.activeNotifications.single()
            val extras = alert.notification.extras
            assertThat(extras.getCharSequence(Notification.EXTRA_TITLE).toString()).isEqualTo("Dates ahead")
            assertThat(extras.getCharSequence(Notification.EXTRA_TEXT).toString())
                .isEqualTo("Residence card in 400 days")
            assertThat(shadowOf(alert.notification.contentIntent).savedIntent.dataString)
                .isEqualTo("daftar://open?path=dates-ahead")
        }

    private companion object {
        const val VAULT = 1L
    }
}

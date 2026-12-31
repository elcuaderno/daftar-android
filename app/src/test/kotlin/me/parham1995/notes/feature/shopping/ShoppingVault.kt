package me.parham1995.notes.feature.shopping

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import me.parham1995.notes.data.HiddenFileStore
import me.parham1995.notes.data.LifeRepository
import me.parham1995.notes.data.SearchIndex
import me.parham1995.notes.data.SettingsStore
import me.parham1995.notes.data.SyncLog
import me.parham1995.notes.data.TaskStatusRules
import me.parham1995.notes.data.TokenStore
import me.parham1995.notes.data.UnwrittenEdits
import me.parham1995.notes.data.VaultConfigStore
import me.parham1995.notes.data.VaultFileStore
import me.parham1995.notes.data.VaultGate
import me.parham1995.notes.data.VaultIndexer
import me.parham1995.notes.data.VaultRepository
import me.parham1995.notes.data.VaultTransports
import me.parham1995.notes.data.VaultWriteRepository
import me.parham1995.notes.data.database.NotesDatabase
import me.parham1995.notes.data.database.VaultEntity
import me.parham1995.notes.data.git.SshKeyStore
import me.parham1995.notes.sync.Author
import me.parham1995.notes.sync.TextEdit
import me.parham1995.notes.sync.VaultWriter
import me.parham1995.notes.sync.WriteOutcome
import okhttp3.OkHttpClient
import java.io.IOException

/** Vaults with a shopping note on real files, and a repository in memory in place of the network. */
internal class ShoppingVault {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database =
        Room
            .inMemoryDatabaseBuilder(context, NotesDatabase::class.java)
            .setDriver(BundledSQLiteDriver())
            .addCallback(
                object : RoomDatabase.Callback() {
                    override fun onCreate(connection: SQLiteConnection) = NotesDatabase.ensureSearchIndex(connection)
                },
            ).build()
    private val files = VaultFileStore(context)
    private val log = SyncLog(database.syncLogDao())
    private val unwritten = UnwrittenEdits()
    val settings = SettingsStore(context)
    val remote = Remote()

    val writes =
        VaultWriteRepository(
            settings = settings,
            vaults = database.vaultDao(),
            pending = database.pendingEditDao(),
            blobs = database.blobDao(),
            files = files,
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
                ),
            transports =
                object : VaultTransports(
                    settings = settings,
                    tokens = TokenStore(context),
                    files = files,
                    sshKeys = SshKeyStore(context),
                    log = log,
                    context = context,
                    http = OkHttpClient(),
                    vaults = database.vaultDao(),
                ) {
                    override suspend fun writer(vault: VaultEntity) = remote
                },
            log = log,
            gate = VaultGate(),
            unwritten = unwritten,
        )

    val life =
        LifeRepository(
            files,
            database.blobDao(),
            database.dateDao(),
            VaultConfigStore(files, database.vaultDao()),
            settings,
            TaskStatusRules.DEFAULT,
            unwritten,
        )

    val repository =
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
            hidden =
                HiddenFileStore(
                    settings = settings,
                    files = files,
                    notes = database.noteDao(),
                    vaults = database.vaultDao(),
                    blobs = database.blobDao(),
                    log = log,
                ),
        )

    /** A vault whose shopping note holds [text]; null for one that names none. */
    suspend fun add(
        id: Long,
        text: String?,
        canWrite: Boolean = true,
    ) {
        settings.setAuthor("A Person", "person@example.com")
        if (text != null) {
            files.write(id, ".daftar.toml", "[shopping]\nnote = \"$NOTE\"\n".toByteArray())
            files.write(id, NOTE, text.toByteArray())
            remote.content = text
        }
        database.vaultDao().insert(
            VaultEntity(id = id, owner = "someone", repo = "garden$id", name = "Garden $id", canWrite = canWrite),
        )
    }

    suspend fun note(id: Long = 1): String? = files.readText(id, NOTE)

    suspend fun close() {
        database.close()
        files.clear()
    }

    /** A writer that keeps the note in memory. */
    class Remote : VaultWriter {
        var content: String? = null
        var offline = false
        val messages = mutableListOf<String>()

        /** What happens in the seconds the next push takes, once. */
        var during: (() -> Unit)? = null

        override suspend fun canPush() = true

        override suspend fun write(
            path: String,
            message: String,
            author: Author,
            edit: TextEdit,
        ): WriteOutcome {
            during?.also { during = null }?.invoke()
            if (offline) throw IOException("no route to host")
            val updated = edit.applyTo(content) ?: return WriteOutcome.NotApplicable
            content = updated
            messages += message
            return WriteOutcome.Written("commit${messages.size}", updated)
        }
    }

    companion object {
        const val NOTE = "Shopping.md"
    }
}

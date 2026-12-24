package me.parham1995.notes.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import me.parham1995.notes.data.git.prepareCloneTarget
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

/** Deleting a vault deletes the links it holds, never what they point at. */
@RunWith(RobolectricTestRunner::class)
class VaultFileStoreTest {
    @get:Rule
    val outside = TemporaryFolder()

    private val files = VaultFileStore(ApplicationProvider.getApplicationContext<Context>())

    private suspend fun vaultWithLink(): File {
        val kept = outside.newFile("kept.md").apply { writeText("kept") }
        files.write(1L, "Notes/README.md", "x".toByteArray())
        Files.createSymbolicLink(File(files.rootOf(1L), "Out").toPath(), outside.root.toPath())
        return kept
    }

    @Test
    fun `a removed vault leaves what its links point at`() =
        runTest {
            val kept = vaultWithLink()

            files.deleteVault(1L)

            assertThat(files.rootOf(1L).exists()).isFalse()
            assertThat(kept.readText()).isEqualTo("kept")
        }

    @Test
    fun `clearing every vault leaves what their links point at`() =
        runTest {
            val kept = vaultWithLink()

            files.clear()

            assertThat(files.root.exists()).isFalse()
            assertThat(kept.readText()).isEqualTo("kept")
        }

    @Test
    fun `clearing the way for a clone leaves what a link points at`() =
        runTest {
            val kept = vaultWithLink()

            prepareCloneTarget(files.rootOf(1L))

            assertThat(files.rootOf(1L).list()).isEmpty()
            assertThat(kept.readText()).isEqualTo("kept")
        }
}

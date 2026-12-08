package me.parham1995.notes.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import me.parham1995.notes.obsidian.CommandTable
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * `redesign.md` in daftar-linux's `docs/specs/`, section 17.6, test 32 on
 * Android: every command the phone has carries its `command_*` string, and
 * the string is the table's title in sentence case, so the names cannot
 * drift apart.
 */
@RunWith(RobolectricTestRunner::class)
class CommandTitlesTest {
    @Test
    fun theAppWiresEveryCommandItHas() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val table = CommandTable.bundled
        assertThat(CommandTitles.all.keys).containsExactlyElementsIn(table.onAndroid.map { it.id })
        table.onAndroid.forEach { command ->
            assertWithMessage(command.id)
                .that(context.getString(CommandTitles.of(command.id)).lowercase())
                .isEqualTo(command.title.lowercase())
        }
    }
}

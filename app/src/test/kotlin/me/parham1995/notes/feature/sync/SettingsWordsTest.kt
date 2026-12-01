package me.parham1995.notes.feature.sync

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import me.parham1995.notes.R
import me.parham1995.notes.obsidian.SettingsTable
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

/**
 * Every row and section of the settings has its words in the phone's
 * language: the English ones are the table's own, and each has a Persian
 * one. A Persian phone read its settings pages in English under Persian
 * titles until these existed.
 */
@RunWith(RobolectricTestRunner::class)
class SettingsWordsTest {
    @get:Rule
    val compose = createComposeRule()

    private val app: Context = ApplicationProvider.getApplicationContext()

    private fun inLanguage(tag: String): Context =
        app.createConfigurationContext(
            Configuration(app.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(tag))
            },
        )

    @Test
    fun everyRowAndSectionHasWordsAndTheEnglishAreTheTables() {
        val english = inLanguage("en")
        SettingsTable.ROWS.forEach { row ->
            val title = SettingsWords.TITLES[row.key]
            assertWithMessage("a title for ${row.key}").that(title).isNotNull()
            assertWithMessage("${row.key}'s title").that(english.getString(title!!)).isEqualTo(row.title)
            val section = SettingsWords.SECTIONS[row.section]
            assertWithMessage("a section for ${row.section}").that(section).isNotNull()
            assertWithMessage("section ${row.section}").that(english.getString(section!!)).isEqualTo(row.section)
        }
        assertThat(SettingsWords.TITLES.keys).containsExactlyElementsIn(SettingsTable.ROWS.map { it.key })
    }

    @Test
    fun everyRowAndSectionIsSaidInPersian() {
        val persian = inLanguage("fa")
        (SettingsWords.TITLES.values + SettingsWords.SECTIONS.values).forEach { id ->
            val words = persian.getString(id)
            assertWithMessage(app.resources.getResourceEntryName(id))
                .that(words.any { it in '؀'..'ۿ' })
                .isTrue()
        }
    }

    @Test
    fun theVaultHeaderIsTheTablesInEnglish() {
        val english = inLanguage("en")
        assertThat(english.getString(R.string.settings_vault_header_read_only, "notes"))
            .isEqualTo(SettingsTable.vaultHeader("notes", readOnly = true, hasFile = true))
        assertThat(english.getString(R.string.settings_vault_header_no_file, "notes"))
            .isEqualTo(SettingsTable.vaultHeader("notes", readOnly = false, hasFile = false))
        assertThat(english.getString(R.string.settings_vault_header_kept, "notes"))
            .isEqualTo(SettingsTable.vaultHeader("notes", readOnly = false, hasFile = true))
    }

    @Test
    @Config(qualifiers = "fa")
    fun aPersianPhoneFindsASettingInPersianAndReadsItsPlaceInPersian() {
        var opened: String? = null
        compose.setContent { SettingsResults("اندازه") { _, key -> opened = key } }
        compose.onNodeWithText("اندازهٔ متن").assertExists()
        compose.onNodeWithText("ظاهر › متن").assertExists()
        compose.onNodeWithText("اندازهٔ متن").performClick()
        assertThat(opened).isEqualTo("android.appearance.text_scale")
    }
}

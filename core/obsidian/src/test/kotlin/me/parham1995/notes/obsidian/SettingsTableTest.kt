package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import me.parham1995.notes.markdown.EmptyKind
import me.parham1995.notes.markdown.EmptyStates
import org.junit.Test

/**
 * Settings by group, with search (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17.11), by the spec's names, on the phone's table.
 */
class SettingsTableTest {
    /**
     * The phone has no template file: its allow-list is the list of keys a
     * vault may set for it, and each has a row or is one the phone neither
     * reads nor shows ([SettingsTable.FILE_ONLY]). The redesign's tables
     * are in it.
     */
    @Test
    fun everyTemplateKeyHasARowOrAReason() {
        assertThat(SettingsTable.missing(SettingsFromVault.KNOWN)).isEmpty()
        assertThat(SettingsTable.missing(listOf("areas.hatchup.tasks", "sidebar.hidden", "today.layout"))).isEmpty()
        assertThat(SettingsTable.missing(listOf("nope.key"))).containsExactly("nope.key")
    }

    private fun keys(query: String) = SettingsTable.find(query).map { it.key }

    @Test
    fun aSettingIsFoundByTitleSectionKeyOrAlias() {
        assertThat(keys("dark")).containsAtLeast("appearance.theme", "appearance.dark_palette").inOrder()
        assertThat(keys("sync interval")).contains("android.git.sync_interval")
        assertThat(keys("font size")).containsExactly("android.appearance.text_scale")
        assertThat(keys("inbox")).containsExactly("scratchpad.note")
        assertThat(keys("hide")).contains("sidebar.hidden")
        assertThat(keys("zzz")).isEmpty()
        assertThat(EmptyStates.settingsSearch("zzz").kind).isEqualTo(EmptyKind.SETTINGS_SEARCH)
        assertThat(SettingsTable.find("Sync")).containsAtLeastElementsIn(SettingsTable.rows(SettingsPage.SYNC))
        val found = SettingsTable.find("a")
        assertThat(found).isInOrder(compareBy<SettingRow> { SettingsTable.ROWS.indexOf(it) })
    }

    @Test
    fun searchingZoomFindsTheTextSize() {
        val found = SettingsTable.find("zoom")
        assertThat(found.map { it.key }).containsExactly("android.appearance.text_scale")
        assertThat(found.single().place).isEqualTo("Appearance › Text")
    }

    @Test
    fun aSettingIsFoundByTheWordsThePhoneShowsItIn() {
        val persian = mapOf("android.appearance.text_scale" to listOf("اندازهٔ متن"))
        val found = SettingsTable.find("اندازه") { row -> persian[row.key].orEmpty() }
        assertThat(found.map { it.key }).containsExactly("android.appearance.text_scale")
        assertThat(SettingsTable.find("اندازه")).isEmpty()
    }

    @Test
    fun everySectionHasATitle() {
        assertThat(SettingsTable.ROWS.filter { it.section.isBlank() }).isEmpty()
        assertThat(SettingsTable.ROWS.map { it.key }).containsNoDuplicates()
    }

    @Test
    fun theGroupsComeInOrder() {
        val groups = SettingsTable.PAGES.map { it.group }
        assertThat(groups).isInOrder()
        assertThat(SettingsTable.ROWS.map { it.page }).isInOrder()
        assertThat(SettingsTable.PAGES.first()).isEqualTo(SettingsPage.GENERAL)
        assertThat(SettingsTable.PAGES.map { it.title })
            .containsExactly(
                "General",
                "Appearance",
                "Reading",
                "Editor",
                "Notifications",
                "Capture",
                "Privacy",
                "Vaults",
                "Sync",
                "Tasks",
                "Calendar",
                "Files",
                "Home",
                "Concepts",
            ).inOrder()
    }

    @Test
    fun theMarkSaysWhereTheValueComesFrom() {
        val theme = SettingsTable.ROWS.single { it.key == "appearance.theme" }
        val vault = SettingsFromVault.resolved("[appearance]\ntheme = \"dark\"\n")
        assertThat(SettingsTable.mark(theme, vault)).isEqualTo(SettingMark.FROM_VAULT)
        assertThat(SettingsTable.mark(theme, vault, VaultSettingsDecline.Keys(setOf("appearance.theme"))))
            .isEqualTo(SettingMark.KEPT_ON_DEVICE)
        val lock = SettingsTable.ROWS.single { it.key == "android.privacy.lock" }
        assertThat(SettingsTable.mark(lock, vault)).isEqualTo(SettingMark.DEVICE_ONLY)
        assertThat(SettingMark.DEVICE_ONLY.words).isEqualTo("This device only")
        val sync = SettingsTable.ROWS.single { it.key == "android.git.sync_interval" }
        assertThat(SettingsTable.mark(sync, vault)).isEqualTo(SettingMark.NONE)
        val scale = SettingsTable.ROWS.single { it.key == "android.appearance.text_scale" }
        assertThat(SettingsTable.mark(scale, SettingsFromVault.resolved("[android.appearance]\ntext_scale = 115\n")))
            .isEqualTo(SettingMark.FROM_VAULT)
    }

    @Test
    fun theVaultHeaderSaysWhereItIsKept() {
        assertThat(SettingsTable.vaultHeader("org", readOnly = false, hasFile = true))
            .isEqualTo("Kept in org/.daftar.toml and shared with your other devices at the next sync.")
        assertThat(SettingsTable.vaultHeader("org", readOnly = true, hasFile = true))
            .isEqualTo("Read from org/.daftar.toml; this clone does not write it.")
        assertThat(SettingsTable.vaultHeader("org", readOnly = false, hasFile = false))
            .isEqualTo("org has no .daftar.toml yet; the first change makes it.")
    }
}

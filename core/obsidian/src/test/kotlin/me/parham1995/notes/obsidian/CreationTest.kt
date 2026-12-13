package me.parham1995.notes.obsidian

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Creation and the place links (`redesign.md` in daftar-linux's
 * `docs/specs/`, section 17, tests 13 and 35 to 37). Test 39, the menu on
 * Home, is the app's `FabMenuTest`.
 */
class CreationTest {
    @Test
    fun theCurrentFolderIsWhereANewNoteGoes() {
        assertThat(Creation.folder("Companies/Acme", null)).isEqualTo("Companies/Acme")
        assertThat(Creation.folder(null, "Tasks/Personal.md")).isEqualTo("Tasks")
        assertThat(Creation.folder(null, null)).isEqualTo("")
        val rules = FolderRules.parse("[folders.\"Companies\"]\ntemplate = \"Templates/Company.md\"\n")
        assertThat(Creation.template("Companies/Acme", rules)).isEqualTo("Templates/Company.md")
        assertThat(Creation.template("", rules)).isNull()
    }

    @Test
    fun todaysNoteIsNamedByItsPeriod() {
        assertThat(Creation.periodicTitle(Period.DAY)).isEqualTo("Open Today's Note")
        assertThat(Creation.periodicNoun(Period.DAY)).isEqualTo("Today's Note")
        assertThat(Creation.periodicTitle(Period.WEEK)).isEqualTo("Open This Week's Note")
        assertThat(Creation.periodicNoun(Period.WEEK)).isEqualTo("This Week's Note")
    }

    @Test
    fun aReadOnlyVaultCreatesNothing() {
        assertThat(Creation.offered(writable = true, todaysNoteExists = false))
            .containsExactly(
                Creation.Item.CAPTURE,
                Creation.Item.NEW_TASK,
                Creation.Item.NEW_NOTE,
                Creation.Item.TODAYS_NOTE,
            ).inOrder()
        assertThat(
            Creation.offered(writable = false, todaysNoteExists = true),
        ).containsExactly(Creation.Item.TODAYS_NOTE)
        assertThat(Creation.offered(writable = false, todaysNoteExists = false)).isEmpty()
    }

    @Test
    fun daftarLinksOpenEveryPlace() {
        val built = listOf("inbox", "today", "upcoming", "tasks", "ready", "waiting", "board", "epics", "job-search")
        built.forEach { id ->
            assertThat(Places.link(id)).isEqualTo(PlaceLink.Open(Place.entries.single { it.id == id }))
        }
        listOf("review", "weekly-review", "review-cards", "updates").forEach { id ->
            assertThat(Places.link(id)).isInstanceOf(PlaceLink.NotBuilt::class.java)
        }
        assertThat(Places.link("jobs")).isEqualTo(PlaceLink.Open(Place.JOB_SEARCH))
        assertThat(Places.link("drill")).isEqualTo(PlaceLink.NotBuilt(Place.REVIEW_CARDS))
        assertThat(Places.link("nope")).isEqualTo(PlaceLink.Unknown("nope"))
    }
}
